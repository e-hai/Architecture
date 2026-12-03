import AVFoundation
import Combine
import Foundation
import Shared
import SwiftUI
import UIKit
@preconcurrency import VideoKit

private let preloadChunkBytes: Int64 = 2 * 1024 * 1024
private let defaultPlaybackSpeed: Float = 1.0

/// iOS 短剧竖滑播放器视图宿主，封装 VideoKit `FeedItemPlayer` 与 `AVPlayerLayer`。
@MainActor
private final class DramaPlayerHostUIView: UIView {
    override static var layerClass: AnyClass {
        AVPlayerLayer.self
    }

    private static var activePlayerCount: Int = 0

    private let instanceKey: String
    private var itemPlayer: FeedItemPlayer?
    private var currentVideoUrl: String = ""
    private var playbackSpeed: Float = defaultPlaybackSpeed
    private var isActivePage: Bool = false
    private var hasAppliedInitialSeek: Bool = false
    private var hasDispatchedCompletion: Bool = false
    private var pendingInitialSeekMs: Int64 = 0
    private var lastDispatchedPositionMs: Int64 = -1
    private var lastDispatchedPlaying: Bool = false
    private var cancellables = Set<AnyCancellable>()
    private var endObserver: NSObjectProtocol?

    init(request: NativeViewRequest) {
        self.instanceKey = request.instanceKey
        if let rawSpeed = request.params[DramaFeedViewTypes.shared.PARAM_PLAYBACK_SPEED],
           let parsedSpeed = Float(rawSpeed),
           parsedSpeed > 0 {
            self.playbackSpeed = parsedSpeed
        }
        super.init(frame: .zero)
        backgroundColor = .black
        if let playerLayer = layer as? AVPlayerLayer {
            playerLayer.videoGravity = .resizeAspectFill
        }
        let controller = IosDramaFeedController(hostView: self)
        DramaFeedPlayerRegistry.shared.attachController(instanceKey: instanceKey, controller: controller)
        apply(request: request)
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) {
        return nil
    }

    func apply(request: NativeViewRequest) {
        let videoUrl = request.params[DramaFeedViewTypes.shared.PARAM_VIDEO_URL] ?? ""
        let isActive = request.params[DramaFeedViewTypes.shared.PARAM_IS_ACTIVE] == "true"
        let initialMs = Int64(request.params[DramaFeedViewTypes.shared.PARAM_INITIAL_POSITION_MS] ?? "0") ?? 0
        if let rawSpeed = request.params[DramaFeedViewTypes.shared.PARAM_PLAYBACK_SPEED],
           let parsedSpeed = Float(rawSpeed),
           parsedSpeed > 0,
           abs(parsedSpeed - playbackSpeed) > 0.001 {
            setPlaybackSpeed(parsedSpeed)
        }

        if isActive && !videoUrl.isEmpty {
            let urlChanged = currentVideoUrl != videoUrl
            if !isActivePage || urlChanged || itemPlayer == nil {
                activatePlayer(videoUrl: videoUrl, initialMs: initialMs)
            }
        } else if !isActive && isActivePage {
            deactivatePlayer()
        } else if !isActive && !videoUrl.isEmpty {
            currentVideoUrl = videoUrl
        }
    }

    func play() {
        if itemPlayer == nil, !currentVideoUrl.isEmpty {
            activatePlayer(videoUrl: currentVideoUrl, initialMs: 0)
            return
        }
        if hasDispatchedCompletion {
            hasDispatchedCompletion = false
            itemPlayer?.seek(to: 0)
        }
        applyPlaybackSpeedToCurrentPlayer(logChange: false)
        itemPlayer?.play()
        emitProgress(forcePlaying: true)
    }

    func pause() {
        itemPlayer?.pause()
        emitProgress(forcePlaying: false)
    }

    func seek(to positionMs: Int64) {
        hasDispatchedCompletion = false
        itemPlayer?.seek(to: Double(positionMs) / 1000.0)
        emitProgress(overridePositionMs: positionMs)
    }

    /// 在当前活跃播放会话内动态调整播放倍速（不重建 FeedItemPlayer 会话）。
    func setPlaybackSpeed(_ factor: Float) {
        guard factor > 0 else { return }
        playbackSpeed = factor
        applyPlaybackSpeedToCurrentPlayer(logChange: true)
    }

    /// 1.0.3 起由 `FeedItemPlayer` 内部持有 `playbackRate` 并在起播、就绪及循环回绕时自动 re-apply；
    /// 宿主在新建 `FeedItemPlayer` 及动态切档时调用公开 API `setPlaybackRate(_:)`，
    /// 并通过 `FeedPlayerPool.shared.setPlaybackRateForAll(_:)` 同步池内倍速（不改变单页发声调度）。
    private func applyPlaybackSpeedToCurrentPlayer(logChange: Bool) {
        FeedPlayerPool.shared.setPlaybackRateForAll(playbackSpeed)
        guard let feedPlayer = itemPlayer else { return }
        feedPlayer.setPlaybackRate(playbackSpeed)
        if logChange {
            CoreLog.shared.i(
                tag: LogTags.shared.VIDEO,
                message: "IosFeed speed applied: key=\(instanceKey), speed=\(feedPlayer.playbackRate)"
            )
        }
    }

    func releaseResources() {
        isActivePage = false
        destroyPlayer(reason: "release")
        DramaFeedPlayerRegistry.shared.detachController(instanceKey: instanceKey)
    }

    /// 仅在页面成为活跃焦点时创建 `FeedItemPlayer` 并起播，避免预组合邻页与已滑走页面堆积多实例。
    private func activatePlayer(videoUrl: String, initialMs: Int64) {
        if itemPlayer != nil {
            destroyPlayer(reason: currentVideoUrl == videoUrl ? "reactivate" : "url_change")
        }
        currentVideoUrl = videoUrl
        isActivePage = true
        hasAppliedInitialSeek = false
        hasDispatchedCompletion = false
        pendingInitialSeekMs = initialMs > 0 ? initialMs : 0

        let stableId = abs(instanceKey.hashValue)
        let feedPlayer = FeedItemPlayer(id: stableId, videoUrl: videoUrl)
        itemPlayer = feedPlayer
        Self.activePlayerCount += 1
        if let playerLayer = layer as? AVPlayerLayer {
            playerLayer.player = feedPlayer.player
        }
        observeProgress(of: feedPlayer)
        feedPlayer.prepare()
        applyPlaybackSpeedToCurrentPlayer(logChange: true)
        feedPlayer.play()
        CoreLog.shared.i(
            tag: LogTags.shared.VIDEO,
            message: "IosFeed activated: key=\(instanceKey), initialPos=\(initialMs), active=\(Self.activePlayerCount)"
        )
    }

    private func deactivatePlayer() {
        isActivePage = false
        hasAppliedInitialSeek = false
        hasDispatchedCompletion = false
        pendingInitialSeekMs = 0
        emitProgress(forcePlaying: false)
        destroyPlayer(reason: "deactivate")
    }

    private func destroyPlayer(reason: String) {
        removeEndObserver()
        cancellables.removeAll()
        if let existing = itemPlayer {
            existing.pause()
            itemPlayer = nil
            Self.activePlayerCount = max(0, Self.activePlayerCount - 1)
            CoreLog.shared.i(
                tag: LogTags.shared.VIDEO,
                message: "IosFeed destroyed: key=\(instanceKey), reason=\(reason), active=\(Self.activePlayerCount)"
            )
        }
        if let playerLayer = layer as? AVPlayerLayer {
            playerLayer.player = nil
        }
    }

    private func removeEndObserver() {
        if let token = endObserver {
            NotificationCenter.default.removeObserver(token)
            endObserver = nil
        }
    }

    private func handlePlaybackCompleted(for feedPlayer: FeedItemPlayer, seekToEndFrame: Bool) {
        guard !hasDispatchedCompletion, isActivePage, feedPlayer === itemPlayer else { return }
        hasDispatchedCompletion = true
        feedPlayer.pause()
        if seekToEndFrame, feedPlayer.durationSec > 0.1 {
            feedPlayer.seek(to: max(feedPlayer.durationSec - 0.05, 0))
        }
        let durationMs = Int64(max(feedPlayer.durationSec, 0) * 1000.0)
        emitProgress(forcePlaying: false, overridePositionMs: durationMs)
        CoreLog.shared.i(tag: LogTags.shared.VIDEO, message: "IosFeed completed: key=\(instanceKey)")
        DramaFeedPlayerRegistry.shared.dispatchCompleted(instanceKey: instanceKey)
    }

    private func observeProgress(of feedPlayer: FeedItemPlayer) {
        feedPlayer.$currentPositionSec
            .receive(on: DispatchQueue.main)
            .sink { [weak self] posSec in
                guard let self else { return }
                let durationSec = feedPlayer.durationSec
                let leadMargin = min(0.28, max(0.15, Double(self.playbackSpeed) * 0.13))
                if durationSec > 0.5, feedPlayer.isPlaying, self.isActivePage,
                   !self.hasDispatchedCompletion, posSec >= durationSec - leadMargin {
                    self.handlePlaybackCompleted(for: feedPlayer, seekToEndFrame: false)
                    return
                }
                self.emitProgress()
            }
            .store(in: &cancellables)

        endObserver = NotificationCenter.default.addObserver(
            forName: .AVPlayerItemDidPlayToEndTime,
            object: nil,
            queue: .main
        ) { [weak self, weak feedPlayer] notification in
            guard let self, let feedPlayer,
                  let endedItem = notification.object as? AVPlayerItem,
                  endedItem === feedPlayer.player.currentItem else { return }
            MainActor.assumeIsolated {
                self.handlePlaybackCompleted(for: feedPlayer, seekToEndFrame: true)
            }
        }

        feedPlayer.$hasRenderedFirstFrame
            .combineLatest(feedPlayer.$durationSec)
            .receive(on: DispatchQueue.main)
            .sink { [weak self] hasRendered, durationSec in
                guard let self else { return }
                if self.pendingInitialSeekMs > 0, !self.hasAppliedInitialSeek, hasRendered || durationSec > 0 {
                    let targetMs = self.pendingInitialSeekMs
                    self.pendingInitialSeekMs = 0
                    self.hasAppliedInitialSeek = true
                    feedPlayer.seek(to: Double(targetMs) / 1000.0)
                }
                self.emitProgress()
            }
            .store(in: &cancellables)

        feedPlayer.$isPlaying
            .receive(on: DispatchQueue.main)
            .sink { [weak self] _ in
                self?.emitProgress()
            }
            .store(in: &cancellables)

        feedPlayer.$isBuffering
            .receive(on: DispatchQueue.main)
            .sink { [weak self] _ in
                self?.emitProgress()
            }
            .store(in: &cancellables)
    }

    private func emitProgress(forcePlaying: Bool? = nil, overridePositionMs: Int64? = nil) {
        guard let feedPlayer = itemPlayer else { return }
        let positionMs = overridePositionMs ?? Int64(max(feedPlayer.currentPositionSec, 0) * 1000.0)
        let bufferedMs = Int64(max(feedPlayer.bufferedPositionSec, 0) * 1000.0)
        let durationMs = Int64(max(feedPlayer.durationSec, 0) * 1000.0)
        let playing = forcePlaying ?? feedPlayer.isPlaying

        let delta = abs(positionMs - lastDispatchedPositionMs)
        if overridePositionMs == nil, forcePlaying == nil, playing == lastDispatchedPlaying, delta < 150 {
            return
        }
        lastDispatchedPositionMs = positionMs
        lastDispatchedPlaying = playing

        let snapshot = DramaPlaybackProgress(
            positionMs: positionMs,
            bufferedMs: bufferedMs,
            durationMs: durationMs,
            isPlaying: playing,
            isBuffering: feedPlayer.isBuffering
        )
        DramaFeedPlayerRegistry.shared.dispatchProgress(instanceKey: instanceKey, progress: snapshot)
    }
}

/// 面向 Kotlin `DramaFeedPlayerController` 契约的 Swift 控制器桥接。
private final class IosDramaFeedController: NSObject, DramaFeedPlayerController {
    private weak var hostView: DramaPlayerHostUIView?

    init(hostView: DramaPlayerHostUIView) {
        self.hostView = hostView
    }

    func play() {
        DispatchQueue.main.async { [weak self] in
            self?.hostView?.play()
        }
    }

    func pause() {
        DispatchQueue.main.async { [weak self] in
            self?.hostView?.pause()
        }
    }

    func seekTo(positionMs: Int64) {
        DispatchQueue.main.async { [weak self] in
            self?.hostView?.seek(to: positionMs)
        }
    }

    func setPlaybackSpeed(factor: Float) {
        DispatchQueue.main.async { [weak self] in
            self?.hostView?.setPlaybackSpeed(factor)
        }
    }

    func preloadNext(nextUrl: String?, prevUrl: String?) {
        VideoCacheManager.shared.preloadBidirectional(
            prevUrl: prevUrl,
            nextUrl: nextUrl,
            bytes: preloadChunkBytes
        )
    }
}

@MainActor
private final class MicroProgressViewModel: ObservableObject {
    @Published var positionSec: Double = 0
    @Published var bufferedSec: Double = 0
    @Published var durationSec: Double = 0

    func update(request: NativeViewRequest) {
        let posMs = Double(request.params[DramaFeedViewTypes.shared.PARAM_POSITION_MS] ?? "0") ?? 0
        let bufMs = Double(request.params[DramaFeedViewTypes.shared.PARAM_BUFFERED_MS] ?? "0") ?? 0
        let durMs = Double(request.params[DramaFeedViewTypes.shared.PARAM_DURATION_MS] ?? "0") ?? 0
        positionSec = posMs / 1000.0
        bufferedSec = bufMs / 1000.0
        durationSec = durMs / 1000.0
    }
}

private struct MicroProgressHostContent: View {
    @ObservedObject var viewModel: MicroProgressViewModel
    let instanceKey: String

    var body: some View {
        FeedMicroProgressBar(
            currentPositionSec: viewModel.positionSec,
            bufferedPositionSec: viewModel.bufferedSec,
            durationSec: viewModel.durationSec
        ) { targetSec in
            let targetMs = Int64(max(targetSec, 0) * 1000.0)
            DramaFeedPlayerRegistry.shared.dispatchSeek(instanceKey: instanceKey, targetPositionMs: targetMs)
        }
    }
}

@MainActor
private final class DramaMicroProgressHostUIView: UIView {
    private let viewModel = MicroProgressViewModel()
    private let hostingController: UIHostingController<MicroProgressHostContent>

    init(request: NativeViewRequest) {
        viewModel.update(request: request)
        let content = MicroProgressHostContent(viewModel: viewModel, instanceKey: request.instanceKey)
        self.hostingController = UIHostingController(rootView: content)
        super.init(frame: .zero)
        backgroundColor = .clear
        hostingController.view.backgroundColor = .clear
        hostingController.view.translatesAutoresizingMaskIntoConstraints = false
        addSubview(hostingController.view)
        NSLayoutConstraint.activate([
            hostingController.view.topAnchor.constraint(equalTo: topAnchor),
            hostingController.view.bottomAnchor.constraint(equalTo: bottomAnchor),
            hostingController.view.leadingAnchor.constraint(equalTo: leadingAnchor),
            hostingController.view.trailingAnchor.constraint(equalTo: trailingAnchor)
        ])
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) {
        return nil
    }

    func update(request: NativeViewRequest) {
        viewModel.update(request: request)
    }
}

/// iOS 短剧竖滑 Feed 原生视图注册入口（在 `NativeKitBootstrap` Stage 1 装配）。
internal enum IosDramaFeedViewBridge {
    static func register() {
        NativeViewRegistry.shared.registerView(
            viewType: DramaFeedViewTypes.shared.FEED_PLAYER,
            create: { request in
                MainActor.assumeIsolated {
                    DramaPlayerHostUIView(request: request)
                }
            },
            onUpdate: { view, request in
                MainActor.assumeIsolated {
                    (view as? DramaPlayerHostUIView)?.apply(request: request)
                }
            },
            onRelease: { view in
                MainActor.assumeIsolated {
                    (view as? DramaPlayerHostUIView)?.releaseResources()
                }
            }
        )

        NativeViewRegistry.shared.registerView(
            viewType: DramaFeedViewTypes.shared.MICRO_PROGRESS_BAR,
            create: { request in
                MainActor.assumeIsolated {
                    DramaMicroProgressHostUIView(request: request)
                }
            },
            onUpdate: { view, request in
                MainActor.assumeIsolated {
                    (view as? DramaMicroProgressHostUIView)?.update(request: request)
                }
            },
            onRelease: { _ in }
        )

        CoreLog.shared.i(
            tag: LogTags.shared.VIDEO,
            message: "[IosDramaFeedViewBridge] Registered native feed player & micro progress bar."
        )
    }
}
