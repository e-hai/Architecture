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
        viewModel { params ->
            val initialIndex = params.getOrNull<Int>() ?: 0
            DramaFeedViewModel(
                initialIndex = initialIndex,
                keyValueStorage = getOrNull(),
                userStateRepository = getOrNull(),
            )
        }
    }
