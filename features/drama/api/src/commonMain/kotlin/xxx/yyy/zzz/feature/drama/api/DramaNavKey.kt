package xxx.yyy.zzz.feature.drama.api

import kotlinx.serialization.Serializable
import xxx.yyy.zzz.core.navigation.NavKey

/**
 * 兼容保留的短剧 Feed 独立全屏路由键。
 */
@Serializable
data object DramaNavKey : NavKey

/**
 * 底部导航栏「推荐」Tab 根路由（短剧竖滑 Feed）。
 */
@Serializable
data object FeedNavKey : NavKey

/**
 * 底部导航栏「剧场」Tab 根路由（选集网格列表）。
 */
@Serializable
data object TheaterNavKey : NavKey

/**
 * 底部导航栏「我的」Tab 根路由（观看历史、收藏与设置入口）。
 */
@Serializable
data object MineNavKey : NavKey

/**
 * 从剧场或观看历史压栈进入指定剧集的沉浸式播放页路由。
 *
 * @property initialEpisodeIndex 起始定位的剧集索引（从 0 开始）
 */
@Serializable
data class DramaDetailNavKey(
    val initialEpisodeIndex: Int = 0,
) : NavKey

/**
 * D-19 独立剧集详情落地页路由（展示剧集基础信息、简介展开、同源选集、续播入口与同题材推荐）。
 *
 * @property dramaId 目标短剧唯一标识
 */
@Serializable
data class DramaInfoNavKey(
    val dramaId: String,
) : NavKey

/**
 * 剧场发现域独立搜索页路由（支持按剧名/题材实时检索本地目录并跳转至 [DramaInfoNavKey]）。
 */
@Serializable
data object DramaSearchNavKey : NavKey

/**
 * 剧场发现域独立榜单页路由（热播 / 飙升 / 新剧三榜，均基于本地目录真实字段实时计算排序）。
 */
@Serializable
data object DramaChartsNavKey : NavKey

/**
 * 「我的」Tab 下二级占位页面类型。
 */
@Serializable
enum class MineSection {
    /** 追剧收藏 */
    FAVORITES,

    /** 观看历史 */
    HISTORY,

    /** 离线下载 */
    DOWNLOADS,

    /** 应用设置 */
    SETTINGS,
}

/**
 * 「我的」Tab 压栈进入的二级功能页路由。
 *
 * @property section 对应功能分区标识
 */
@Serializable
data class MineSectionNavKey(
    val section: MineSection,
) : NavKey
