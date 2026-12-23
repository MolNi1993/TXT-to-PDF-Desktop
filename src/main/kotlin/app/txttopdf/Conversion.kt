package app.txttopdf

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/** Runs one conversion at a time in the background. */
class Conversion {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutableState = MutableStateFlow<JobState>(JobState.Idle)
    val state: StateFlow<JobState> = mutableState.asStateFlow()

    val isRunning: Boolean get() = state.value is JobState.Running

    @Volatile private var cancelled = false
    private var lastLoggedTenth = -1

    fun clearResult() {
        if (!isRunning) mutableState.value = JobState.Idle
    }

    /** @param outputFolder null: every PDF is saved next to its text file */
    fun start(files: List<File>, outputFolder: File?, languageTag: String) {
        if (isRunning || files.isEmpty()) return
        cancelled = false
        lastLoggedTenth = -1
        val startedAt = System.currentTimeMillis()
        mutableState.value = JobState.Running(startedAt, 0f, 1, files.size, files.first().name)
        DebugLog.log("Conversion started: ${files.size} file(s), output=${outputFolder ?: "source folder"}")
        scope.launch {
            val result = try {
                run(files, outputFolder, languageTag, startedAt)
            } catch (e: Throwable) {
                DebugLog.log("Conversion failed", e)
                val reason = if (e is OutOfMemoryError) S.err_memory else null
                JobState.Finished(
                    0, files.size, listOf(FailedFile(files.first().name, reason, e.toString())), false,
                    System.currentTimeMillis() - startedAt, null,
                )
            }
            mutableState.value = result
        }
    }

    fun cancel() {
        if (!isRunning) return
        DebugLog.log("Cancel requested")
        cancelled = true
    }

    suspend fun cancelAndWait(timeoutMs: Long) {
        cancel()
        withTimeoutOrNull(timeoutMs) { state.first { it !is JobState.Running } }
    }

    private fun run(files: List<File>, outputFolder: File?, languageTag: String, startedAt: Long): JobState.Finished {
        val sizes = files.map { it.length() }
        DebugLog.log("File sizes (bytes): $sizes")
        val fallback = TextDecoder.fallbackCharset(languageTag)
        val names = OutputNames()
        val failures = mutableListOf<FailedFile>()
        var ok = 0
        var savedIn: File? = null

        TextShaper(PdfConverter.FONT_SIZE).use { shaper ->
            for ((index, file) in files.withIndex()) {
                if (cancelled) break
                val fileStart = System.currentTimeMillis()
                DebugLog.log("File ${index + 1}/${files.size}: '${file.name}' (${sizes[index]} bytes)")
                val folder = outputFolder ?: file.absoluteFile.parentFile
                val result = PdfConverter.convertFile(
                    source = file,
                    outputDir = folder,
                    pdfName = names.next(folder, file.name),
                    shaper = shaper,
                    fallbackCharset = fallback,
                    onProgress = { p -> publish(startedAt, Eta.overall(sizes, index, p), index, files.size, file.name) },
                    isCancelled = { cancelled },
                )
                when (result) {
                    is PdfConverter.Result.Success -> {
                        ok++
                        if (savedIn == null) savedIn = folder
                    }
                    is PdfConverter.Result.Error -> if (result.failure != PdfConverter.Failure.CANCELLED) {
                        failures += FailedFile(file.name, result.failure.text, result.detail)
                    }
                }
                DebugLog.log("File ${index + 1} done in ${System.currentTimeMillis() - fileStart} ms: $result")
            }
        }

        val duration = System.currentTimeMillis() - startedAt
        DebugLog.log("Conversion finished: ok=$ok/${files.size}, failures=${failures.size}, cancelled=$cancelled, duration=$duration ms")
        return JobState.Finished(ok, files.size, failures, cancelled, duration, savedIn)
    }

    private fun publish(startedAt: Long, fraction: Float, index: Int, count: Int, name: String) {
        mutableState.value = JobState.Running(startedAt, fraction, index + 1, count, name)
        val tenth = (fraction * 10).toInt()
        if (tenth != lastLoggedTenth) {
            lastLoggedTenth = tenth
            DebugLog.log("Progress ${(fraction * 100).toInt()} %")
        }
    }
}
