package com.impactflowlabs.cardkeeper.i18n

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Guards translation parity for app and shared string resources.
 * Every English key must exist in Hindi and Tamil with the same format specifiers.
 */
class StringResourceParityTest {

    private fun locateRepoDir(relativePath: String): File {
        val candidates = listOf(File("../$relativePath"), File(relativePath))
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Could not locate $relativePath from ${File(".").absolutePath}")
    }

    private fun readStrings(dir: File): Map<String, String> {
        val result = mutableMapOf<String, String>()
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = false }
        dir.listFiles { file -> file.isFile && file.extension == "xml" }
            .orEmpty()
            .sortedBy { it.name }
            .forEach { file ->
                val doc = factory.newDocumentBuilder().parse(file)
                val nodes = doc.getElementsByTagName("string")
                for (i in 0 until nodes.length) {
                    val el = nodes.item(i) as org.w3c.dom.Element
                    val name = el.getAttribute("name")
                    result[name] = el.textContent
                }
            }
        return result
    }

    private fun formatSpecifiers(value: String): List<String> =
        Regex("""%(?:\d+\$)?[a-zA-Z]""").findAll(value).map { it.value }.sorted().toList()

    private fun assertLocaleParity(baseDir: String) {
        val root = locateRepoDir(baseDir)
        val default = readStrings(File(root, "values"))
        assertThat(default).isNotEmpty()

        for (locale in listOf("values-hi", "values-ta")) {
            val localized = readStrings(File(root, locale))
            assertThat(localized.keys).containsAtLeastElementsIn(default.keys)
            for ((key, enValue) in default) {
                val value = localized[key] ?: continue
                assertThat(value.isNotBlank()).isTrue()
                assertThat(formatSpecifiers(value)).isEqualTo(formatSpecifiers(enValue))
            }
        }
    }

    @Test
    fun `app string resources have Hindi and Tamil parity`() {
        assertLocaleParity("app/src/main/res")
    }

    @Test
    fun `shared string resources have Hindi and Tamil parity`() {
        assertLocaleParity("shared/src/commonMain/composeResources")
    }

    @Test
    fun `every supported locale has a locale config entry and translations`() {
        val config = locateRepoDir("app/src/main/res").resolve("xml/locales_config.xml")
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(config)
        val nodes = doc.getElementsByTagName("locale")
        val tags = (0 until nodes.length).map {
            (nodes.item(it) as org.w3c.dom.Element).getAttribute("android:name")
        }
        assertThat(tags).containsExactly("en", "hi", "ta")
        val appRoot = locateRepoDir("app/src/main/res")
        for (tag in tags) {
            if (tag == "en") continue
            assertThat(File(appRoot, "values-$tag").isDirectory).isTrue()
            val sharedRoot = locateRepoDir("shared/src/commonMain/composeResources")
            assertThat(File(sharedRoot, "values-$tag").isDirectory).isTrue()
        }
    }
}
