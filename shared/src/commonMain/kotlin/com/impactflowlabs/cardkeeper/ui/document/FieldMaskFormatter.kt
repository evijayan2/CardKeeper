package com.impactflowlabs.cardkeeper.ui.document

import com.impactflowlabs.cardkeeper.pack.DocumentFieldDefinition
import com.impactflowlabs.cardkeeper.pack.RegionPackRegistry
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType

/**
 * Formats sensitive document field values according to declarative `maskPattern` strings
 * (e.g., `XXXX-XXXX-####` for Aadhaar, `XXXXX####X` for PAN, `•••• •••• •••• ####` for cards).
 */
object FieldMaskFormatter {
    private const val MASK_CHAR = '•'

    /**
     * Masks [value] when [sensitive] is `true`. Uses [maskPattern] if provided:
     * - If the pattern's alphanumeric slot count (`#` + `X`) matches the raw value length,
     *   `#` reveals the character at that index while `X`/`•`/`*` hides it.
     * - Otherwise, `#` reveals the trailing alphanumeric characters of [value].
     */
    fun mask(
        value: String,
        maskPattern: String? = null,
        sensitive: Boolean = true
    ): String {
        if (!sensitive || value.isEmpty()) return value
        val pattern = maskPattern?.trim().orEmpty()
        if (pattern.isEmpty()) return fallbackMask(value)

        val clean = value.filter { it.isLetterOrDigit() }
        if (clean.isEmpty()) return pattern.replace('#', MASK_CHAR)

        val slotCount = pattern.count { it == '#' || it == 'X' || it == MASK_CHAR || it == '*' }
        val usePositional = slotCount == clean.length && pattern.contains('X') && pattern.contains('#')

        return if (usePositional) {
            applyPositionalMask(clean, pattern)
        } else {
            applyTrailingMask(clean, pattern)
        }
    }

    private fun applyPositionalMask(clean: String, pattern: String): String {
        var idx = 0
        return buildString {
            for (ch in pattern) {
                when (ch) {
                    '#' -> append(clean.getOrElse(idx++) { MASK_CHAR })
                    'X', MASK_CHAR, '*' -> {
                        idx++
                        append(ch)
                    }
                    else -> append(ch)
                }
            }
        }
    }

    private fun applyTrailingMask(clean: String, pattern: String): String {
        val revealCount = pattern.count { it == '#' }
        val trailing = if (revealCount > 0) clean.takeLast(revealCount) else ""
        var revealIdx = 0
        return buildString {
            for (ch in pattern) {
                when (ch) {
                    '#' -> {
                        val offset = revealCount - trailing.length
                        if (revealIdx < offset) append(MASK_CHAR)
                        else append(trailing[revealIdx - offset])
                        revealIdx++
                    }
                    else -> append(ch)
                }
            }
        }
    }

    private fun fallbackMask(value: String): String {
        val clean = value.filter { it.isLetterOrDigit() }
        if (clean.length <= 4) return MASK_CHAR.toString().repeat(clean.length)
        return MASK_CHAR.toString().repeat(clean.length - 4) + clean.takeLast(4)
    }
}

/**
 * Category-aware security friction rules shared across dynamic detail views.
 */
object CategorySecurityPolicy {
    private val BIOMETRIC_REVEAL_CATEGORIES = setOf("identity", "finance")

    /** Biometric re-prompt applies only when revealing sensitive `identity` or `finance` fields. */
    fun requiresBiometricForReveal(category: String, sensitive: Boolean): Boolean =
        sensitive && category in BIOMETRIC_REVEAL_CATEGORIES

    /** `rewards` cards open directly to high-brightness checkout barcodes with zero friction. */
    fun supportsAutoMaxBrightnessBarcode(category: String): Boolean =
        category == "rewards"
}

/**
 * Splits a document type's fields into ordered `primary` and `secondary` card face slots.
 */
data class GroupedDocumentFields(
    val primary: List<DocumentFieldDefinition>,
    val secondary: List<DocumentFieldDefinition>
)

fun ResolvedDocumentType.groupedFields(): GroupedDocumentFields {
    val ordered = orderedFields()
    return GroupedDocumentFields(
        primary = ordered.filter { it.cardFaceSlot == "primary" },
        secondary = ordered.filter { it.cardFaceSlot != "primary" }
    )
}

/**
 * Returns "Add Card" picker templates from `global` + [enabledPackIds] for [category].
 */
fun filterAddCardTemplates(
    registry: RegionPackRegistry,
    category: String,
    enabledPackIds: Set<String>
): List<ResolvedDocumentType> {
    val allowedPacks = enabledPackIds + "global"
    return registry.getByCategory(category).filter { it.packId in allowedPacks }
}
