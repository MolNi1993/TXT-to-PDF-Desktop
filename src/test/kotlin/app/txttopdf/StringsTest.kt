package app.txttopdf

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class StringsTest {

    private val placeholder = Regex("""%\d\$[ds]""")

    @Test fun elevenLanguages() {
        assertEquals(listOf("de", "en", "zh", "hi", "es", "fr", "ar", "bn", "pt", "ru", "ur"), Languages.all.map { it.tag })
    }

    @Test fun allLanguagesAreCompleteAndUseTheSamePlaceholders() {
        val english = Strings.load("en")
        for (language in Languages.all) {
            val strings = Strings.load(language.tag) // fails if a text is missing
            for (key in S.entries) {
                fun marks(s: String) = placeholder.findAll(s).map { it.value }.sorted().toList()
                assertEquals(marks(english[key]), marks(strings[key]), "${language.tag}: $key")
                assertFalse('\\' in strings[key], "${language.tag}: $key")
            }
        }
    }

    @Test fun textsWithValues() {
        assertEquals("2 of 3 file(s) converted.", Strings.load("en")[S.result_summary, 2, 3])
        assertEquals("Quitter l'application ?", Strings.load("fr")[S.exit_confirm_title])
    }
}
