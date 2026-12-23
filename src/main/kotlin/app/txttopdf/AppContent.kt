package app.txttopdf

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.border
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.LocalScrollbarStyle
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragData
import androidx.compose.ui.draganddrop.dragData
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.awt.Window
import java.io.File
import java.net.URI

/** Shows a short message at the bottom edge of the window. */
val LocalMessage = compositionLocalOf<(String) -> Unit> { {} }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun AppContent(
    state: AppState,
    job: JobState,
    dark: Boolean,
    window: Window,
    askBeforeExit: Boolean,
    onRequestExit: () -> Unit,
    onExit: () -> Unit,
    onStay: () -> Unit,
) {
    val s = LocalStrings.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val showMessage: (String) -> Unit = { text ->
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(text)
        }
    }
    var dragging by remember { mutableStateOf(false) }
    val dropTarget = remember(state) {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) { dragging = true }
            override fun onExited(event: DragAndDropEvent) { dragging = false }
            override fun onEnded(event: DragAndDropEvent) { dragging = false }
            override fun onDrop(event: DragAndDropEvent): Boolean {
                dragging = false
                val list = (event.dragData() as? DragData.FilesList)?.readFiles().orEmpty()
                return state.onDropped(list.mapNotNull { runCatching { File(URI(it)) }.getOrNull() })
            }
        }
    }

    MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
        val colors = MaterialTheme.colorScheme
        val scrollbar = LocalScrollbarStyle.current.copy(
            unhoverColor = colors.onSurface.copy(alpha = 0.25f),
            hoverColor = colors.onSurface.copy(alpha = 0.5f),
        )
        CompositionLocalProvider(LocalMessage provides showMessage, LocalScrollbarStyle provides scrollbar) {
            Surface(
                color = colors.background,
                modifier = Modifier.fillMaxSize()
                    .dragAndDropTarget(
                        shouldStartDragAndDrop = { it.dragData() is DragData.FilesList && !state.conversion.isRunning },
                        target = dropTarget,
                    )
                    .border(if (dragging) BorderStroke(3.dp, colors.primary) else BorderStroke(0.dp, Color.Transparent)),
            ) {
                if (state.screen == Screen.LANGUAGE_PICK) {
                    LanguagePickScreen(state)
                } else {
                    Scaffold(
                        topBar = { TopBar(state, onRequestExit) },
                        bottomBar = {
                            if (state.screen == Screen.MAIN) {
                                BottomButtons(
                                    resetEnabled = job !is JobState.Running,
                                    onReset = {
                                        state.resetAll()
                                        showMessage(s[S.reset_done])
                                    },
                                    onExit = onRequestExit,
                                )
                            }
                        },
                        snackbarHost = { SnackbarHost(snackbar) },
                    ) { padding ->
                        Box(Modifier.padding(padding)) {
                            when (state.screen) {
                                Screen.MAIN -> MainScreen(state, job, window)
                                Screen.SETTINGS -> SettingsScreen(state)
                                Screen.LOGS -> LogsScreen(window)
                                Screen.LANGUAGE_PICK -> Unit
                            }
                        }
                    }
                }
            }
            if (askBeforeExit) {
                AlertDialog(
                    onDismissRequest = onStay,
                    title = { Text(s[S.exit_confirm_title]) },
                    text = { Text(s[S.exit_confirm_text]) },
                    confirmButton = { TextButton(onClick = onExit) { Text(s[S.exit]) } },
                    dismissButton = { TextButton(onClick = onStay) { Text(s[S.stay]) } },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TopBar(state: AppState, onRequestExit: () -> Unit) {
    val s = LocalStrings.current
    var menuOpen by remember { mutableStateOf(false) }

    TopAppBar(
        title = {
            Text(
                when (state.screen) {
                    Screen.SETTINGS -> s[S.settings]
                    Screen.LOGS -> s[S.debug_log]
                    else -> AppInfo.NAME
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        navigationIcon = {
            if (state.screen != Screen.MAIN) {
                IconButton(onClick = state::goBack) { Icon(AppIcons.ArrowBack, contentDescription = s[S.back]) }
            }
        },
        actions = {
            Box {
                IconButton(onClick = { menuOpen = true }) { Icon(AppIcons.MoreVert, contentDescription = s[S.menu]) }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    @Composable
                    fun entry(text: S, icon: ImageVector, onClick: () -> Unit) = DropdownMenuItem(
                        text = { Text(s[text]) },
                        leadingIcon = { Icon(icon, null) },
                        onClick = { menuOpen = false; onClick() },
                    )
                    entry(S.settings, AppIcons.Settings) { state.screen = Screen.SETTINGS }
                    entry(S.debug_log, AppIcons.BugReport) { state.screen = Screen.LOGS }
                    entry(S.exit, AppIcons.ExitToApp, onRequestExit)
                }
            }
        },
    )
}

@Composable
private fun BottomButtons(resetEnabled: Boolean, onReset: () -> Unit, onExit: () -> Unit) {
    val s = LocalStrings.current
    Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
        Box(contentAlignment = Alignment.Center) {
            Row(
                modifier = Modifier.widthIn(max = CONTENT_WIDTH).fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(onClick = onReset, enabled = resetEnabled, modifier = Modifier.weight(1f)) {
                    ButtonContent(AppIcons.RestartAlt, s[S.reset])
                }
                OutlinedButton(
                    onClick = onExit,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    ButtonContent(AppIcons.PowerSettingsNew, s[S.exit])
                }
            }
        }
    }
}

// ---- Shared building blocks ------------------------------------------------------

val CONTENT_WIDTH = 720.dp

@Composable
fun ButtonContent(icon: ImageVector, text: String) {
    Icon(icon, contentDescription = null)
    Spacer(Modifier.size(8.dp))
    Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** Scrollable page with a visible scroll bar; the content stays readable in wide windows. */
@Composable
fun ScrollPage(spacing: Int, content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().verticalScroll(scroll), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier.widthIn(max = CONTENT_WIDTH).fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(spacing.dp),
                content = content,
            )
        }
        VerticalScrollbar(
            rememberScrollbarAdapter(scroll),
            Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(2.dp),
        )
    }
}

@Composable
fun LanguageRow(language: AppLanguage, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.size(12.dp))
        Text(language.nativeName, style = MaterialTheme.typography.bodyLarge)
    }
}
