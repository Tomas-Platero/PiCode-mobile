package dev.picode.mobile.i18n

import dev.picode.mobile.R
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/** Every language must carry every text, with the same placeholders, or people would see English or a crash. */
class TranslationsTest {
  private val res = File("src/main/res")

  private val languages = listOf("cs", "de", "es", "fr", "it", "ja", "ko", "pl", "pt-rBR", "ru", "tr", "zh-rCN", "zh-rTW")

  private val placeholder = Regex("""%\d\$[sd]""")

  private fun elements(folder: String, tag: String): List<Element> {
    val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(res, "$folder/strings.xml"))
    val nodes = doc.getElementsByTagName(tag)
    return (0 until nodes.length).map { nodes.item(it) as Element }
  }

  private fun strings(folder: String) = elements(folder, "string").associate { it.getAttribute("name") to it.textContent }

  private fun plurals(folder: String) = elements(folder, "plurals").associate { plural ->
    val items = plural.getElementsByTagName("item")
    plural.getAttribute("name") to (0 until items.length).map { items.item(it) as Element }.associate { it.getAttribute("quantity") to it.textContent }
  }

  private fun marks(text: String) = placeholder.findAll(text).map { it.value }.sorted().toList()

  private val english = strings("values") - "app_name"

  @Test
  fun everyLanguageHasEveryTextWithTheSamePlaceholders() {
    for (language in languages) {
      val translated = strings("values-$language")
      assertEquals("$language: keys", english.keys, translated.keys)
      for ((key, text) in english) assertEquals("$language: $key", marks(text), marks(translated.getValue(key)))
    }
  }

  @Test
  fun everyLanguageHasEveryPluralWithAnOtherForm() {
    val source = plurals("values")
    for (language in languages) {
      val translated = plurals("values-$language")
      assertEquals("$language: plurals", source.keys, translated.keys)
      for ((key, forms) in translated) {
        assertTrue("$language: $key needs 'other'", "other" in forms)
        for ((quantity, text) in forms) assertEquals("$language: $key/$quantity", marks(source.getValue(key).getValue("other")), marks(text))
      }
    }
  }

  @Test
  fun theMessagesTranslatedOnScreenAreTheEnglishOfTheirString() {
    val names = R.string::class.java.fields.associate { it.getInt(null) to it.name }
    for ((text, id) in Messages.known) {
      val written = english.getValue(names.getValue(id)).replace("\\'", "'")
      assertEquals(names.getValue(id), text, written)
    }
  }
}
