package app.txttopdf

import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Detailed debug log as a .txt file in the app's own folder
 * (Windows `%LOCALAPPDATA%\TXT to PDF Desktop\logs`, Linux `~/.local/state/txt-to-pdf-desktop/logs`).
 * A new file is created for every app start as soon as something is logged while logging is active
 * (see [LogPolicy]). Nothing ever leaves the computer unless the user passes a log file on.
 */
object DebugLog {
    private const val MAX_FILES = 30

    private var settings: AppSettings? = null
    private var directory: File? = null
    private var installTime = 0L
    private var appStartTime = 0L

    /** Manual activation for the current app session ("activate now"). */
    @Volatile
    var manualSession = false
        private set

    private val lock = Any()
    private var writer: BufferedWriter? = null

    private val tsFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT)
    private val fileFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT)
    private val home = System.getProperty("user.home").orEmpty()

    fun init(settings: AppSettings, directory: File) {
        this.settings = settings
        this.directory = directory
        appStartTime = System.currentTimeMillis()
        installTime = settings.firstStart
        runCatching { files().drop(MAX_FILES).forEach { it.delete() } }
    }

    fun policy(): LogPolicy = LogPolicy(
        installTime = installTime,
        appStartTime = appStartTime,
        minutesAfterStart = settings?.logMinutesAfterStart ?: LogPolicy.DEFAULT_MINUTES,
        permanent = settings?.logPermanent ?: false,
        manual = manualSession,
    )

    fun isActive(): Boolean = settings != null && policy().isActive(System.currentTimeMillis())

    fun setManual(active: Boolean) {
        if (active) {
            manualSession = true
            log("Logging manually activated")
        } else {
            log("Manual activation ended")
            manualSession = false
        }
    }

    fun log(message: String) {
        if (!isActive()) return
        synchronized(lock) {
            runCatching {
                val w = ensureWriter()
                w.write("${tsFormat.format(Date())} [${Thread.currentThread().name}] ${withoutHome(message)}")
                w.newLine()
                w.flush()
            }
        }
    }

    fun log(message: String, error: Throwable) {
        val sw = StringWriter()
        error.printStackTrace(PrintWriter(sw))
        log("$message\n$sw")
    }

    fun logDir(): File = checkNotNull(directory).apply { mkdirs() }

    /** All log files, newest first. */
    fun files(): List<File> =
        logDir().listFiles { f -> f.isFile && f.name.endsWith(".txt") }
            ?.sortedByDescending { it.name } ?: emptyList()

    fun deleteAll() {
        synchronized(lock) {
            close()
            files().forEach { it.delete() }
        }
    }

    fun close() {
        synchronized(lock) {
            runCatching { writer?.close() }
            writer = null
        }
    }

    /** The user name is part of most paths and has no place in a log that may be passed on. */
    private fun withoutHome(message: String): String =
        if (home.length > 1) message.replace(home, "~", ignoreCase = Desktop.isWindows) else message

    private fun ensureWriter(): BufferedWriter {
        writer?.let { return it }
        val file = File(logDir(), "debug_${fileFormat.format(Date(appStartTime))}.txt")
        val isNew = !file.exists()
        val w = BufferedWriter(OutputStreamWriter(FileOutputStream(file, true), Charsets.UTF_8))
        if (isNew) {
            w.write(header())
            w.newLine()
        }
        writer = w
        return w
    }

    private fun header(): String {
        val p = policy()
        fun prop(name: String) = System.getProperty(name)
        return buildString {
            appendLine("==== Debug log ====")
            appendLine("App: ${AppInfo.NAME} ${AppInfo.version}")
            appendLine("System: ${prop("os.name")} ${prop("os.version")} (${prop("os.arch")}), Java ${prop("java.version")}")
            appendLine("UI language: ${settings?.language}")
            appendLine("App start: ${tsFormat.format(Date(appStartTime))}")
            appendLine("First start: ${tsFormat.format(Date(installTime))}")
            appendLine("Log policy: minutesAfterStart=${p.minutesAfterStart}, permanent=${p.permanent}, manual=${p.manual}")
            append("===================")
        }
    }
}
