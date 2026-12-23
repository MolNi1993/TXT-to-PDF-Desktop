package app.txttopdf

import java.io.File
import java.util.Properties

/**
 * App settings in a small text file:
 * Windows `%APPDATA%\TXT to PDF Desktop`, Linux `~/.config/txt-to-pdf-desktop`.
 */
class AppSettings(private val file: File) {
    private val props = Properties()

    init {
        runCatching { if (file.exists()) file.inputStream().use { props.load(it) } }
    }

    var language: String
        get() = props.getProperty(KEY_LANGUAGE) ?: Languages.DEFAULT
        set(value) = put(KEY_LANGUAGE, value)

    /** Has the language been chosen on the first start? */
    var languageChosen: Boolean
        get() = props.getProperty(KEY_LANGUAGE_CHOSEN).toBoolean()
        set(value) = put(KEY_LANGUAGE_CHOSEN, value.toString())

    /** Time of the very first start (in place of Android's installation time). */
    val firstStart: Long
        get() = props.getProperty(KEY_FIRST_START)?.toLongOrNull()
            ?: System.currentTimeMillis().also { put(KEY_FIRST_START, it.toString()) }

    /** Debug log: minutes of logging after every app start (after the first 24 h). */
    var logMinutesAfterStart: Int
        get() = props.getProperty(KEY_LOG_MINUTES)?.toIntOrNull()?.coerceIn(1, LogPolicy.MAX_MINUTES)
            ?: LogPolicy.DEFAULT_MINUTES
        set(value) = put(KEY_LOG_MINUTES, value.coerceIn(1, LogPolicy.MAX_MINUTES).toString())

    /** Debug log: log permanently. */
    var logPermanent: Boolean
        get() = props.getProperty(KEY_LOG_PERMANENT).toBoolean()
        set(value) = put(KEY_LOG_PERMANENT, value.toString())

    @Synchronized
    private fun put(key: String, value: String) {
        props.setProperty(key, value)
        runCatching {
            file.parentFile.mkdirs()
            file.outputStream().use { props.store(it, null) }
        }
    }

    private companion object {
        const val KEY_LANGUAGE = "language"
        const val KEY_LANGUAGE_CHOSEN = "language_chosen"
        const val KEY_FIRST_START = "first_start"
        const val KEY_LOG_MINUTES = "log_minutes_after_start"
        const val KEY_LOG_PERMANENT = "log_permanent"
    }
}
