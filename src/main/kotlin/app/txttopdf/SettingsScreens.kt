package app.txttopdf

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.FileKitDialogParent
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import io.github.vinceglb.filekit.dialogs.openFileSaver
import kotlinx.coroutines.launch
import java.awt.Window
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/** First start: choose the UI language. */
@Composable
fun LanguagePickScreen(state: AppState) {
    val s = LocalStrings.current
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = CONTENT_WIDTH).fillMaxSize()) {
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp)) {
                Icon(
                    AppIcons.Translate, contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp),
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    s[S.choose_language_title],
                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    s[S.choose_language_hint],
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box(Modifier.weight(1f)) {
                ScrollPage(spacing = 0) {
                    Languages.all.forEach { lang ->
                        LanguageRow(lang, selected = lang.tag == s.tag) { state.changeLanguage(lang.tag) }
                    }
                }
            }
            Button(onClick = state::confirmLanguage, modifier = Modifier.fillMaxWidth().padding(24.dp)) {
                Text(s[S.continue_btn])
            }
        }
    }
}

@Composable
fun SettingsScreen(state: AppState) {
    ScrollPage(spacing = 14) {
        LanguageCard(state)
        LogCard(state)
        AboutCard()
    }
}

@Composable
private fun LanguageCard(state: AppState) {
    val s = LocalStrings.current
    var expanded by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(AppIcons.Translate, null)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(s[S.language], fontWeight = FontWeight.SemiBold)
                Text(
                    Languages.byTag(s.tag).nativeName,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(if (expanded) AppIcons.ExpandLess else AppIcons.ExpandMore, null)
        }
        AnimatedVisibility(visible = expanded) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
                Languages.all.forEach { lang ->
                    LanguageRow(lang, selected = lang.tag == s.tag) { state.changeLanguage(lang.tag) }
                }
            }
        }
    }
}

@Composable
private fun LogCard(state: AppState) {
    val s = LocalStrings.current
    val showMessage = LocalMessage.current
    val settings = state.settings
    var permanent by remember { mutableStateOf(settings.logPermanent) }
    var manual by remember { mutableStateOf(DebugLog.manualSession) }
    var minutesText by remember { mutableStateOf(settings.logMinutesAfterStart.toString()) }
    var minutesError by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) } // refreshes the status line

    fun setPermanent(value: Boolean) {
        permanent = value
        settings.logPermanent = value
        DebugLog.log("Permanent logging set to $value")
    }

    fun applyMinutes() {
        val minutes = minutesText.toIntOrNull()
        if (minutes == null || minutes !in 1..LogPolicy.MAX_MINUTES) {
            minutesError = true
            return
        }
        settings.logMinutesAfterStart = minutes
        DebugLog.log("Log minutes after start set to $minutes")
        tick++
        showMessage(s[S.log_minutes_saved, minutes])
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.BugReport, null)
                Spacer(Modifier.width(12.dp))
                Text(s[S.debug_log], fontWeight = FontWeight.SemiBold)
            }
            key(tick, permanent, manual) { LogStatusText() }
            Text(
                s[S.log_info],
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = minutesText,
                    onValueChange = { minutesText = it.filter(Char::isDigit).take(6); minutesError = false },
                    label = { Text(s[S.log_minutes_label]) },
                    singleLine = true,
                    isError = minutesError,
                    enabled = !permanent,
                    keyboardActions = KeyboardActions(onDone = { applyMinutes() }),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Button(enabled = !permanent, onClick = ::applyMinutes) { Text(s[S.apply]) }
            }
            if (minutesError) {
                Text(
                    s[S.log_minutes_invalid],
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                )
            }
            Row(
                Modifier.fillMaxWidth().clickable { setPermanent(!permanent) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(s[S.log_permanent], modifier = Modifier.weight(1f))
                Switch(checked = permanent, onCheckedChange = ::setPermanent)
            }
            if (!manual) {
                Button(onClick = { DebugLog.setManual(true); manual = true }, modifier = Modifier.fillMaxWidth()) {
                    ButtonContent(AppIcons.PlayArrow, s[S.log_activate_now])
                }
            } else {
                OutlinedButton(onClick = { DebugLog.setManual(false); manual = false }, modifier = Modifier.fillMaxWidth()) {
                    ButtonContent(AppIcons.Stop, s[S.log_deactivate_now])
                }
            }
            OutlinedButton(onClick = { state.screen = Screen.LOGS }, modifier = Modifier.fillMaxWidth()) {
                ButtonContent(AppIcons.Article, s[S.log_show])
            }
        }
    }
}

@Composable
private fun AboutCard() {
    val s = LocalStrings.current
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(s[S.about], fontWeight = FontWeight.SemiBold)
            Text(AppInfo.NAME)
            Text(
                s[S.version, AppInfo.version],
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LogStatusText() {
    val s = LocalStrings.current
    val policy = DebugLog.policy()
    val until = policy.activeUntil(System.currentTimeMillis())
    Text(
        when {
            policy.manual -> s[S.log_status_manual]
            policy.permanent -> s[S.log_status_permanent]
            until == null -> s[S.log_status_inactive]
            else -> s[
                S.log_status_until,
                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, s.locale).format(Date(until)),
            ]
        },
        style = MaterialTheme.typography.bodyMedium,
        color = if (until != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun LogsScreen(window: Window) {
    val s = LocalStrings.current
    val showMessage = LocalMessage.current
    val scope = rememberCoroutineScope()
    var files by remember { mutableStateOf(DebugLog.files()) }
    var selected by remember { mutableStateOf(files.firstOrNull()) }

    fun save(file: File) {
        scope.launch {
            val saved = runCatching {
                val target = FileKit.openFileSaver(
                    suggestedName = file.nameWithoutExtension,
                    defaultExtension = "txt",
                    dialogSettings = FileKitDialogSettings(title = s[S.log_save], parent = FileKitDialogParent.awt(window)),
                ) ?: return@launch
                file.copyTo(target.file, overwrite = true)
            }.isSuccess
            showMessage(s[if (saved) S.log_saved else S.log_save_failed])
        }
    }

    ScrollPage(spacing = 12) {
        LogStatusText()
        if (files.isEmpty()) {
            Text(s[S.log_empty], color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@ScrollPage
        }
        Column {
            files.forEach { f ->
                Row(
                    Modifier.fillMaxWidth()
                        .selectable(selected = f == selected, onClick = { selected = f }, role = Role.RadioButton)
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = f == selected, onClick = null)
                    Spacer(Modifier.width(8.dp))
                    Text("${f.name} · ${fileSize(f.length())}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        selected?.let { file ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { save(file) }) { ButtonContent(AppIcons.Save, s[S.log_save]) }
                OutlinedButton(onClick = { Desktop.openFolder(DebugLog.logDir()) }) {
                    ButtonContent(AppIcons.FolderOpen, s[S.log_open_folder])
                }
            }
            val (content, truncated) = remember(file) { readTail(file) }
            if (truncated) Text(s[S.log_truncated], style = MaterialTheme.typography.bodySmall)
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                SelectionContainer {
                    Text(
                        content,
                        modifier = Modifier.padding(10.dp),
                        fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp,
                    )
                }
            }
        }
        OutlinedButton(
            onClick = {
                DebugLog.deleteAll()
                files = DebugLog.files()
                selected = files.firstOrNull()
                showMessage(s[S.log_deleted])
            },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) { ButtonContent(AppIcons.Delete, s[S.log_delete_all]) }
    }
}

private fun fileSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> String.format(Locale.getDefault(), "%.1f KB", bytes / 1024.0)
    else -> String.format(Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024.0))
}

private fun readTail(file: File, maxBytes: Int = 120_000): Pair<String, Boolean> = runCatching {
    val length = file.length()
    if (length <= maxBytes) file.readText() to false
    else file.inputStream().use { input ->
        input.skip(length - maxBytes)
        String(input.readBytes(), Charsets.UTF_8) to true
    }
}.getOrDefault("" to false)
