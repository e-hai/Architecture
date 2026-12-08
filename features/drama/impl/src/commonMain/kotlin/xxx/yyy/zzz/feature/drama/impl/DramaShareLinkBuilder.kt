package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.runtime.Immutable
import xxx.yyy.zzz.core.ui.PlatformClipboardResult
import xxx.yyy.zzz.core.ui.PlatformShareBridge
import xxx.yyy.zzz.core.ui.PlatformShareResult
import xxx.yyy.zzz.feature.drama.api.DramaEpisode

/**
 * 本地生成的短剧分享载荷（零后端硬编码依赖，包含可读剧名、集数与剧集标识符）。
 */
@Immutable
internal data class DramaSharePayload(
    val title: String,
    val url: String,
    val clipboardText: String,
    val shareText: String,
)

/**
 * 分享按钮点击后驱动 UI 展示的真实状态快照（以系统桥接返回结果为准，拒绝假成功反馈）。
 */
@Immutable
internal data class DramaShareUiOutcome(
    val copiedToClipboard: Boolean = false,
    val systemShareLaunched: Boolean = false,
    val feedbackMessage: String? = null,
    val isErrorFeedback: Boolean = false,
)

/**
 * 根据当前剧集生成可读、可识别剧名与集数的本地分享链接与文本载荷。
 */
internal fun buildDramaSharePayload(episode: DramaEpisode): DramaSharePayload {
    val safeDramaId = episode.dramaId.ifBlank { "drama" }
    val safeEpId = episode.id.ifBlank { "ep_${episode.episodeNumber}" }
    val url = "https://drama.local/series/$safeDramaId/ep-${episode.episodeNumber}?id=$safeEpId"
    val title = "《${episode.dramaTitle}》· ${episode.episodeTitle}"
    return DramaSharePayload(
        title = title,
        url = url,
        clipboardText = "$title $url",
        shareText = "推荐短剧 $title $url",
    )
}

/**
 * 执行「复制剧集链接」：仅在系统剪贴板写入并校验成功后置 [DramaShareUiOutcome.copiedToClipboard] 为 true。
 */
internal fun performCopyDramaLink(
    episode: DramaEpisode,
    bridge: PlatformShareBridge,
    previousOutcome: DramaShareUiOutcome = DramaShareUiOutcome(),
): DramaShareUiOutcome {
    val payload = buildDramaSharePayload(episode)
    return when (val result = bridge.copyTextToClipboard(label = payload.title, text = payload.clipboardText)) {
        is PlatformClipboardResult.Success -> {
            previousOutcome.copy(
                copiedToClipboard = true,
                feedbackMessage = "已复制到系统剪贴板：${payload.title}",
                isErrorFeedback = false,
            )
        }

        is PlatformClipboardResult.Failure -> {
            previousOutcome.copy(
                copiedToClipboard = false,
                feedbackMessage = "复制失败：${result.reason}",
                isErrorFeedback = true,
            )
        }
    }
}

/**
 * 执行「分享给好友」：调用系统分享面板；不可用时回传明确降级提示（含是否自动写入剪贴板）。
 */
internal fun performShareDramaToFriends(
    episode: DramaEpisode,
    bridge: PlatformShareBridge,
    previousOutcome: DramaShareUiOutcome = DramaShareUiOutcome(),
): DramaShareUiOutcome {
    val payload = buildDramaSharePayload(episode)
    return when (val result = bridge.shareText(title = payload.title, text = payload.shareText)) {
        is PlatformShareResult.Launched -> {
            previousOutcome.copy(
                systemShareLaunched = true,
                feedbackMessage = "已打开系统分享面板",
                isErrorFeedback = false,
            )
        }

        is PlatformShareResult.FallbackCopied -> {
            previousOutcome.copy(
                copiedToClipboard = true,
                systemShareLaunched = false,
                feedbackMessage = result.reason,
                isErrorFeedback = false,
            )
        }

        is PlatformShareResult.Unavailable -> {
            previousOutcome.copy(
                systemShareLaunched = false,
                feedbackMessage = result.reason,
                isErrorFeedback = true,
            )
        }
    }
}
