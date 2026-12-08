package xxx.yyy.zzz.feature.drama.impl

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import xxx.yyy.zzz.feature.drama.api.DramaEpisode
import xxx.yyy.zzz.feature.drama.api.SECOND_DRAMA_ID

internal const val GUARD_PIN_LENGTH: Int = 4
private const val HEX_RADIX: Int = 16
private const val FNV_OFFSET_BASIS: Long = -3750763034362895579L // 0xcbf29ce484222325L
private const val FNV_PRIME: Long = 1099511628211L // 0x100000001b3L
private const val DIGEST_ROUNDS: Int = 6
private const val PIN_SALT: String = "kmp.drama.guard.v1"

/**
 * 本地受限制剧目集合：开启青少年模式后，《暮色回响》(`drama_twilight_echo`，含第 4/5 集，悬疑/反转题材) 在全内容面不可见并禁止播放。
 */
internal val RestrictedDramaIds: Set<String> = setOf(SECOND_DRAMA_ID)

/**
 * 判断指定剧目在当前保护态下是否被屏蔽。
 */
internal fun isDramaBlocked(
    dramaId: String,
    guardEnabled: Boolean,
): Boolean = guardEnabled && dramaId in RestrictedDramaIds

/**
 * 判断指定单集在当前保护态下是否被屏蔽。
 */
internal fun isEpisodeBlocked(
    episode: DramaEpisode?,
    guardEnabled: Boolean,
): Boolean = episode != null && isDramaBlocked(dramaId = episode.dramaId, guardEnabled = guardEnabled)

/**
 * 按当前保护态过滤本地片单；若某集所属剧目受限，则在推荐流、剧场、搜索、榜单与相关推荐中统一排除。
 */
internal fun filterVisibleEpisodes(
    episodes: ImmutableList<DramaEpisode>,
    guardEnabled: Boolean,
): ImmutableList<DramaEpisode> {
    if (!guardEnabled) return episodes
    val filtered = episodes.filterNot { episode -> episode.dramaId in RestrictedDramaIds }
    return if (filtered.isEmpty()) persistentListOf() else filtered.toImmutableList()
}

/**
 * 校验用户输入是否为固定 4 位数字 PIN。
 */
internal fun isValidGuardPin(pin: String): Boolean = pin.length == GUARD_PIN_LENGTH && pin.all { ch -> ch in '0'..'9' }

/**
 * 对 4 位数字 PIN 生成加盐多轮 64 位摘要十六进制串，确保存储层不落明文。
 */
internal fun computeGuardPinDigest(pin: String): String {
    var accA = FNV_OFFSET_BASIS
    var accB = FNV_OFFSET_BASIS xor PIN_SALT.length.toLong()
    val material = "$PIN_SALT:$pin:$PIN_SALT"
    repeat(DIGEST_ROUNDS) { round ->
        accA = accA xor (round + 1).toLong()
        material.forEach { ch ->
            accA = (accA xor ch.code.toLong()) * FNV_PRIME
            accB = (accB xor (ch.code.toLong() + round)) * FNV_PRIME
        }
    }
    return "${accA.toULong().toString(HEX_RADIX)}_${accB.toULong().toString(HEX_RADIX)}"
}
