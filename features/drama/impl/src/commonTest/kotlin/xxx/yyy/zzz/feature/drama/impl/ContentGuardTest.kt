package xxx.yyy.zzz.feature.drama.impl

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import xxx.yyy.zzz.core.datastore.FakeKeyValueStorage
import xxx.yyy.zzz.feature.drama.api.DEFAULT_DRAMA_ID
import xxx.yyy.zzz.feature.drama.api.SECOND_DRAMA_ID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ContentGuardTest {
    @Test
    fun guardDefaultsOffAndPersistsEnabledAndDigestedPinAcrossRestart() =
        runBlocking {
            val storage = FakeKeyValueStorage()
            val repo = ContentGuardRepository(keyValueStorage = storage)
            assertFalse(repo.isGuardEnabledSync())
            assertFalse(repo.guardStateFlow.first().enabled)

            val mismatch = repo.enableWithPin(pin = "2580", confirmPin = "2581")
            assertTrue(mismatch is GuardPinActionResult.Error)
            assertFalse(repo.isGuardEnabledSync())

            val badFormat = repo.enableWithPin(pin = "12ab", confirmPin = "12ab")
            assertTrue(badFormat is GuardPinActionResult.Error)

            val ok = repo.enableWithPin(pin = "2580", confirmPin = "2580")
            assertEquals(GuardPinActionResult.Success, ok)
            assertTrue(repo.isGuardEnabledSync())

            // 存储中的摘要不可等于明文 PIN
            val storedDigest = storage.getString(DramaSettingsKeys.GUARD_PIN_DIGEST).orEmpty()
            assertTrue(storedDigest.isNotBlank())
            assertNotEquals("2580", storedDigest)
            assertFalse(storedDigest.contains("2580"))

            // 模拟杀进程重开后仍保持开启并认得同一 PIN
            val restarted = ContentGuardRepository(keyValueStorage = storage)
            assertTrue(restarted.isGuardEnabled())
            assertTrue(restarted.guardStateFlow.first().enabled)
            assertEquals(GuardPinActionResult.Success, restarted.disableWithPin("2580"))
            assertFalse(restarted.isGuardEnabled())
        }

    @Test
    fun wrongPinTriggersRemainingTriesAndCooldownLockoutAndSupportsChangePin() =
        runBlocking {
            var clockMs = 1_000L
            val storage = FakeKeyValueStorage()
            val repo = ContentGuardRepository(keyValueStorage = storage, nowMs = { clockMs })
            assertEquals(GuardPinActionResult.Success, repo.enableWithPin("2580", "2580"))

            val err1 = repo.disableWithPin("9999") as GuardPinActionResult.Error
            assertTrue(err1.message.contains("2"))
            val err2 = repo.disableWithPin("9999") as GuardPinActionResult.Error
            assertTrue(err2.message.contains("1"))
            val err3 = repo.disableWithPin("9999") as GuardPinActionResult.Error
            assertTrue(err3.message.contains("30s") || err3.message.contains("3 次"))
            assertTrue(repo.isGuardEnabledSync())

            // 冷却期内即使输入正确 PIN 也应拦截
            val blockedDuringCooldown = repo.disableWithPin("2580") as GuardPinActionResult.Error
            assertTrue(blockedDuringCooldown.message.contains("后再试"))

            // 推进超过 30 秒冷却时间后，可验证原 PIN 修改新 PIN
            clockMs += GUARD_COOLDOWN_MS + 100L
            assertEquals(GuardPinActionResult.Success, repo.changePin(currentPin = "2580", newPin = "1357", confirmNewPin = "1357"))
            assertTrue(repo.isGuardEnabledSync())

            // 旧 PIN 失效，新 PIN 可正常关闭
            assertTrue(repo.disableWithPin("2580") is GuardPinActionResult.Error)
            assertEquals(GuardPinActionResult.Success, repo.disableWithPin("1357"))
            assertFalse(repo.isGuardEnabledSync())
        }

    @Test
    fun filteringRemovesRestrictedDramaAcrossAllContentSurfaces() {
        val allEpisodes = DramaSampleCatalog.defaultEpisodes
        val offSummary = computeGenreCountSummary(allEpisodes, ALL_GENRE_LABEL)
        assertEquals(4, offSummary.dramaCount)
        assertEquals(9, offSummary.episodeCount)

        val visible = filterVisibleEpisodes(allEpisodes, guardEnabled = true)
        val onSummary = computeGenreCountSummary(visible, ALL_GENRE_LABEL)
        assertEquals(3, onSummary.dramaCount)
        assertEquals(7, onSummary.episodeCount)
        assertTrue(visible.none { it.dramaId == SECOND_DRAMA_ID })

        // 搜索与榜单不再包含《暮色回响》
        assertTrue(searchLocalCatalogSeries(query = "暮色", episodes = visible).isEmpty())
        assertEquals(3, searchLocalCatalogSeries(query = "", episodes = visible).size)
        assertEquals(3, buildDramaChartEntries(DramaChartType.HOT, visible).size)
        assertTrue(buildDramaChartEntries(DramaChartType.RISING, visible).none { it.series.dramaId == SECOND_DRAMA_ID })

        // 相关推荐也过滤《暮色回响》（《星夜契约》从 3 个相关推荐减为 2 个）
        val offDetail =
            buildDramaSeriesDetailUiModel(
                dramaId = DEFAULT_DRAMA_ID,
                episodes = allEpisodes,
                followedDramaIds = emptySet(),
                historyRecords = emptyList(),
                activeEpisodeId = null,
                guardEnabled = false,
            )!!
        val onDetail =
            buildDramaSeriesDetailUiModel(
                dramaId = DEFAULT_DRAMA_ID,
                episodes = allEpisodes,
                followedDramaIds = emptySet(),
                historyRecords = emptyList(),
                activeEpisodeId = null,
                guardEnabled = true,
            )!!
        assertEquals(3, offDetail.relatedSeries.size)
        assertEquals(2, onDetail.relatedSeries.size)
        assertTrue(onDetail.relatedSeries.none { it.dramaId == SECOND_DRAMA_ID })

        // FeedViewModel 应用可见列表后移除受限集并在当前集被屏蔽时安全回退
        val vm = DramaFeedViewModel(episodes = allEpisodes, initialIndex = 3) // drama_ep_04 (《暮色回响》)
        assertEquals(
            "drama_ep_04",
            vm.uiState.value.episodes[vm.uiState.value.activeIndex]
                .id,
        )
        vm.applyVisibleEpisodes(visible)
        assertEquals(7, vm.uiState.value.episodes.size)
        assertEquals(
            "drama_ep_01",
            vm.uiState.value.episodes[vm.uiState.value.activeIndex]
                .id,
        )
    }
}
