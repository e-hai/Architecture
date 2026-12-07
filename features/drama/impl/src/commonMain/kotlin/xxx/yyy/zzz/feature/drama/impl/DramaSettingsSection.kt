package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.launch
import xxx.yyy.zzz.core.log.CoreLog
import xxx.yyy.zzz.core.log.LogTags
import xxx.yyy.zzz.core.ui.DramaColors
import xxx.yyy.zzz.core.ui.DramaShapes
import xxx.yyy.zzz.core.ui.DramaSpacing
import xxx.yyy.zzz.core.ui.DramaStrokes
import xxx.yyy.zzz.core.ui.DramaTypeTokens
import xxx.yyy.zzz.core.video.CoreVideo
import xxx.yyy.zzz.feature.drama.api.DramaEpisode
import kotlin.math.abs

private const val BYTES_PER_KB = 1024L
private const val BYTES_PER_MB = BYTES_PER_KB * BYTES_PER_KB
private const val SPEED_EPSILON = 0.01f
private const val DECIMAL_SCALE = 10L

/**
 * D-12 设置页缓存统计快照。
 *
 * @property cachedEpisodeCount 已命中本地缓存的剧集数量
 * @property cachedBytes 累计已缓存字节数
 */
internal data class DramaCacheSummary(
    val cachedEpisodeCount: Int,
    val cachedBytes: Long,
)

/**
 * 统计当前短剧目录在 [CoreVideo] 中的本地缓存集数与总字节数。
 */
internal fun computeDramaCacheSummary(episodes: ImmutableList<DramaEpisode>): DramaCacheSummary {
    var count = 0
    var totalBytes = 0L
    episodes.forEach { episode ->
        val cached = CoreVideo.isCached(episode.videoUrl)
        val bytes = CoreVideo.getCachedBytes(episode.videoUrl).coerceAtLeast(0L)
        if (cached || bytes > 0L) {
            count += 1
        }
        totalBytes += bytes
    }
    return DramaCacheSummary(cachedEpisodeCount = count, cachedBytes = totalBytes)
}

/**
 * 跨平台字节体积格式化（不依赖 JVM `String.format`）。
 */
internal fun formatDramaCacheSize(bytes: Long): String {
    val safeBytes = bytes.coerceAtLeast(0L)
    return when {
        safeBytes < BYTES_PER_KB -> {
            "$safeBytes B"
        }

        safeBytes < BYTES_PER_MB -> {
            val tenths = (safeBytes * DECIMAL_SCALE) / BYTES_PER_KB
            "${tenths / DECIMAL_SCALE}.${tenths % DECIMAL_SCALE} KB"
        }

        else -> {
            val tenths = (safeBytes * DECIMAL_SCALE) / BYTES_PER_MB
            "${tenths / DECIMAL_SCALE}.${tenths % DECIMAL_SCALE} MB"
        }
    }
}

/**
 * D-12「我的 → 设置」二级页面正文，包含：
 * 1. 自动连播开关（与推荐页共享 [DramaUserStateRepository.autoPlayNextFlow]）
 * 2. 默认倍速档（与推荐页共享 [DramaUserStateRepository.playbackSpeedFlow]）
 * 3. 清缓存（调用 [CoreVideo.clearCache]）
 * 4. 青少年模式占位（明确标注未开放）
 */
@Composable
internal fun SettingsDetailContent(
    userStateRepository: DramaUserStateRepository,
    episodes: ImmutableList<DramaEpisode>,
    modifier: Modifier = Modifier,
) {
    val autoPlayNext by userStateRepository.autoPlayNextFlow.collectAsStateWithLifecycle(initialValue = true)
    val playbackSpeed by userStateRepository.playbackSpeedFlow.collectAsStateWithLifecycle(
        initialValue = DEFAULT_PLAYBACK_SPEED,
    )
    var cacheSummary by remember(episodes) { mutableStateOf(computeDramaCacheSummary(episodes)) }
    var cacheNotice by remember { mutableStateOf<String?>(null) }
    val coroutineScope = rememberCoroutineScope()

    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("mine_settings_list"),
        contentPadding = PaddingValues(DramaSpacing.Lg),
        verticalArrangement = Arrangement.spacedBy(DramaSpacing.Md),
    ) {
        item {
            SettingsAutoPlayCard(
                enabled = autoPlayNext,
                onToggle = { nextValue ->
                    coroutineScope.launch {
                        userStateRepository.setAutoPlayNext(nextValue)
                        CoreLog.i(LogTags.VIDEO, "MineSettings toggled autoPlayNext=$nextValue")
                    }
                },
            )
        }
        item {
            SettingsDefaultSpeedCard(
                selectedSpeed = playbackSpeed,
                onSelectSpeed = { speed ->
                    coroutineScope.launch {
                        val applied = userStateRepository.setPlaybackSpeed(speed)
                        CoreLog.i(LogTags.VIDEO, "MineSettings selected defaultSpeed=$applied")
                    }
                },
            )
        }
        item {
            SettingsClearCacheCard(
                summary = cacheSummary,
                notice = cacheNotice,
                onClearCache = {
                    CoreVideo.clearCache()
                    cacheSummary = computeDramaCacheSummary(episodes)
                    cacheNotice = "已清理视频缓存"
                    CoreLog.i(LogTags.VIDEO, "MineSettings cleared video cache")
                },
            )
        }
        item { SettingsTeenModePlaceholderCard() }
    }
}

@Composable
private fun SettingsAutoPlayCard(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    Card(
        shape = DramaShapes.Medium,
        border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
        colors = CardDefaults.cardColors(containerColor = DramaColors.CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = DramaStrokes.CardElevation),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(DramaSpacing.Lg),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f).padding(end = DramaSpacing.Md),
                verticalArrangement = Arrangement.spacedBy(DramaSpacing.Xs),
            ) {
                Text(
                    text = "自动连播",
                    fontSize = DramaTypeTokens.CardTitleSize,
                    fontWeight = FontWeight.Bold,
                    color = DramaColors.TextPrimary,
                )
                Text(
                    text = if (enabled) "当前开启：单集播完自动切至下一集" else "当前关闭：单集播完保持停驻当前集",
                    fontSize = DramaTypeTokens.BodySize,
                    color = DramaColors.TextSecondary,
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = onToggle,
                colors =
                    SwitchDefaults.colors(
                        checkedThumbColor = DramaColors.TextPrimary,
                        checkedTrackColor = DramaColors.AccentBrand,
                        uncheckedThumbColor = DramaColors.TextSecondary,
                        uncheckedTrackColor = DramaColors.CardSurfaceElevated,
                        uncheckedBorderColor = DramaColors.BorderHairline,
                    ),
                modifier =
                    Modifier
                        .testTag("settings_autoplay_toggle")
                        .semantics { contentDescription = "自动连播开关" },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsDefaultSpeedCard(
    selectedSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
) {
    Card(
        shape = DramaShapes.Medium,
        border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
        colors = CardDefaults.cardColors(containerColor = DramaColors.CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = DramaStrokes.CardElevation),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(DramaSpacing.Lg),
            verticalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
        ) {
            Text(
                text = "默认播放倍速",
                fontSize = DramaTypeTokens.CardTitleSize,
                fontWeight = FontWeight.Bold,
                color = DramaColors.TextPrimary,
            )
            Text(
                text = "修改后将与推荐页播放器倍速设置实时同步",
                fontSize = DramaTypeTokens.BodySize,
                color = DramaColors.TextSecondary,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
                verticalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
            ) {
                PLAYBACK_SPEED_OPTIONS.forEach { option ->
                    SettingsSpeedChip(
                        label = formatPlaybackSpeed(option),
                        selected = abs(option - selectedSpeed) < SPEED_EPSILON,
                        onClick = { onSelectSpeed(option) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSpeedChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val containerColor = if (selected) DramaColors.AccentSurfaceTint else DramaColors.CardSurfaceElevated
    val borderColor = if (selected) DramaColors.AccentBrand else DramaColors.BorderSubtle
    val textColor = if (selected) DramaColors.AccentBrand else DramaColors.TextSecondary
    Box(
        modifier =
            Modifier
                .defaultMinSize(
                    minWidth = MIN_INTERACTIVE_TARGET_DP.dp,
                    minHeight = MIN_INTERACTIVE_TARGET_DP.dp,
                ).testTag("settings_speed_$label")
                .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = DramaShapes.Pill,
            color = containerColor,
            border = BorderStroke(if (selected) DramaStrokes.Active else DramaStrokes.Hairline, borderColor),
        ) {
            Text(
                text = label,
                fontSize = DramaTypeTokens.ChipSize,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = textColor,
                modifier = Modifier.padding(horizontal = DramaSpacing.Md, vertical = DramaSpacing.Xs),
            )
        }
    }
}

@Composable
private fun SettingsClearCacheCard(
    summary: DramaCacheSummary,
    notice: String?,
    onClearCache: () -> Unit,
) {
    val summaryText =
        if (summary.cachedEpisodeCount > 0 || summary.cachedBytes > 0L) {
            "已缓存 ${summary.cachedEpisodeCount} 集 · ${formatDramaCacheSize(summary.cachedBytes)}"
        } else {
            "当前无视频缓存"
        }
    Card(
        shape = DramaShapes.Medium,
        border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
        colors = CardDefaults.cardColors(containerColor = DramaColors.CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = DramaStrokes.CardElevation),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(DramaSpacing.Lg),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f).padding(end = DramaSpacing.Md),
                verticalArrangement = Arrangement.spacedBy(DramaSpacing.Xs),
            ) {
                Text(
                    text = "清理视频缓存",
                    fontSize = DramaTypeTokens.CardTitleSize,
                    fontWeight = FontWeight.Bold,
                    color = DramaColors.TextPrimary,
                )
                Text(
                    text = notice ?: summaryText,
                    fontSize = DramaTypeTokens.BodySize,
                    color = if (notice != null) DramaColors.StatusCachedDot else DramaColors.TextSecondary,
                    modifier = Modifier.testTag("settings_cache_summary"),
                )
            }
            SettingsClearCacheActionButton(onClearCache = onClearCache)
        }
    }
}

@Composable
private fun SettingsClearCacheActionButton(onClearCache: () -> Unit) {
    Box(
        modifier =
            Modifier
                .defaultMinSize(
                    minWidth = MIN_INTERACTIVE_TARGET_DP.dp,
                    minHeight = MIN_INTERACTIVE_TARGET_DP.dp,
                ).testTag("settings_clear_cache")
                .semantics { contentDescription = "清缓存" }
                .clickable(onClick = onClearCache),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = DramaShapes.Pill,
            color = DramaColors.CardSurfaceElevated,
            border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
        ) {
            Text(
                text = "清缓存",
                fontSize = DramaTypeTokens.ChipSize,
                fontWeight = FontWeight.SemiBold,
                color = DramaColors.TextPrimary,
                modifier = Modifier.padding(horizontal = DramaSpacing.Md, vertical = DramaSpacing.Sm),
            )
        }
    }
}

@Composable
private fun SettingsTeenModePlaceholderCard() {
    Card(
        shape = DramaShapes.Medium,
        border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderSubtle),
        colors = CardDefaults.cardColors(containerColor = DramaColors.CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = DramaStrokes.CardElevation),
        modifier = Modifier.fillMaxWidth().testTag("settings_teen_mode_placeholder"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(DramaSpacing.Lg),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f).padding(end = DramaSpacing.Md),
                verticalArrangement = Arrangement.spacedBy(DramaSpacing.Xs),
            ) {
                Text(
                    text = "青少年模式",
                    fontSize = DramaTypeTokens.CardTitleSize,
                    fontWeight = FontWeight.Bold,
                    color = DramaColors.TextPrimary,
                )
                Text(
                    text = "内容分级与防沉迷时长保护暂未开放，敬请期待。",
                    fontSize = DramaTypeTokens.BodySize,
                    color = DramaColors.TextTertiary,
                )
            }
            Surface(
                shape = DramaShapes.Pill,
                color = DramaColors.CardSurfaceElevated,
                border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderSubtle),
            ) {
                Text(
                    text = "未开放",
                    fontSize = DramaTypeTokens.MicroBadgeSize,
                    color = DramaColors.TextTertiary,
                    modifier = Modifier.padding(horizontal = DramaSpacing.Sm, vertical = DramaSpacing.Xs),
                )
            }
        }
    }
}
