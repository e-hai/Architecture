package xxx.yyy.zzz.feature.drama.impl

/**
 * 短剧播放页本地偏好键命名空间。
 * 与后续 D-05 观看进度/设置存储共用统一的 `settings.` 键空间前缀。
 */
internal object DramaSettingsKeys {
    const val PREFIX: String = "settings."
    const val PLAYBACK_SPEED: String = "${PREFIX}playback.speed"
    const val AUTO_PLAY_NEXT: String = "${PREFIX}playback.auto_play_next"
}
