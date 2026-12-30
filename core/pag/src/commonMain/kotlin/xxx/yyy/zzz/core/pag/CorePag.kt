package xxx.yyy.zzz.core.pag

import io.github.pagkit.cache.PagDiskCache
import io.github.pagkit.model.PagFont
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.concurrent.Volatile

/**
 * 跨平台静态 PAG 动效门面（CorePag）。
 * 集中管理全局缓存池、字体注册与异步预加载。
 */
object CorePag {
    private const val DEFAULT_DISK_CACHE_BYTES = 256L * 1024L * 1024L

    @Volatile
    private var isInitialized = false

    private val defaultPreloadScope: CoroutineScope by lazy {
        CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }

    @Volatile
    private var customPreloadScope: CoroutineScope? = null

    @Volatile
    private var preloadLoader: suspend (String) -> Any? = { url -> PagDiskCache.loadFromUrl(url) }

    /**
     * 初始化 PAG 动效引擎与全局缓存（使用默认 256MB 磁盘缓存）。
     */
    fun doInit() {
        doInit(DEFAULT_DISK_CACHE_BYTES)
    }

    /**
     * 初始化 PAG 动效引擎与全局缓存。
     *
     * @param maxDiskCacheBytes 最大磁盘缓存字节数
     */
    fun doInit(maxDiskCacheBytes: Long) {
        runCatching { PagDiskCache.setMaxDiskSize(maxDiskCacheBytes) }
        isInitialized = true
    }

    /**
     * 异步后台预热并下载网络 PAG 动效至本地磁盘缓存。
     * 复用带 [SupervisorJob] 的模块级作用域并捕获非取消异常，防止单次失败击穿作用域或遗漏回调。
     *
     * @param url 网络动效地址
     * @param onComplete 完成回调（命中或下载成功返回 true，失败返回 false）
     */
    fun preload(
        url: String,
        onComplete: ((Boolean) -> Unit)? = null,
    ) {
        val scope = customPreloadScope ?: defaultPreloadScope
        scope.launch {
            val success = loadPreloadSafely(url)
            onComplete?.invoke(success)
        }
    }

    private suspend fun loadPreloadSafely(url: String): Boolean {
        val loaded =
            runCatching {
                preloadLoader(url)
            }.onFailure { error ->
                if (error is CancellationException) throw error
            }.getOrNull()
        return loaded != null
    }

    /**
     * 注册自定义字体（支持 TTF / OTF 格式）。
     *
     * @param fontPath 本地文件路径或 Asset 路径
     * @param fontFamily 目标字体族名称
     * @param fontStyle 字体样式
     * @return 注册是否成功
     */
    fun registerFont(
        fontPath: String,
        fontFamily: String = "",
        fontStyle: String = "",
    ): Boolean =
        if (fontFamily.isNotEmpty() || fontStyle.isNotEmpty()) {
            PagFont.registerFont(fontPath, fontFamily, fontStyle) != null
        } else {
            PagFont.registerFont(fontPath) != null
        }

    /**
     * 清空全部 PAG 本地磁盘缓存。
     */
    fun clearCache() {
        runCatching { PagDiskCache.removeAll() }
    }

    /**
     * 检查 CorePag 引擎是否已完成初始化。
     */
    fun isReady(): Boolean = isInitialized

    /**
     * 供单测注入可控的协程作用域与预加载实现。
     */
    internal fun configurePreloadForTesting(
        scope: CoroutineScope,
        loader: suspend (String) -> Any?,
    ) {
        customPreloadScope = scope
        preloadLoader = loader
    }

    /**
     * 供单测重置门面状态与测试替身。
     */
    internal fun resetForTesting() {
        isInitialized = false
        customPreloadScope = null
        preloadLoader = { url -> PagDiskCache.loadFromUrl(url) }
    }
}
