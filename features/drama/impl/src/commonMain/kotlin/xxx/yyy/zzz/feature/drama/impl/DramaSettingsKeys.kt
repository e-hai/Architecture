package xxx.yyy.zzz.feature.drama.impl

/**
 * 短剧播放页本地偏好键命名空间。
 * 与后续 D-05 观看进度/设置存储共用统一的 `settings.` 键空间前缀。
 */
internal object DramaSettingsKeys {
    const val PREFIX: String = "settings."
    const val PLAYBACK_SPEED: String = "${PREFIX}playback.speed"
    const val AUTO_PLAY_NEXT: String = "${PREFIX}playback.auto_play_next"
    const val FOLLOWED_DRAMA_IDS: String = "${PREFIX}drama.followed_ids"
    const val LIKED_EPISODE_IDS: String = "${PREFIX}drama.liked_episode_ids"
    const val WATCH_HISTORY: String = "${PREFIX}drama.watch_history"
    const val USER_COMMENTS: String = "${PREFIX}drama.user_comments"
    const val LIKED_COMMENT_IDS: String = "${PREFIX}drama.liked_comment_ids"
    const val GUARD_ENABLED: String = "${PREFIX}drama.guard_enabled"
    const val GUARD_PIN_DIGEST: String = "${PREFIX}drama.guard_pin_digest"
    const val GUARD_FAILED_ATTEMPTS: String = "${PREFIX}drama.guard_failed_attempts"
}
