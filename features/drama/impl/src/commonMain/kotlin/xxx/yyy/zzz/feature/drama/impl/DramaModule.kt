package xxx.yyy.zzz.feature.drama.impl

import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * 短剧竖滑 Feed 业务模块 Koin 依赖注入声明。
 */
val dramaModule =
    module {
        single {
            DramaUserStateRepository(
                keyValueStorage = getOrNull(),
            )
        }
        single {
            DramaCommentRepository(
                keyValueStorage = getOrNull(),
            )
        }
        single {
            ContentGuardRepository(
                keyValueStorage = getOrNull(),
            )
        }
        viewModel { params ->
            val initialIndex = params.getOrNull<Int>() ?: 0
            val guardRepo: ContentGuardRepository? = getOrNull()
            val allEpisodes = DramaSampleCatalog.defaultEpisodes
            val targetEpisodeId = allEpisodes.getOrNull(initialIndex)?.id
            val visibleEpisodes =
                filterVisibleEpisodes(
                    episodes = allEpisodes,
                    guardEnabled = guardRepo?.isGuardEnabledSync() == true,
                )
            val mappedIndex =
                targetEpisodeId?.let { id -> visibleEpisodes.indexOfFirst { it.id == id } }?.takeIf { it >= 0 } ?: 0
            DramaFeedViewModel(
                episodes = visibleEpisodes,
                initialIndex = mappedIndex,
                keyValueStorage = getOrNull(),
                userStateRepository = getOrNull(),
            )
        }
    }
