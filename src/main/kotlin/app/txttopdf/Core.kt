package app.txttopdf

import java.io.File
import java.util.Locale
import java.util.Properties

/** Name and version shown in the app; the version is written by the build (see build.gradle.kts). */
object AppInfo {
    const val NAME = "TXT to PDF Desktop"
    const val ID = "txt-to-pdf-desktop"

    val version: String by lazy {
        val props = Properties()
        AppInfo::class.java.getResourceAsStream("/app.properties")?.use { props.load(it) }
        props.getProperty("version", "dev")
    }
}

enum class Mode { FILES, FOLDER }

/** Current state of the conversion, shared between the worker and the UI. */
sealed interface JobState {
    data object Idle : JobState

    data class Running(
        val startedAt: Long,
        val fraction: Float,
        val fileIndex: Int,
        val fileCount: Int,
        val fileName: String,
    ) : JobState

    data class Finished(
        val ok: Int,
        val total: Int,
        val failures: List<FailedFile>,
        val cancelled: Boolean,
        val durationMs: Long,
        val outputFolder: File?,
    ) : JobState
}

/** A file that could not be converted; the text is looked up in the current UI language. */
data class FailedFile(val name: String, val reason: S?, val detail: String?)

/** A selectable UI language (the name is always shown in the language itself). */
data class AppLanguage(val tag: String, val nativeName: String)

object Languages {
    val all = listOf(
        AppLanguage("de", "Deutsch"),
        AppLanguage("en", "English"),
        AppLanguage("zh", "中文（普通话）"),
        AppLanguage("hi", "हिन्दी"),
        AppLanguage("es", "Español"),
        AppLanguage("fr", "Français"),
        AppLanguage("ar", "العربية"),
        AppLanguage("bn", "বাংলা"),
        AppLanguage("pt", "Português"),
        AppLanguage("ru", "Русский"),
        AppLanguage("ur", "اردو"),
    )

    const val DEFAULT = "en"

    fun byTag(tag: String): AppLanguage =
        all.firstOrNull { it.tag == tag } ?: all.first { it.tag == DEFAULT }

    fun locale(tag: String): Locale = when (tag) {
        "zh" -> Locale.SIMPLIFIED_CHINESE
        else -> Locale.forLanguageTag(tag)
    }
}

/** Which files count as text files. */
object TextFiles {
    /** Extensions offered in the file dialog and accepted by drag and drop. */
    val extensions = setOf("txt", "text", "log")

    fun isText(file: File): Boolean = file.isFile && file.extension.lowercase(Locale.ROOT) in extensions

    /** All .txt files directly inside [folder], sorted by name. */
    fun inFolder(folder: File): List<File> =
        folder.listFiles { f -> f.isFile && f.name.lowercase(Locale.ROOT).endsWith(".txt") }
            ?.sortedBy { it.name.lowercase(Locale.ROOT) } ?: emptyList()
}

/**
 * When is the debug log active?
 * - during the first 24 hours after the first start,
 * - afterwards only during the first [minutesAfterStart] minutes after each app start,
 * - always if [permanent] is set or it was activated manually for this session.
 */
data class LogPolicy(
    val installTime: Long,
    val appStartTime: Long,
    val minutesAfterStart: Int,
    val permanent: Boolean,
    val manual: Boolean,
) {
    /** End of the active period, [Long.MAX_VALUE] for "unlimited", or null if inactive. */
    fun activeUntil(now: Long): Long? {
        if (manual || permanent) return Long.MAX_VALUE
        val end = maxOf(
            installTime + FIRST_INSTALL_WINDOW_MS,
            appStartTime + minutesAfterStart.coerceAtLeast(1) * 60_000L,
        )
        return if (now < end) end else null
    }

    fun isActive(now: Long): Boolean = activeUntil(now) != null

    companion object {
        const val FIRST_INSTALL_WINDOW_MS = 24L * 60 * 60 * 1000
        const val DEFAULT_MINUTES = 1
        const val MAX_MINUTES = 525_600 // one year
    }
}

object TimeFormat {
    /** 65_000 -> "1:05", 3_725_000 -> "1:02:05" */
    fun duration(ms: Long): String {
        val total = (ms.coerceAtLeast(0) + 500) / 1000
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.ROOT, "%d:%02d", m, s)
    }
}

object Eta {
    /** Estimated remaining time, or null while the estimate is not yet meaningful. */
    fun remainingMs(elapsedMs: Long, fraction: Float): Long? {
        if (fraction >= 1f) return 0L
        if (fraction < 0.01f || elapsedMs < 1_500) return null
        return (elapsedMs * (1f - fraction) / fraction).toLong()
    }

    /** Overall progress across files weighted by file size. */
    fun overall(sizes: List<Long>, index: Int, fileFraction: Float): Float {
        val weights = sizes.map { it.coerceAtLeast(1L) }
        val total = weights.sum().toDouble()
        if (total <= 0.0 || index !in weights.indices) return 0f
        val done = weights.take(index).sum() + weights[index] * fileFraction.coerceIn(0f, 1f)
        return (done / total).toFloat().coerceIn(0f, 1f)
    }
}

/** Chooses the names of the PDFs of one run so that no PDF replaces another one of the same run. */
class OutputNames {
    private val used = HashSet<String>()

    fun next(folder: File, sourceName: String): String {
        val base = sourceName.substringBeforeLast('.', sourceName).ifEmpty { sourceName }
        var name = "$base.pdf"
        var n = 2
        while (!used.add(File(folder, name).path.lowercase(Locale.ROOT))) name = "$base (${n++}).pdf"
        return name
    }
}
