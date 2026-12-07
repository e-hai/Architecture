package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.ImmutableList
import xxx.yyy.zzz.core.ui.DramaColors
import xxx.yyy.zzz.core.ui.DramaShapes
import xxx.yyy.zzz.core.ui.DramaSpacing
import xxx.yyy.zzz.core.ui.DramaStatusChip
import xxx.yyy.zzz.core.ui.DramaStatusTone
import xxx.yyy.zzz.core.ui.DramaStrokes
import xxx.yyy.zzz.core.ui.DramaTypeTokens
import xxx.yyy.zzz.feature.drama.api.DramaSeriesInfo

private const val RELATED_CARD_WIDTH_DP = 160
private const val RELATED_POSTER_HEIGHT_DP = 76

private val relatedPosterGradient =
    listOf(
        Color(0xFF262B3D),
        Color(0xFF141620),
    )

/**
 * 剧集详情页（D-19）底部同题材本地推荐横滑区。
 */
@Composable
internal fun DramaInfoRelatedSection(
    relatedSeries: ImmutableList<DramaSeriesInfo>,
    onOpenRelatedDrama: (String) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(DramaSpacing.Sm),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "相关推荐",
                fontSize = DramaTypeTokens.CardTitleSize,
                fontWeight = FontWeight.Bold,
                color = DramaColors.TextPrimary,
            )
            Text(
                text = "同题材目录 · 可横滑",
                fontSize = DramaTypeTokens.ChipSize,
                color = DramaColors.TextSecondary,
            )
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(DramaSpacing.Md),
            modifier = Modifier.fillMaxWidth().testTag("drama_info_related_row"),
        ) {
            items(relatedSeries, key = { item -> item.dramaId }) { related ->
                RelatedDramaCard(
                    series = related,
                    onClick = { onOpenRelatedDrama(related.dramaId) },
                )
            }
        }
    }
}

@Composable
private fun RelatedDramaCard(
    series: DramaSeriesInfo,
    onClick: () -> Unit,
) {
    Card(
        shape = DramaShapes.Medium,
        border = BorderStroke(DramaStrokes.Hairline, DramaColors.BorderHairline),
        colors = CardDefaults.cardColors(containerColor = DramaColors.CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = DramaStrokes.CardElevation),
        modifier =
            Modifier
                .width(RELATED_CARD_WIDTH_DP.dp)
                .defaultMinSize(minHeight = MIN_INTERACTIVE_TARGET_DP.dp)
                .testTag("drama_info_related_${series.dramaId}")
                .clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            RelatedDramaPosterThumb(
                updateStatusLabel = series.updateStatusLabel,
                totalEpisodes = series.totalEpisodes,
            )
            RelatedDramaMetaBody(series = series)
        }
    }
}

@Composable
private fun RelatedDramaPosterThumb(
    updateStatusLabel: String,
    totalEpisodes: Int,
) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(RELATED_POSTER_HEIGHT_DP.dp)
                .background(Brush.verticalGradient(relatedPosterGradient))
                .padding(DramaSpacing.Sm),
    ) {
        DramaStatusChip(
            label = updateStatusLabel,
            tone = DramaStatusTone.NEUTRAL,
            modifier = Modifier.align(Alignment.TopStart),
        )
        Text(
            text = "全 $totalEpisodes 集",
            fontSize = DramaTypeTokens.MicroBadgeSize,
            fontWeight = FontWeight.SemiBold,
            color = DramaColors.TextPrimary,
            modifier = Modifier.align(Alignment.BottomStart),
        )
    }
}

@Composable
private fun RelatedDramaMetaBody(series: DramaSeriesInfo) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(DramaSpacing.Md),
        verticalArrangement = Arrangement.spacedBy(DramaSpacing.Xs),
    ) {
        Text(
            text = "《${series.dramaTitle}》",
            fontSize = DramaTypeTokens.CardTitleSize,
            fontWeight = FontWeight.Bold,
            color = DramaColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (series.genres.isNotEmpty()) {
            Text(
                text = series.genres.joinToString(" · "),
                fontSize = DramaTypeTokens.MicroBadgeSize,
                color = DramaColors.AccentBrand,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = series.synopsis,
            fontSize = DramaTypeTokens.ChipSize,
            color = DramaColors.TextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
