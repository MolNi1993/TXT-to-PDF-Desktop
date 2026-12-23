package app.txttopdf

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.github.vinceglb.filekit.FileKit
import kotlinx.coroutines.launch
import org.jetbrains.skia.Image
import java.awt.Dimension
import java.awt.GraphicsEnvironment
import java.io.File
import kotlin.system.exitProcess

fun main(args: Array<String>) {
    Desktop.prepare()
    val settings = AppSettings(File(Desktop.configDir, "settings.properties"))
    DebugLog.init(settings, Desktop.logDir)
    DebugLog.log("App started (language=${settings.language})")
    val previous = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, error ->
        DebugLog.log("Uncaught exception in thread ${thread.name}", error)
        if (previous != null) previous.uncaughtException(thread, error) else error.printStackTrace()
    }
    FileKit.init(appId = AppInfo.ID)
    val passedFiles = args.map(::File).filter { it.exists() }
    val linuxDark = Desktop.linuxPrefersDark()
    val icon = BitmapPainter(
        checkNotNull(DebugLog::class.java.getResourceAsStream("/icon/icon-256.png")).use {
            Image.makeFromEncoded(it.readBytes()).toComposeImageBitmap()
        },
    )

    application(exitProcessOnExit = false) {
        val scope = rememberCoroutineScope()
        val conversion = remember { Conversion() }
        val state = remember {
            AppState(settings, conversion, scope).also { if (passedFiles.isNotEmpty()) it.onDropped(passedFiles) }
        }
        val job by conversion.state.collectAsState()
        var askBeforeExit by remember { mutableStateOf(false) }

        fun exitNow() {
            scope.launch {
                conversion.cancelAndWait(5_000)
                DebugLog.log("App is being closed")
                DebugLog.close()
                exitApplication()
            }
        }

        fun requestExit() {
            DebugLog.log("Exit requested")
            if (conversion.isRunning) askBeforeExit = true else exitNow()
        }

        val windowState = rememberWindowState(
            position = WindowPosition(Alignment.Center),
            size = remember { initialSize() },
        )
        Window(
            onCloseRequest = ::requestExit,
            state = windowState,
            title = AppInfo.NAME,
            icon = icon,
            onKeyEvent = {
                if (it.key == Key.Escape && it.type == KeyEventType.KeyDown &&
                    (state.screen == Screen.SETTINGS || state.screen == Screen.LOGS)
                ) {
                    state.goBack()
                    true
                } else false
            },
        ) {
            val dark = isSystemInDarkTheme() || linuxDark
            LaunchedEffect(Unit) { window.minimumSize = Dimension(420, 480) }
            LaunchedEffect(dark) { Desktop.setDarkTitleBar(window, dark) }
            LaunchedEffect(job) {
                when (val j = job) {
                    is JobState.Running -> Desktop.showTaskbarProgress(window, (j.fraction * 100).toInt())
                    is JobState.Finished -> {
                        Desktop.showTaskbarProgress(window, null)
                        if (!window.isFocused) {
                            Desktop.notify(state.strings[S.notif_done], state.strings[S.result_summary, j.ok, j.total])
                        }
                    }
                    JobState.Idle -> Unit
                }
            }
            CompositionLocalProvider(
                LocalStrings provides state.strings,
                LocalLayoutDirection provides if (state.strings.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) {
                AppContent(
                    state = state,
                    job = job,
                    dark = dark,
                    window = window,
                    askBeforeExit = askBeforeExit,
                    onRequestExit = ::requestExit,
                    onExit = { askBeforeExit = false; exitNow() },
                    onStay = { askBeforeExit = false },
                )
            }
        }
    }
    exitProcess(0)
}

/** The preferred window size, reduced on small screens. */
private fun initialSize(): DpSize {
    val screen = runCatching { GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds }.getOrNull()
    val height = 800.coerceAtMost(((screen?.height ?: 800) * 0.95).toInt()).coerceAtLeast(480)
    val width = 620.coerceAtMost(screen?.width ?: 620)
    return DpSize(width.dp, height.dp)
}
