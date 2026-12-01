import AVFoundation
import Combine
import Foundation
import Shared
import SwiftUI
import UIKit
import VideoKit

private let preloadChunkBytes: Int64 = 2 * 1024 * 1024

/// iOS 短剧竖滑播放器视图宿主，封装 VideoKit `FeedItemPlayer` 与 `AVPlayerLayer`。
@MainActor
private final class DramaPlayerHostUIView: UIView {
    override static var layerClass: AnyClass {
        AVPlayerLayer.self
    }

    private let instanceKey: String
    private var itemPlayer: FeedItemPlayer?
    private var currentVideoUrl: String = ""
    private var isActivePage: Bool = false
    private var hasAppliedInitialSeek: Bool = false
    private var pendingInitialSeekMs: Int64 = 0
    private var lastDispatchedPositionMs: Int64 = -1
    private var lastDispatchedPlaying: Bool = false
    private var cancellables = Set<AnyCancellable>()

    init(request: NativeViewRequest) {
        self.instanceKey = request.instanceKey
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

        if videoUrl != currentVideoUrl, !videoUrl.isEmpty {
            rebuildPlayer(for: videoUrl)
        }

        if isActive {
            if !isActivePage {
                isActivePage = true
                if !hasAppliedInitialSeek, initialMs > 0 {
                    pendingInitialSeekMs = initialMs
                }
                itemPlayer?.play()
            }
        } else if isActivePage {
            isActivePage = false
            hasAppliedInitialSeek = false
            pendingInitialSeekMs = 0
            itemPlayer?.pause()
            emitProgress(forcePlaying: false)
        }
    }

    func play() {
        itemPlayer?.play()
        emitProgress(forcePlaying: true)
    }

    func pause() {
        itemPlayer?.pause()
        emitProgress(forcePlaying: false)
    }

    func seek(to positionMs: Int64) {
        itemPlayer?.seek(to: Double(positionMs) / 1000.0)
        emitProgress(overridePositionMs: positionMs)
    }

    func releaseResources() {
        cancellables.removeAll()
        itemPlayer?.pause()
        if let playerLayer = layer as? AVPlayerLayer {
            playerLayer.player = nil
        }
        itemPlayer = nil
        DramaFeedPlayerRegistry.shared.detachController(instanceKey: instanceKey)
    }

    private func rebuildPlayer(for videoUrl: String) {
        cancellables.removeAll()
        itemPlayer?.pause()
        currentVideoUrl = videoUrl
        hasAppliedInitialSeek = false
        pendingInitialSeekMs = 0

        let stableId = abs(instanceKey.hashValue)
        let feedPlayer = FeedItemPlayer(id: stableId, videoUrl: videoUrl)
        itemPlayer = feedPlayer
        if let playerLayer = layer as? AVPlayerLayer {
            playerLayer.player = feedPlayer.player
        }
        observeProgress(of: feedPlayer)
    }

    private func observeProgress(of feedPlayer: FeedItemPlayer) {
        feedPlayer.$currentPositionSec
            .receive(on: DispatchQueue.main)
            .sink { [weak self] _ in
                self?.emitProgress()
            }
            .store(in: &cancellables)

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
