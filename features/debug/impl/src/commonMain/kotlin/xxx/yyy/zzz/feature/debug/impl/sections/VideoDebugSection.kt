package xxx.yyy.zzz.feature.debug.impl.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import xxx.yyy.zzz.core.log.LogTags
import xxx.yyy.zzz.core.video.CoreVideo
import xxx.yyy.zzz.feature.debug.api.DebugCategory
import xxx.yyy.zzz.feature.debug.api.DebugSection

private const val BYTES_PER_KB = 1024L
private const val PRELOAD_BYTES = 2L * BYTES_PER_KB * BYTES_PER_KB
private const val MS_PER_SECOND = 1000L
private const val PROGRESS_STEP_MS = 15_000L
private const val PROGRESS_WRAP_MS = 120_000L
private const val SAMPLE_VIDEO_URL = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4"
private const val SAMPLE_VIDEO_ID = "video_sample_001"

/**
 * CoreVideo 视频预加载、全量下载/Pin 离线、磁盘缓存与断点进度调试区块。
 */
internal class VideoDebugSection : DebugSection {
    override val id: String = "video"
    override val category: DebugCategory = DebugCategory.KITS
    override val order: Int = 80

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    override fun Content(emitLog: (tag: String, message: String, level: String) -> Unit) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text("音视频SDK组件 (CoreVideo):", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VideoCacheActionButtons(emitLog = emitLog)
                VideoProgressActionButtons(emitLog = emitLog)
            }
        }
    }
}

@Composable
private fun VideoCacheActionButtons(emitLog: (tag: String, message: String, level: String) -> Unit) {
    ElevatedButton(onClick = {
        CoreVideo.preload(SAMPLE_VIDEO_URL, PRELOAD_BYTES)
        emitLog(LogTags.VIDEO, "触发视频预加载 (2MB): $SAMPLE_VIDEO_URL", "I")
    }) { Text("预加载视频 (2MB)") }

    ElevatedButton(onClick = {
        CoreVideo.download(url = SAMPLE_VIDEO_URL) { success, error ->
            val msg = if (success) "全量下载完成: $SAMPLE_VIDEO_URL" else "全量下载失败: $error"
            emitLog(LogTags.VIDEO, msg, if (success) "I" else "E")
        }
        emitLog(LogTags.VIDEO, "触发全量下载: $SAMPLE_VIDEO_URL", "I")
    }) { Text("全量下载") }

    ElevatedButton(onClick = {
        CoreVideo.pin(url = SAMPLE_VIDEO_URL) { success, error ->
            val msg = if (success) "Pin 离线完成: $SAMPLE_VIDEO_URL" else "Pin 离线失败: $error"
            emitLog(LogTags.VIDEO, msg, if (success) "I" else "E")
        }
        emitLog(LogTags.VIDEO, "触发离线 Pin: $SAMPLE_VIDEO_URL", "I")
    }) { Text("Pin 离线") }

    ElevatedButton(onClick = {
        val removed = CoreVideo.unpin(SAMPLE_VIDEO_URL)
        emitLog(LogTags.VIDEO, "取消离线 Pin: removed=$removed", "I")
    }) { Text("取消 Pin") }

    ElevatedButton(onClick = {
        val cached = CoreVideo.isCached(SAMPLE_VIDEO_URL)
        val full = CoreVideo.isFullyCached(SAMPLE_VIDEO_URL)
        val pinned = CoreVideo.isPinned(SAMPLE_VIDEO_URL)
        val bytes = CoreVideo.getCachedBytes(SAMPLE_VIDEO_URL)
        emitLog(
            LogTags.VIDEO,
            "查询视频缓存: cached=$cached, full=$full, pinned=$pinned, bytes=${bytes / BYTES_PER_KB}KB",
            "I",
        )
    }) { Text("检查视频缓存") }

    ElevatedButton(onClick = {
        CoreVideo.clearCache()
        emitLog(LogTags.VIDEO, "已清空视频磁盘缓存(保留 Pin)", "W")
    }) { Text("清空视频缓存") }
}

@Composable
private fun VideoProgressActionButtons(emitLog: (tag: String, message: String, level: String) -> Unit) {
    ElevatedButton(onClick = {
        val nextPos = (CoreVideo.getProgress(SAMPLE_VIDEO_ID) + PROGRESS_STEP_MS) % PROGRESS_WRAP_MS
        CoreVideo.saveProgress(SAMPLE_VIDEO_ID, nextPos)
        emitLog(
            LogTags.VIDEO,
            "保存播放进度: videoId=$SAMPLE_VIDEO_ID, pos=${nextPos / MS_PER_SECOND}s",
            "I",
        )
    }) { Text("保存断点进度(+15s)") }

    ElevatedButton(onClick = {
        val pos = CoreVideo.getProgress(SAMPLE_VIDEO_ID)
        emitLog(LogTags.VIDEO, "读取播放进度: videoId=$SAMPLE_VIDEO_ID, pos=${pos / MS_PER_SECOND}s", "I")
    }) { Text("读取播放进度") }
}
