import AVFoundation
import Shared
import Testing
@preconcurrency import VideoKit
@testable import iosApp

/**
 * iOS 宿主与 Shared.framework 原生 Kit 桥接集成单元测试套件（运行于 iOS Simulator 宿主进程）。
 */
@Suite("iOS App Host & Shared Kit Bridge Tests")
struct IOSAppTests {
    /**
     * 验证 NativeKitBootstrap.initKits 与真实 Shared.framework 核心门面（Core* + Ios*Delegate）可安全协同执行。
     */
    @Test("Bootstrapper two-stage init integrates with Shared Core facades")
    func testBootstrapInitKitsWithSharedFramework() {
        NativeKitBootstrap.initEssentialKits(config: IosKitBootstrapConfig(debug: true))
        _ = NativeKitBootstrap.initDeferredKits()
        // 验证 Stage 2 重复调用幂等安全（不会重复激活）
        #expect(!NativeKitBootstrap.initDeferredKits())

        CoreLog.shared.i(tag: LogTags.shared.APP, message: "[iOSAppTests] CoreLog delegate active")
        let fallbackMessage = CoreAbTesting.shared.getString(
            key: AbTestingKeys.shared.WELCOME_MESSAGE,
            defaultValue: "fallback"
        )
        #expect(!fallbackMessage.isEmpty)
        #expect(!CoreAds.shared.isReady(triggerId: "test_trigger"))
    }

    /**
     * 验证 ContentView 与 ComposeView 在完整 iOS Simulator 环境下可正常完成实例化。
     */
    @Test("ContentView initializes with Shared ComposeView")
    @MainActor
    func testViewInitialization() {
        _ = ContentView()
    }

    /**
     * 验证 VideoKit 1.0.3 `FeedItemPlayer` 与 `FeedPlayerPool` 在 2.0x 起播、循环回绕后仍保持 `player.rate == 2.0`。
     */
    @Test("VideoKit 1.0.3 FeedItemPlayer preserves playbackRate across loop wrap")
    @MainActor
    func testFeedItemPlayerPreservesRateAcrossLoopWrap() async throws {
        let clipUrl = try makeTemporaryMp4Clip(durationSeconds: 1.2)
        defer { try? FileManager.default.removeItem(at: clipUrl) }

        let itemPlayer = FeedItemPlayer(id: 903, videoUrl: clipUrl.absoluteString)
        itemPlayer.setPlaybackRate(2.0)
        #expect(itemPlayer.playbackRate == 2.0)

        let wrapFlag = WrapBox()
        let token = NotificationCenter.default.addObserver(
            forName: .AVPlayerItemDidPlayToEndTime,
            object: nil,
            queue: .main
        ) { _ in
            wrapFlag.markWrapped()
        }
        defer { NotificationCenter.default.removeObserver(token) }

        itemPlayer.play()
        let deadline = Date().addingTimeInterval(6.0)
        while !wrapFlag.wrapped && Date() < deadline {
            try await Task.sleep(nanoseconds: 50_000_000)
        }
        #expect(wrapFlag.wrapped)

        // 回绕后保持继续播放 0.35s，验证 rate 未回落至 1.0 且进度按 ~2x 推进
        try await Task.sleep(nanoseconds: 350_000_000)
        let rateAfterWrap = itemPlayer.player.rate
        let posAfterWrap = itemPlayer.currentPositionSec
        itemPlayer.pause()

        CoreLog.shared.i(
            tag: LogTags.shared.VIDEO,
            message: "[iOSAppTests] FeedItemPlayer post-wrap rate=\(rateAfterWrap), pos=\(posAfterWrap)s"
        )
        #expect(itemPlayer.playbackRate == 2.0)
        #expect(abs(rateAfterWrap - 2.0) < 0.05)
        #expect(posAfterWrap > 0.3)

        FeedPlayerPool.shared.setPlaybackRateForAll(1.5)
        let pooled = FeedPlayerPool.shared.player(for: 904, videoUrl: clipUrl.absoluteString)
        #expect(pooled.playbackRate == 1.5)
        FeedPlayerPool.shared.setPlaybackRateForAll(1.0)
    }

    private func makeTemporaryMp4Clip(durationSeconds: Double) throws -> URL {
        let url = FileManager.default.temporaryDirectory.appendingPathComponent("vk103-\(UUID().uuidString).mp4")
        let writer = try AVAssetWriter(outputURL: url, fileType: .mp4)
        let settings: [String: Any] = [
            AVVideoCodecKey: AVVideoCodecType.h264,
            AVVideoWidthKey: 64,
            AVVideoHeightKey: 64
        ]
        let input = AVAssetWriterInput(mediaType: .video, outputSettings: settings)
        let adaptor = AVAssetWriterInputPixelBufferAdaptor(
            assetWriterInput: input,
            sourcePixelBufferAttributes: [
                kCVPixelBufferPixelFormatTypeKey as String: kCVPixelFormatType_32ARGB,
                kCVPixelBufferWidthKey as String: 64,
                kCVPixelBufferHeightKey as String: 64
            ]
        )
        writer.add(input)
        writer.startWriting()
        writer.startSession(atSourceTime: .zero)

        let fps: Int32 = 10
        let frameCount = max(Int(durationSeconds * Double(fps)), 2)
        for index in 0..<frameCount {
            while !input.isReadyForMoreMediaData {
                Thread.sleep(forTimeInterval: 0.005)
            }
            var buffer: CVPixelBuffer?
            CVPixelBufferCreate(kCFAllocatorDefault, 64, 64, kCVPixelFormatType_32ARGB, nil, &buffer)
            if let pixelBuffer = buffer {
                adaptor.append(pixelBuffer, withPresentationTime: CMTime(value: Int64(index), timescale: fps))
            }
        }
        input.markAsFinished()
        let group = DispatchGroup()
        group.enter()
        writer.finishWriting { group.leave() }
        group.wait()
        return url
    }
}

private final class WrapBox: @unchecked Sendable {
    private let lock = NSLock()
    private var flag = false

    var wrapped: Bool {
        lock.lock()
        defer { lock.unlock() }
        return flag
    }

    func markWrapped() {
        lock.lock()
        flag = true
        lock.unlock()
    }
}
