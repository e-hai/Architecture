package xxx.yyy.zzz.core.pag

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * CorePag 门面契约单元测试。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CorePagTest {
    @BeforeTest
    fun setUp() {
        CorePag.resetForTesting()
    }

    @AfterTest
    fun tearDown() {
        CorePag.resetForTesting()
    }

    @Test
    fun testDoInitAndReady() {
        assertFalse(CorePag.isReady())
        CorePag.doInit(128L * 1024 * 1024)
        assertTrue(CorePag.isReady())
    }

    @Test
    fun testClearCache() {
        CorePag.clearCache()
        // 验证执行无异常
        assertTrue(true)
    }

    @Test
    fun testPreloadHandlesSuccessNullAndFailureWithoutBreakingScope() =
        runTest {
            val testScope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
            val results = mutableListOf<Boolean>()
            try {
                CorePag.configurePreloadForTesting(scope = testScope) { url ->
                    when (url) {
                        "https://example.com/fail.pag" -> error("simulated network failure")
                        "https://example.com/miss.pag" -> null
                        else -> "cached:$url"
                    }
                }

                CorePag.preload("https://example.com/fail.pag") { results.add(it) }
                CorePag.preload("https://example.com/miss.pag") { results.add(it) }
                CorePag.preload("https://example.com/ok.pag") { results.add(it) }
                advanceUntilIdle()

                assertEquals(listOf(false, false, true), results)
            } finally {
                testScope.cancel()
            }
        }

    @Test
    fun testPreloadRethrowsCancellationWithoutCompletingCallback() =
        runTest {
            val testScope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
            var cancelledCallbackInvoked = false
            var followUpResult: Boolean? = null
            try {
                CorePag.configurePreloadForTesting(scope = testScope) { url ->
                    if (url.endsWith("cancel.pag")) {
                        throw CancellationException("cancelled")
                    }
                    "cached:$url"
                }

                CorePag.preload("https://example.com/cancel.pag") { cancelledCallbackInvoked = true }
                CorePag.preload("https://example.com/after.pag") { followUpResult = it }
                advanceUntilIdle()

                assertFalse(cancelledCallbackInvoked)
                assertEquals(true, followUpResult)
            } finally {
                testScope.cancel()
            }
        }
}
