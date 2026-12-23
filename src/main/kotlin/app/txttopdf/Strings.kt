package app.txttopdf

import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/** Keys of all UI texts. The names are the same as in the files i18n/strings_<language>.xml. */
@Suppress("EnumEntryName")
enum class S {
    subtitle, mode_files, mode_folder, pick_files, pick_folder, label_source_folder, pick_output, drop_hint,
    label_output, same_folder, hint_output_folder_mode, files_selected, no_txt_found, convert, cancel,
    progress_file, elapsed, remaining, remaining_unknown, result_summary, result_errors, result_cancelled,
    result_duration, open_output, err_create_output, err_save_output, err_read, err_memory, err_cancelled,
    reset, reset_done, exit, exit_confirm_title, exit_confirm_text, stay, menu, settings, debug_log, back,
    language, choose_language_title, choose_language_hint, continue_btn, log_status_until,
    log_status_permanent, log_status_manual, log_status_inactive, log_info, log_minutes_label, apply,
    log_minutes_invalid, log_minutes_saved, log_permanent, log_activate_now, log_deactivate_now, log_show,
    log_empty, log_open_folder, log_save, log_delete_all, log_saved, log_deleted, log_save_failed,
    log_truncated, notif_done, version, about,
}

/** The UI texts of one language. */
class Strings private constructor(val tag: String, private val texts: Map<S, String>) {
    val locale: Locale = Languages.locale(tag)
    val isRtl: Boolean get() = tag == "ar" || tag == "ur"

    operator fun get(key: S): String = texts.getValue(key)

    operator fun get(key: S, vararg args: Any): String = String.format(locale, texts.getValue(key), *args)

    /** Paths and file names always run from left to right, even inside Arabic and Urdu texts. */
    fun path(value: String): String = if (isRtl) "\u2066$value\u2069" else value

    companion object {
        fun load(tag: String): Strings {
            val known = Languages.byTag(tag).tag
            val stream = checkNotNull(Strings::class.java.getResourceAsStream("/i18n/strings_$known.xml"))
            val nodes = stream.use {
                DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(it).getElementsByTagName("string")
            }
            val byName = (0 until nodes.length).associate { i ->
                val node = nodes.item(i)
                node.attributes.getNamedItem("name").nodeValue to unescape(node.textContent)
            }
            return Strings(known, S.entries.associateWith { byName[it.name] ?: error("Missing text ${it.name} ($known)") })
        }

        /** Android-style escapes in strings.xml. */
        private fun unescape(s: String): String = s.replace("\\'", "'").replace("\\\"", "\"").replace("\\n", "\n")
    }
}

val LocalStrings = staticCompositionLocalOf { Strings.load("en") }
