package io.ymusic.ui

import io.ymusic.remoteconfig.RemoteConfigData

/** Lyre's home: its source, its issues and the releases it updates itself from. */
const val LYRE_REPOSITORY = "https://github.com/Shadeed20/Lyre"

/** The app's links and contact address: the remote config's value when it sends one, else the built-in one. */
internal class AppLinks(config: RemoteConfigData?) {
    val website: String = config?.features?.websiteUrl ?: "https://ymusic.io"
    val telegram: String = config?.features?.telegramUrl ?: "https://t.me/ymusic_io"
    val feedbackEmail: String = config?.features?.feedbackEmail ?: "feedback@ymusic.io"
    val feedbackIssue: String = config?.features?.feedbackIssueUrl ?: "$LYRE_REPOSITORY/issues/new"
    val sourceCode: String = config?.features?.sourceCodeUrl ?: LYRE_REPOSITORY
    val terms: String = config?.features?.termsUrl ?: "https://github.com/ymusic-io/YMusicV4/blob/master/TERMS.md"
    val changelog: String = config?.features?.changelogUrl ?: "$LYRE_REPOSITORY/releases"
}
