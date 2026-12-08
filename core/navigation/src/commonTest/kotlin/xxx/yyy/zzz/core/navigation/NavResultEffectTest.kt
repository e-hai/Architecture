package xxx.yyy.zzz.core.navigation

import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composition
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Serializable
private data object SearchTabKey : NavKey

@Serializable
private data object ProfileTabKey : NavKey

@Serializable
private data object SearchPickerKey : NavKey

@Serializable
private data object SearchFilterKey : NavKey

@Serializable
private data class SearchPickPayload(
    val itemId: String,
    val keyword: String,
)

private data object SearchPickResultKey : NavResultKey<SearchPickPayload> {
    override val id: String = "search.select_item"
    override val serializer: KSerializer<SearchPickPayload> = SearchPickPayload.serializer()
}

private const val FRAME_STEP_NANOS = 16_000_000L
private const val SETTLE_FRAME_COUNT = 2
private const val RECOMPOSE_REPEAT_COUNT = 3
private const val EXPECTED_SINGLE_DELIVERY = 1

private class EmptyNode

private class EmptyApplier : AbstractApplier<EmptyNode>(EmptyNode()) {
    override fun insertTopDown(
        index: Int,
        instance: EmptyNode,
    ) = Unit

    override fun insertBottomUp(
        index: Int,
        instance: EmptyNode,
    ) = Unit

    override fun remove(
        index: Int,
        count: Int,
    ) = Unit

    override fun move(
        from: Int,
        to: Int,
        count: Int,
    ) = Unit

    override fun onClear() = Unit
}

/**
 * [NavResultEffect] Compose 生命周期与一次性消费契约测试。
 *
 * 验证接收方回到栈顶前不会提前消费、消费后重组不再重复触发、以及多一级 Tab 作用域下的隔离消费。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NavResultEffectTest : NavigationComposeTest() {
    @Test
    fun testEffectDoesNotConsumeBeforeOwnerReturnsToTopAndConsumesOnceOnReturn() =
        runTest {
            val state = NavigationState(startKey = SearchTabKey, topLevelKeys = setOf(SearchTabKey, ProfileTabKey))
            val navigator = Navigator(state)
            val received = mutableListOf<SearchPickPayload>()
            val recomposeTick = mutableIntStateOf(0)
            val payload = SearchPickPayload(itemId = "item_101", keyword = "compose")

            runWithComposition(
                content = {
                    @Suppress("UNUSED_EXPRESSION")
                    recomposeTick.intValue
                    NavResultEffect(
                        navigator = navigator,
                        ownerKey = SearchTabKey,
                        resultKey = SearchPickResultKey,
                        onResult = { received.add(it) },
                    )
                },
            ) { pumpFrames ->
                // 进入二级选择页并写入返回结果，但尚未退栈
                navigator.navigate(SearchPickerKey)
                navigator.setResult(SearchPickResultKey, payload)
                pumpFrames()
                assertTrue(received.isEmpty())
                assertTrue(navigator.hasResult(SearchPickResultKey))

                // 再压入更深层页面后退回选择页，发起方仍未成为栈顶，不能提前消费
                navigator.navigate(SearchFilterKey)
                pumpFrames()
                assertTrue(received.isEmpty())
                assertTrue(navigator.hasResult(SearchPickResultKey))

                navigator.goBack()
                pumpFrames()
                assertTrue(received.isEmpty())
                assertTrue(navigator.hasResult(SearchPickResultKey))

                // 退回发起方 SearchTabKey 成为栈顶，应立即消费一次
                navigator.goBack()
                pumpFrames()
                assertEquals(listOf(payload), received)
                assertFalse(navigator.hasResult(SearchPickResultKey))

                // 多次强制重组后仍只触发一次
                repeat(RECOMPOSE_REPEAT_COUNT) {
                    recomposeTick.intValue += 1
                    pumpFrames()
                }
                assertEquals(EXPECTED_SINGLE_DELIVERY, received.size)
            }
        }

    @Test
    fun testEffectConsumesGoBackWithResultOnceAndIsolatesTopLevelScopes() =
        runTest {
            val state = NavigationState(startKey = SearchTabKey, topLevelKeys = setOf(SearchTabKey, ProfileTabKey))
            val navigator = Navigator(state)
            val searchReceived = mutableListOf<SearchPickPayload>()
            val profileReceived = mutableListOf<SearchPickPayload>()
            val searchPayload = SearchPickPayload(itemId = "item_202", keyword = "navigation")
            val nextPayload = SearchPickPayload(itemId = "item_303", keyword = "multiplatform")

            runWithComposition(
                content = {
                    NavResultEffect(
                        navigator = navigator,
                        ownerKey = SearchTabKey,
                        resultKey = SearchPickResultKey,
                        onResult = { searchReceived.add(it) },
                    )
                    NavResultEffect(
                        navigator = navigator,
                        ownerKey = ProfileTabKey,
                        resultKey = SearchPickResultKey,
                        onResult = { profileReceived.add(it) },
                    )
                },
            ) { pumpFrames ->
                // 先测试 goBackWithResult 原子回退并一次性投递
                navigator.navigate(SearchPickerKey)
                pumpFrames()
                assertTrue(navigator.goBackWithResult(SearchPickResultKey, searchPayload))
                pumpFrames()
                assertEquals(listOf(searchPayload), searchReceived)
                assertTrue(profileReceived.isEmpty())

                // 在 SearchTabKey 作用域挂起未消费结果后切至 ProfileTabKey，互不串台
                navigator.navigate(SearchPickerKey)
                navigator.setResult(SearchPickResultKey, nextPayload)
                navigator.navigate(ProfileTabKey)
                pumpFrames()
                assertTrue(profileReceived.isEmpty())
                assertEquals(EXPECTED_SINGLE_DELIVERY, searchReceived.size)

                // 返回 SearchTabKey 栈顶后才消费挂起结果
                navigator.goBack()
                navigator.goBack()
                pumpFrames()
                assertEquals(listOf(searchPayload, nextPayload), searchReceived)
                assertTrue(profileReceived.isEmpty())
            }
        }

    private suspend fun TestScope.runWithComposition(
        content: @androidx.compose.runtime.Composable () -> Unit,
        block: (pumpFrames: () -> Unit) -> Unit,
    ) {
        val frameClock = BroadcastFrameClock()
        val recomposer = Recomposer(coroutineContext + frameClock)
        val recomposeJob =
            launch(context = frameClock, start = CoroutineStart.UNDISPATCHED) {
                recomposer.runRecomposeAndApplyChanges()
            }
        val composition = Composition(EmptyApplier(), recomposer)
        var frameNanos = FRAME_STEP_NANOS
        val pumpFrames = {
            repeat(SETTLE_FRAME_COUNT) {
                Snapshot.sendApplyNotifications()
                runCurrent()
                frameClock.sendFrame(frameNanos)
                frameNanos += FRAME_STEP_NANOS
                runCurrent()
            }
        }
        try {
            composition.setContent(content)
            pumpFrames()
            block(pumpFrames)
        } finally {
            composition.dispose()
            recomposer.cancel()
            recomposeJob.cancel()
        }
    }
}
