import org.gradle.api.Project

/** The version name every platform ships under: `ymusic.versionName` in gradle.properties. */
fun Project.appVersionName(): String = providers.gradleProperty("ymusic.versionName").get()

/** Lyre's own version, what Android and the updater go by: `lyre.version*` in gradle.properties. */
fun Project.lyreVersionName(): String = providers.gradleProperty("lyre.versionName").get()

fun Project.lyreVersionCode(): Int = providers.gradleProperty("lyre.versionCode").get().toInt()

/** The version code every platform ships under: `ymusic.versionCode` in gradle.properties. */
fun Project.appVersionCode(): Int = providers.gradleProperty("ymusic.versionCode").get().toInt()
