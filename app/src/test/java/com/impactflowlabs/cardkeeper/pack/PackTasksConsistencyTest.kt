package com.impactflowlabs.cardkeeper.pack

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Prevents `gradle/pack-tasks.gradle` validation allowlists from silently drifting
 * away from the authoritative Kotlin schema definitions in `:shared`.
 */
class PackTasksConsistencyTest {

    private fun locateRepoFile(relativePath: String): File {
        val candidates = listOf(
            File("../$relativePath"),
            File(relativePath)
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Could not locate $relativePath from ${File(".").absolutePath}")
    }

    private fun extractGroovySet(script: String, varName: String): Set<String> {
        val regex = Regex("""def\s+${Regex.escape(varName)}\s*=\s*\[([^]]*)]\s*as\s*Set""")
        val match = regex.find(script)
            ?: error("Variable '$varName' not found in gradle/pack-tasks.gradle")
        return Regex("""'([^']+)'""").findAll(match.groupValues[1])
            .map { it.groupValues[1] }
            .toSet()
    }

    @Test
    fun `pack-tasks allowlists match RegionPackSchema constants`() {
        val script = locateRepoFile("gradle/pack-tasks.gradle").readText()

        assertThat(extractGroovySet(script, "allowedCategories"))
            .containsExactlyElementsIn(ALLOWED_DOCUMENT_CATEGORIES)
        assertThat(extractGroovySet(script, "allowedSlots"))
            .containsExactlyElementsIn(ALLOWED_CARD_FACE_SLOTS)
        assertThat(extractGroovySet(script, "allowedInputTypes"))
            .containsExactlyElementsIn(ALLOWED_INPUT_TYPES)
        assertThat(extractGroovySet(script, "allowedFieldScanActions"))
            .containsExactlyElementsIn(ALLOWED_FIELD_SCAN_ACTIONS)
    }

    @Test
    fun `pack-tasks allowedOps match PipelineStep SerialName annotations`() {
        val script = locateRepoFile("gradle/pack-tasks.gradle").readText()
        val schemaSource = locateRepoFile(
            "shared/src/commonMain/kotlin/com/impactflowlabs/cardkeeper/pipeline/PipelineSchema.kt"
        ).readText()
        val kotlinOps = Regex("""@SerialName\("([^"]+)"\)""")
            .findAll(schemaSource)
            .map { it.groupValues[1] }
            .toSet()

        assertThat(kotlinOps).isNotEmpty()
        assertThat(extractGroovySet(script, "allowedOps"))
            .containsExactlyElementsIn(kotlinOps)
    }
}
