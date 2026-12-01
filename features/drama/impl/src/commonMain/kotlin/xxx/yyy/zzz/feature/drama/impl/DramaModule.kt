package xxx.yyy.zzz.feature.drama.impl

import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * 短剧竖滑 Feed 业务模块 Koin 依赖注入声明。
 */
val dramaModule =
    module {
        // 使用显式 lambda 保留默认片单参数，避免 Koin viewModelOf 尝试解析 ImmutableList 依赖
        viewModel { DramaFeedViewModel() }
    }
