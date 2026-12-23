package app.txttopdf

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.FileKitDialogParent
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import io.github.vinceglb.filekit.dialogs.FileKitMode
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.openDirectoryPicker
import io.github.vinceglb.filekit.dialogs.openFilePicker
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.awt.Window
import java.io.File

@Composable
fun MainScreen(state: AppState, job: JobState, window: Window) {
    val s = LocalStrings.current
    val scope = rememberCoroutineScope()
    val running = job is JobState.Running
    var dialogOpen by remember { mutableStateOf(false) }
    val enabled = !running && !dialogOpen

    /** Shows one of the system's file dialogs; only one can be open at a time. */
    fun openDialog(title: S, show: suspend (FileKitDialogSettings, PlatformFile?) -> Unit) {
        dialogOpen = true
        scope.launch {
            try {
                show(
                    FileKitDialogSettings(title = s[title], parent = FileKitDialogParent.awt(window)),
                    state.lastFolder?.takeIf { it.isDirectory }?.let(::PlatformFile),
                )
            } catch (e: Exception) {
                DebugLog.log("File dialog failed", e)
            } finally {
                dialogOpen = false
            }
        }
    }

    ScrollPage(spacing = 16) {
        Text(
            s[S.subtitle],
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            Mode.entries.forEachIndexed { i, mode ->
                SegmentedButton(
                    selected = state.mode == mode,
                    onClick = { state.changeMode(mode) },
                    enabled = enabled,
                    shape = SegmentedButtonDefaults.itemShape(i, Mode.entries.size),
                    icon = {},
                ) {
                    Text(
                        s[if (mode == Mode.FILES) S.mode_files else S.mode_folder],
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        when (state.mode) {
            Mode.FILES -> Button(
                onClick = {
                    openDialog(S.pick_files) { settings, folder ->
                        FileKit.openFilePicker(
                            type = FileKitType.File(TextFiles.extensions),
                            mode = FileKitMode.Multiple(),
                            directory = folder,
                            dialogSettings = settings,
                        )?.let { picked -> state.onFilesPicked(picked.map { it.file }) }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = enabled,
            ) { ButtonContent(AppIcons.Description, s[S.pick_files]) }

            Mode.FOLDER -> Button(
                onClick = {
                    openDialog(S.pick_folder) { settings, folder ->
                        FileKit.openDirectoryPicker(folder, settings)?.let { state.onSourceFolderPicked(it.file) }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = enabled,
            ) { ButtonContent(AppIcons.Folder, s[S.pick_folder]) }
        }

        val sourceFolder = state.sourceFolder
        if (sourceFolder != null) {
            InfoRow(s[S.label_source_folder], s.path(sourceFolder.path))
        } else if (state.files.isEmpty()) {
            Hint(s[S.drop_hint])
        }
        if (state.loadingFolder) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

        OutlinedButton(
            onClick = {
                openDialog(S.pick_output) { settings, folder ->
                    FileKit.openDirectoryPicker(folder, settings)?.let { state.onOutputFolderPicked(it.file) }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
        ) { ButtonContent(AppIcons.Folder, s[S.pick_output]) }

        val output = state.outputFolder?.let { s.path(it.path) }
            ?: state.commonSourceFolder?.let { s[S.same_folder, s.path(it.path)] }
        if (output != null) InfoRow(s[S.label_output], output) else Hint(s[S.hint_output_folder_mode])

        if (state.noTxtFound) MessageCard { Text(s[S.no_txt_found], style = MaterialTheme.typography.bodyMedium) }

        if (state.files.isNotEmpty()) {
            Text(
                s[S.files_selected, state.files.size],
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            FileList(state.files)
        }

        Button(
            onClick = state::startConversion,
            modifier = Modifier.fillMaxWidth(),
            enabled = state.canConvert && enabled,
        ) { ButtonContent(AppIcons.PictureAsPdf, s[S.convert]) }

        if (job != JobState.Idle) {
            // Scrolls to the progress and later to the result if they are outside the window
            val card = remember { BringIntoViewRequester() }
            LaunchedEffect(running) {
                withFrameNanos { } // wait until the card has its final size
                card.bringIntoView()
            }
            Box(Modifier.bringIntoViewRequester(card)) {
                if (job is JobState.Running) ProgressCard(job, onCancel = state.conversion::cancel)
                if (job is JobState.Finished) ResultCard(job)
            }
        }
    }
}

@Composable
private fun Hint(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
private fun FileList(files: List<File>) {
    val list = rememberLazyListState()
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box {
            LazyColumn(state = list, modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp).padding(8.dp)) {
                items(files) { file ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 5.dp, horizontal = 4.dp),
                    ) {
                        Icon(
                            AppIcons.Description, null,
                            tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            file.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
            Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterEnd) {
                VerticalScrollbar(rememberScrollbarAdapter(list), Modifier.fillMaxHeight().padding(2.dp))
            }
        }
    }
}

@Composable
private fun ProgressCard(job: JobState.Running, onCancel: () -> Unit) {
    val s = LocalStrings.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(job.startedAt) {
        while (true) {
            now = System.currentTimeMillis()
            delay(500)
        }
    }
    val elapsed = (now - job.startedAt).coerceAtLeast(0)
    val remaining = Eta.remainingMs(elapsed, job.fraction)

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LinearProgressIndicator(progress = { job.fraction }, modifier = Modifier.weight(1f).height(8.dp))
                Spacer(Modifier.width(12.dp))
                Text("${(job.fraction * 100).toInt()} %", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
            Text(
                s[S.progress_file, job.fileIndex, job.fileCount, s.path(job.fileName)],
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text(s[S.elapsed, TimeFormat.duration(elapsed)], style = MaterialTheme.typography.bodyMedium)
            Text(
                if (remaining == null) s[S.remaining_unknown] else s[S.remaining, TimeFormat.duration(remaining)],
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(onClick = onCancel) { ButtonContent(AppIcons.Close, s[S.cancel]) }
        }
    }
}

@Composable
private fun ResultCard(job: JobState.Finished) {
    val s = LocalStrings.current
    val text = buildString {
        append(s[S.result_summary, job.ok, job.total])
        append('\n').append(s[S.result_duration, TimeFormat.duration(job.durationMs)])
        if (job.cancelled) append('\n').append(s[S.result_cancelled])
        if (job.failures.isNotEmpty()) {
            append("\n\n").append(s[S.result_errors]).append('\n')
            append(job.failures.joinToString("\n") { "${s.path(it.name)}: ${it.reason?.let(s::get) ?: it.detail ?: s[S.err_read]}" })
        }
    }
    MessageCard {
        Text(text, style = MaterialTheme.typography.bodyMedium)
        val folder = job.outputFolder
        if (folder != null) {
            OutlinedButton(onClick = { Desktop.openFolder(folder) }) {
                ButtonContent(AppIcons.FolderOpen, s[S.open_output])
            }
        }
    }
}

@Composable
private fun MessageCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("$label: ", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(value, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
    }
}
