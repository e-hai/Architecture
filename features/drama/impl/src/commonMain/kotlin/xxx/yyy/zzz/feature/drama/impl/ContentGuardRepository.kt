package xxx.yyy.zzz.feature.drama.impl

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import xxx.yyy.zzz.core.datastore.KeyValueStorage
import xxx.yyy.zzz.core.log.CoreLog
import xxx.yyy.zzz.core.log.LogTags
import kotlin.concurrent.Volatile

internal const val GUARD_MAX_FAILED_ATTEMPTS: Int = 3
internal const val GUARD_COOLDOWN_MS: Long = 30_000L
private const val MS_PER_SECOND: Long = 1_000L

/**
 * 本地保护模式状态快照（不含明文 PIN 与摘要）。
 *
 * @property enabled 是否处于开启状态
 * @property hasPin 是否已设置本地 PIN 摘要
 * @property failedAttempts 当前连续输错次数
 * @property cooldownUntilMs 若触发冷却锁，解锁的单调毫秒时间点
 */
@Immutable
data class ContentGuardState(
    val enabled: Boolean = false,
    val hasPin: Boolean = false,
    val failedAttempts: Int = 0,
    val cooldownUntilMs: Long = 0L,
)

/**
 * 青少年模式 PIN 设置 / 验证 / 修改弹窗交互形态。
 */
internal enum class GuardPinDialogMode {
    ENABLE,
    DISABLE,
    CHANGE_PIN,
}

/**
 * PIN 校验与设置操作结果。
 */
sealed interface GuardPinActionResult {
    data object Success : GuardPinActionResult

    data class Error(
        val message: String,
    ) : GuardPinActionResult
}

/**
 * 本地青少年保护模式配置与 PIN 状态仓库（基于 [KeyValueStorage] 持久化，冷重启后生效；严格禁止明文记录 PIN）。
 */
class ContentGuardRepository(
    private val keyValueStorage: KeyValueStorage? = null,
    private val nowMs: () -> Long = ::defaultMonotonicNowMs,
) {
    private val writeMutex = Mutex()
    private val memoryEnabledFlow = MutableStateFlow("0")
    private val memoryDigestFlow = MutableStateFlow("")
    private val memoryAttemptsFlow = MutableStateFlow("0")
    private val cooldownUntilMsState = MutableStateFlow(0L)

    @Volatile
    private var latestEnabledSnapshot: Boolean = false

    private val enabledRawFlow: Flow<String?> =
        keyValueStorage?.stringFlow(DramaSettingsKeys.GUARD_ENABLED) ?: memoryEnabledFlow

    private val digestRawFlow: Flow<String?> =
        keyValueStorage?.stringFlow(DramaSettingsKeys.GUARD_PIN_DIGEST) ?: memoryDigestFlow

    private val attemptsRawFlow: Flow<String?> =
        keyValueStorage?.stringFlow(DramaSettingsKeys.GUARD_FAILED_ATTEMPTS) ?: memoryAttemptsFlow

    /** 跨页面共享的当前保护模式状态流（响应式反映冷启动从 DataStore 恢复的持久态）。 */
    val guardStateFlow: Flow<ContentGuardState> =
        combine(
            enabledRawFlow,
            digestRawFlow,
            attemptsRawFlow,
            cooldownUntilMsState,
        ) { enabledRaw, digestRaw, attemptsRaw, cooldownUntil ->
            val digest = digestRaw.orEmpty()
            val enabled = enabledRaw == "1" && digest.isNotBlank()
            ContentGuardState(
                enabled = enabled,
                hasPin = digest.isNotBlank(),
                failedAttempts = parseAttemptsCount(attemptsRaw),
                cooldownUntilMs = cooldownUntil,
            )
        }.onEach { snapshot ->
            latestEnabledSnapshot = snapshot.enabled
        }

    /** 同步读取最近一次观测到的开启状态，用作组合首帧 `initialValue` 兜底。 */
    fun isGuardEnabledSync(): Boolean = latestEnabledSnapshot

    /** 从持久存储读取最新的真实开启状态（支持冷重启单测与异步校验）。 */
    suspend fun isGuardEnabled(): Boolean {
        val digest = readDigestLocked()
        val enabled = (keyValueStorage?.getString(DramaSettingsKeys.GUARD_ENABLED) ?: memoryEnabledFlow.value) == "1"
        val resolved = enabled && digest.isNotBlank()
        latestEnabledSnapshot = resolved
        return resolved
    }

    /**
     * 设置 4 位数字 PIN 并开启保护模式。
     */
    suspend fun enableWithPin(
        pin: String,
        confirmPin: String,
    ): GuardPinActionResult =
        writeMutex.withLock {
            if (!isValidGuardPin(pin)) {
                return@withLock GuardPinActionResult.Error("请输入 4 位数字 PIN")
            }
            if (pin != confirmPin) {
                return@withLock GuardPinActionResult.Error("两次输入的 PIN 不一致")
            }
            val digest = computeGuardPinDigest(pin)
            withContext(NonCancellable) {
                writeValuesLocked(enabledRaw = "1", digest = digest, attempts = 0)
            }
            cooldownUntilMsState.value = 0L
            latestEnabledSnapshot = true
            CoreLog.i(LogTags.VIDEO, "DramaGuard mode enabled=true")
            GuardPinActionResult.Success
        }

    /**
     * 验证现有 PIN 后关闭保护模式；连续输错达上限时触发短暂冷却锁定。
     */
    suspend fun disableWithPin(pin: String): GuardPinActionResult =
        writeMutex.withLock {
            val verifyFailure = verifyCurrentPinLocked(pin)
            if (verifyFailure != null) return@withLock verifyFailure

            val existingDigest = readDigestLocked()
            withContext(NonCancellable) {
                writeValuesLocked(enabledRaw = "0", digest = existingDigest, attempts = 0)
            }
            cooldownUntilMsState.value = 0L
            latestEnabledSnapshot = false
            CoreLog.i(LogTags.VIDEO, "DramaGuard mode enabled=false")
            GuardPinActionResult.Success
        }

    /**
     * 在已开启状态下，校验原 PIN 后修改为新的 4 位数字 PIN。
     */
    suspend fun changePin(
        currentPin: String,
        newPin: String,
        confirmNewPin: String,
    ): GuardPinActionResult =
        writeMutex.withLock {
            val verifyFailure = verifyCurrentPinLocked(currentPin)
            if (verifyFailure != null) return@withLock verifyFailure
            if (!isValidGuardPin(newPin)) {
                return@withLock GuardPinActionResult.Error("新 PIN 须为 4 位数字")
            }
            if (newPin != confirmNewPin) {
                return@withLock GuardPinActionResult.Error("两次输入的新 PIN 不一致")
            }
            val nextDigest = computeGuardPinDigest(newPin)
            val currentEnabledRaw = keyValueStorage?.getString(DramaSettingsKeys.GUARD_ENABLED) ?: memoryEnabledFlow.value
            withContext(NonCancellable) {
                writeValuesLocked(enabledRaw = currentEnabledRaw, digest = nextDigest, attempts = 0)
            }
            cooldownUntilMsState.value = 0L
            CoreLog.i(LogTags.VIDEO, "DramaGuard credentials rotated")
            GuardPinActionResult.Success
        }

    private suspend fun verifyCurrentPinLocked(candidatePin: String): GuardPinActionResult.Error? {
        val currentMs = nowMs()
        val activeCooldown = cooldownUntilMsState.value
        if (activeCooldown > currentMs) {
            return GuardPinActionResult.Error("连续输错过多，请 ${computeRemainingSeconds(activeCooldown, currentMs)}s 后再试")
        }
        clearExpiredCooldownLocked(activeCooldown = activeCooldown, currentMs = currentMs)
        val expectedDigest = readDigestLocked()
        val valid = isValidGuardPin(candidatePin)
        val matched = valid && expectedDigest.isNotBlank() && computeGuardPinDigest(candidatePin) == expectedDigest
        return when {
            !valid -> GuardPinActionResult.Error("请输入 4 位数字 PIN")
            matched -> null
            else -> recordFailedPinAttemptLocked(currentMs)
        }
    }

    private suspend fun clearExpiredCooldownLocked(
        activeCooldown: Long,
        currentMs: Long,
    ) {
        if (activeCooldown > 0L && activeCooldown <= currentMs) {
            cooldownUntilMsState.value = 0L
            withContext(NonCancellable) {
                writeAttemptsLocked(0)
            }
        }
    }

    private suspend fun recordFailedPinAttemptLocked(currentMs: Long): GuardPinActionResult.Error {
        val nextAttempts = readAttemptsLocked() + 1
        withContext(NonCancellable) {
            writeAttemptsLocked(nextAttempts)
        }
        return if (nextAttempts >= GUARD_MAX_FAILED_ATTEMPTS) {
            val unlockAtMs = currentMs + GUARD_COOLDOWN_MS
            cooldownUntilMsState.value = unlockAtMs
            val waitSec = computeRemainingSeconds(unlockAtMs, currentMs)
            CoreLog.w(LogTags.VIDEO, "DramaGuard verify locked attempts=$nextAttempts cooldownSec=$waitSec")
            GuardPinActionResult.Error("PIN 错误已达 $GUARD_MAX_FAILED_ATTEMPTS 次，请 ${waitSec}s 后再试")
        } else {
            val remainingTries = GUARD_MAX_FAILED_ATTEMPTS - nextAttempts
            CoreLog.w(LogTags.VIDEO, "DramaGuard verify failed remainingTries=$remainingTries")
            GuardPinActionResult.Error("PIN 错误，还可尝试 $remainingTries 次")
        }
    }

    private suspend fun readDigestLocked(): String =
        keyValueStorage?.getString(DramaSettingsKeys.GUARD_PIN_DIGEST) ?: memoryDigestFlow.value

    private suspend fun readAttemptsLocked(): Int =
        parseAttemptsCount(keyValueStorage?.getString(DramaSettingsKeys.GUARD_FAILED_ATTEMPTS) ?: memoryAttemptsFlow.value)

    private suspend fun writeAttemptsLocked(attempts: Int) {
        val raw = attempts.toString()
        memoryAttemptsFlow.value = raw
        keyValueStorage?.putString(DramaSettingsKeys.GUARD_FAILED_ATTEMPTS, raw)
    }

    private suspend fun writeValuesLocked(
        enabledRaw: String,
        digest: String,
        attempts: Int,
    ) {
        val attemptsRaw = attempts.toString()
        memoryEnabledFlow.value = enabledRaw
        memoryDigestFlow.value = digest
        memoryAttemptsFlow.value = attemptsRaw
        keyValueStorage?.putString(DramaSettingsKeys.GUARD_ENABLED, enabledRaw)
        keyValueStorage?.putString(DramaSettingsKeys.GUARD_PIN_DIGEST, digest)
        keyValueStorage?.putString(DramaSettingsKeys.GUARD_FAILED_ATTEMPTS, attemptsRaw)
    }
}

private fun parseAttemptsCount(raw: String?): Int =
    raw
        ?.toIntOrNull()
        ?.coerceIn(0, GUARD_MAX_FAILED_ATTEMPTS)
        ?: 0

private fun computeRemainingSeconds(
    cooldownUntilMs: Long,
    currentMs: Long,
): Int {
    val diff = cooldownUntilMs - currentMs
    if (diff <= 0L) return 0
    return ((diff + MS_PER_SECOND - 1L) / MS_PER_SECOND).toInt()
}
