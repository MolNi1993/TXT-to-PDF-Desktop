package app.txttopdf

import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import java.awt.SystemTray
import java.awt.Taskbar
import java.awt.Toolkit
import java.awt.TrayIcon
import java.awt.Window
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** Everything that differs between Windows and Linux. */
object Desktop {
    val isWindows: Boolean = System.getProperty("os.name").orEmpty().startsWith("Windows")

    private val home = File(System.getProperty("user.home"))

    val configDir: File by lazy {
        if (isWindows) File(env("APPDATA") ?: File(home, "AppData/Roaming"), AppInfo.NAME)
        else File(env("XDG_CONFIG_HOME") ?: File(home, ".config"), AppInfo.ID)
    }

    val logDir: File by lazy {
        if (isWindows) File(env("LOCALAPPDATA") ?: File(home, "AppData/Local"), "${AppInfo.NAME}/logs")
        else File(env("XDG_STATE_HOME") ?: File(home, ".local/state"), "${AppInfo.ID}/logs")
    }

    private fun env(name: String): File? = System.getenv(name)?.takeIf { it.isNotBlank() }?.let(::File)

    /** Must be called before the first window is created. */
    fun prepare() {
        if (isWindows) return
        // Window class, so that the desktop can assign the window to the menu entry
        runCatching {
            val toolkit = Toolkit.getDefaultToolkit()
            toolkit.javaClass.getDeclaredField("awtAppClassName").apply {
                isAccessible = true
                set(toolkit, AppInfo.ID)
            }
        }
    }

    /** GNOME, KDE and others publish light/dark through the desktop portal; Compose only knows Windows and macOS. */
    fun linuxPrefersDark(): Boolean {
        if (isWindows) return false
        val portal = run(
            "gdbus", "call", "--session", "--dest", "org.freedesktop.portal.Desktop",
            "--object-path", "/org/freedesktop/portal/desktop", "--method", "org.freedesktop.portal.Settings.Read",
            "org.freedesktop.appearance", "color-scheme",
        )
        if (portal != null && "uint32" in portal) return "uint32 1" in portal
        return run("gsettings", "get", "org.gnome.desktop.interface", "color-scheme")?.contains("prefer-dark") == true
    }

    private fun run(vararg command: String): String? = runCatching {
        val process = ProcessBuilder(*command).redirectError(ProcessBuilder.Redirect.DISCARD).start()
        process.outputStream.close()
        if (!process.waitFor(1500, TimeUnit.MILLISECONDS)) {
            process.destroyForcibly()
            return null
        }
        if (process.exitValue() == 0) process.inputStream.bufferedReader().readText() else null
    }.getOrNull()

    /** Dark title bar on Windows 11 and current versions of Windows 10. */
    fun setDarkTitleBar(window: Window, dark: Boolean) {
        if (!isWindows) return
        runCatching {
            val handle = Pointer(Native.getWindowID(window))
            NativeLibrary.getInstance("dwmapi").getFunction("DwmSetWindowAttribute")
                .invokeInt(arrayOf(handle, DWMWA_USE_IMMERSIVE_DARK_MODE, IntByReference(if (dark) 1 else 0), 4))
        }
    }

    /** Opens a folder in the file manager. */
    fun openFolder(folder: File) {
        thread(name = "open-folder", isDaemon = true) {
            runCatching {
                if (isWindows) ProcessBuilder("explorer.exe", folder.absolutePath).start()
                else ProcessBuilder("xdg-open", folder.absolutePath)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start()
            }.onFailure { DebugLog.log("Cannot open the folder", it) }
        }
    }

    /** Progress in the taskbar button (Windows and some Linux desktops); null removes it. */
    fun showTaskbarProgress(window: Window, percent: Int?) {
        runCatching {
            if (!Taskbar.isTaskbarSupported()) return
            val taskbar = Taskbar.getTaskbar()
            if (taskbar.isSupported(Taskbar.Feature.PROGRESS_VALUE_WINDOW)) {
                taskbar.setWindowProgressValue(window, percent ?: -1)
            }
        }
    }

    /** System notification at the end of a conversion while the window is in the background. */
    fun notify(title: String, text: String) {
        thread(name = "notification", isDaemon = true) {
            runCatching {
                if (!isWindows) {
                    run("notify-send", "-a", AppInfo.NAME, "-i", AppInfo.ID, title, text)
                } else if (SystemTray.isSupported()) {
                    val image = Toolkit.getDefaultToolkit().createImage(Desktop::class.java.getResource("/icon/icon-32.png"))
                    val icon = TrayIcon(image, AppInfo.NAME).apply { isImageAutoSize = true }
                    SystemTray.getSystemTray().add(icon)
                    icon.displayMessage(title, text, TrayIcon.MessageType.NONE)
                    Thread.sleep(10_000)
                    SystemTray.getSystemTray().remove(icon)
                }
            }
        }
    }

    private const val DWMWA_USE_IMMERSIVE_DARK_MODE = 20
}
