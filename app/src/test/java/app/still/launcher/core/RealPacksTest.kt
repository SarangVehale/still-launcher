package app.still.launcher.core

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Reads the files scripts/make-packs.py writes with the app's own reader, so the two cannot
 * drift apart. CI builds the packs first; without them the test is skipped.
 */
class RealPacksTest {
    private val packs = File("../dist/packs")

    private fun english(): Pair<Map<String, List<String>>, Map<String, List<String>>> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/values/strings.xml"))
        val strings = mutableMapOf<String, List<String>>()
        val plurals = mutableMapOf<String, List<String>>()
        val nodes = doc.documentElement.childNodes
        for (i in 0 until nodes.length) {
            val node = nodes.item(i)
            val name = node.attributes?.getNamedItem("name")?.nodeValue ?: continue
            when (node.nodeName) {
                "string" -> if (node.attributes.getNamedItem("translatable")?.nodeValue != "false") {
                    strings[name] = LanguagePack.placeholders(node.textContent)!!
                }
                "plurals" -> {
                    val items = node.childNodes
                    plurals[name] = (0 until items.length).flatMap { LanguagePack.placeholders(items.item(it).textContent).orEmpty() }.distinct()
                }
            }
        }
        return strings to plurals
    }

    @Test
    fun everyBuiltPackIsAcceptedAndCoversEnglish() {
        val files = packs.listFiles { f -> f.name.endsWith(".pack") }.orEmpty()
        assumeTrue("packs not built", files.isNotEmpty())
        val (strings, plurals) = english()
        for (file in files) {
            val pack = LanguagePack.parse(file.readText()) { name, plural -> if (plural) plurals[name] else strings[name] }
            assertTrue("${file.name}: ${pack.size} entries", pack.size >= strings.size + plurals.size)
            assertEquals(file.name, "still-lang-${pack.tag}.pack", file.name)
            for (name in strings.keys) assertTrue("${file.name} lacks $name", pack.string(name) != null)
        }
    }
}
