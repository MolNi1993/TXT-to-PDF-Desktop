package app.txttopdf

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class Screen { LANGUAGE_PICK, MAIN, SETTINGS, LOGS }

/** The user's inputs and the current screen. */
class AppState(val settings: AppSettings, val conversion: Conversion, private val scope: CoroutineScope) {

    var strings by mutableStateOf(Strings.load(settings.language))
        private set
    var screen by mutableStateOf(if (settings.languageChosen) Screen.MAIN else Screen.LANGUAGE_PICK)

    var mode by mutableStateOf(Mode.FILES)
        private set
    var files by mutableStateOf<List<File>>(emptyList())
        private set
    var sourceFolder by mutableStateOf<File?>(null)
        private set
    var outputFolder by mutableStateOf<File?>(null)
        private set
    var noTxtFound by mutableStateOf(false)
        private set
    var loadingFolder by mutableStateOf(false)
        private set

    /** Folder in which the file dialogs start. */
    var lastFolder: File? = null
        private set

    /** The common folder of all sources, used for "same folder" if no output folder was chosen. */
    val commonSourceFolder: File?
        get() = if (mode == Mode.FOLDER) sourceFolder
        else files.map { it.absoluteFile.parentFile }.distinct().singleOrNull()

    val canConvert: Boolean get() = files.isNotEmpty() && !loadingFolder

    init {
        applyLocale()
    }

    fun changeLanguage(tag: String) {
        if (tag == strings.tag) return
        DebugLog.log("UI language changed: ${strings.tag} -> $tag")
        settings.language = tag
        strings = Strings.load(tag)
        applyLocale()
    }

    private fun applyLocale() = java.util.Locale.setDefault(strings.locale)

    fun confirmLanguage() {
        settings.language = strings.tag
        settings.languageChosen = true
        DebugLog.log("First-start language confirmed: ${strings.tag}")
        screen = Screen.MAIN
    }

    fun goBack() {
        screen = when (screen) {
            Screen.LOGS -> Screen.SETTINGS
            Screen.SETTINGS -> Screen.MAIN
            else -> screen
        }
    }

    fun changeMode(newMode: Mode) {
        if (newMode == mode) return
        DebugLog.log("Mode changed to $newMode")
        mode = newMode
        clearSource()
    }

    fun onFilesPicked(picked: List<File>) {
        if (picked.isEmpty()) return
        files = picked
        noTxtFound = false
        lastFolder = picked.first().absoluteFile.parentFile
        conversion.clearResult()
        DebugLog.log("Files picked: ${files.size} -> ${files.joinToString { it.name }}")
    }

    fun onSourceFolderPicked(folder: File) {
        sourceFolder = folder
        lastFolder = folder
        files = emptyList()
        noTxtFound = false
        loadingFolder = true
        conversion.clearResult()
        scope.launch {
            val found = withContext(Dispatchers.IO) { TextFiles.inFolder(folder) }
            if (sourceFolder != folder) return@launch
            files = found
            noTxtFound = found.isEmpty()
            loadingFolder = false
            DebugLog.log("Source folder picked: '${folder.name}' with ${found.size} .txt file(s)")
        }
    }

    fun onOutputFolderPicked(folder: File) {
        outputFolder = folder
        lastFolder = folder
        conversion.clearResult()
        DebugLog.log("Output folder picked: '${folder.name}'")
    }

    /**
     * Files or a folder dropped onto the window or passed on the command line.
     * Returns false if nothing usable was among them.
     */
    fun onDropped(dropped: List<File>): Boolean {
        if (conversion.isRunning) return false
        val texts = dropped.filter(TextFiles::isText)
        val folder = dropped.firstOrNull { it.isDirectory }
        when {
            texts.isNotEmpty() -> {
                changeMode(Mode.FILES)
                onFilesPicked(texts)
            }
            folder != null -> {
                changeMode(Mode.FOLDER)
                onSourceFolderPicked(folder)
            }
            else -> return false
        }
        if (screen != Screen.LANGUAGE_PICK) screen = Screen.MAIN
        return true
    }

    fun startConversion() {
        if (!canConvert) return
        DebugLog.log("Convert pressed: ${files.size} file(s)")
        conversion.start(files, outputFolder, strings.tag)
    }

    /** Resets all inputs and the last result. */
    fun resetAll() {
        DebugLog.log("Reset of all inputs")
        mode = Mode.FILES
        clearSource()
        outputFolder = null
    }

    private fun clearSource() {
        files = emptyList()
        sourceFolder = null
        noTxtFound = false
        loadingFolder = false
        conversion.clearResult()
    }
}
