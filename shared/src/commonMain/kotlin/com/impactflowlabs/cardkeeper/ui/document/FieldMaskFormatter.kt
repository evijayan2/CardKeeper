package com.impactflowlabs.cardkeeper.ui.document

import com.impactflowlabs.cardkeeper.pack.ALLOWED_DOCUMENT_CATEGORIES
import com.impactflowlabs.cardkeeper.pack.DocumentFieldDefinition
import com.impactflowlabs.cardkeeper.pack.DocumentTypeDefinition
import com.impactflowlabs.cardkeeper.pack.RegionPackRegistry
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType

/**
 * Formats sensitive document field values according to declarative `maskPattern` strings
 * (e.g., `XXXX-XXXX-####` for Aadhaar, `XXXXX####X` for PAN, `•••• •••• •••• ####` for cards).
 */
object FieldMaskFormatter {
    const val MASK_CHAR = '•'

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
 * Resolves the full value to show/copy when a sensitive field is revealed.
 *
 * Some sources store only a partial value in the masked field (e.g. Aadhaar Secure QR provides
 * only the last 4 digits in `masked_aadhaar_number`) while the complete value lives under a
 * companion key in the same record (`uid`). Returns `null` when no fuller value exists so the
 * UI can omit a reveal control that would show no additional digits.
 */
fun resolveRevealValue(
    field: DocumentFieldDefinition,
    rawValue: String,
    fieldValues: Map<String, String>
): String? {
    if (!field.sensitive || rawValue.isBlank()) return rawValue.takeIf { it.isNotBlank() }

    val pattern = field.maskPattern.orEmpty().trim()
    val slotCount = pattern.count {
        it == '#' || it == 'X' || it == FieldMaskFormatter.MASK_CHAR || it == '*'
    }
    if (slotCount == 0) return rawValue

    val compactRaw = rawValue.filter { it.isLetterOrDigit() }
    val alreadyFullyMasked = FieldMaskFormatter.mask(rawValue, pattern, sensitive = true) == rawValue
    if (compactRaw.length >= slotCount && !alreadyFullyMasked) return rawValue

    val trailing = compactRaw.takeLast(pattern.count { it == '#' })
    return fieldValues.values.asSequence()
        .map { it.trim() }
        .filter { it.isNotBlank() && !it.equals(rawValue, ignoreCase = true) }
        .firstOrNull { candidate ->
            val compact = candidate.filter { it.isLetterOrDigit() }
            compact.length == slotCount &&
                FieldMaskFormatter.mask(candidate, pattern, sensitive = true) != candidate &&
                (trailing.isEmpty() || compact.endsWith(trailing, ignoreCase = true))
        }
}

/** Groups 12-digit sensitive IDs (e.g. Aadhaar UID) into readable 4-digit blocks when revealed. */
fun formatRevealedValue(value: String): String =
    if (value.length == 12 && value.all { it.isDigit() }) value.chunked(4).joinToString(" ")
    else value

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
 * Returns `true` when an undeclared legacy extra field key holds sensitive data
 * that must stay masked by default and follow biometric reveal rules.
 */
fun isSensitiveExtraFieldKey(key: String): Boolean {
    val normalized = key.trim().lowercase()
    return normalized in SENSITIVE_EXTRA_KEYS
}

private val SENSITIVE_EXTRA_KEYS = setOf(
    "pin",
    "card_pin",
    "cvv",
    "card_number",
    "account_number",
    "routing_number",
    "wire_number",
    "ifsc_code",
    "swift_code",
    "ssn",
    "uid",
    "vid",
    "pan_number",
    "passcode",
    "secret"
)

/**
 * Builds a synthetic [ResolvedDocumentType] for legacy/generic `custom:card` records
 * using one of the 4 fixed top-level categories without mutating bundled Region Pack manifests.
 */
fun customCardDocumentType(category: String): ResolvedDocumentType {
    val normalizedCategory = category.trim().lowercase()
    require(normalizedCategory in ALLOWED_DOCUMENT_CATEGORIES) {
        "Invalid document category '$category'. Allowed: $ALLOWED_DOCUMENT_CATEGORIES"
    }
    val definition = DocumentTypeDefinition(
        typeId = "card",
        category = normalizedCategory,
        displayName = "Custom Card",
        cardColorToken = "slate",
        captureModes = listOf("photo", "manual"),
        supportedScans = listOf("photo", "barcode"),
        fields = listOf(
            DocumentFieldDefinition(
                key = "title",
                label = "Title",
                required = true,
                displayOrder = 1,
                cardFaceSlot = "primary",
                inputType = "text"
            ),
            DocumentFieldDefinition(
                key = "card_number",
                label = "Card / Document Number",
                sensitive = true,
                maskPattern = "•••• ####",
                displayOrder = 2,
                cardFaceSlot = "primary",
                inputType = "masked_id",
                quickCopy = true
            ),
            DocumentFieldDefinition(
                key = "category",
                label = "Category",
                displayOrder = 3,
                cardFaceSlot = "secondary",
                inputType = "text"
            ),
            DocumentFieldDefinition(
                key = "name",
                label = "Name",
                displayOrder = 4,
                cardFaceSlot = "secondary",
                inputType = "text"
            ),
            DocumentFieldDefinition(
                key = "expiry_date",
                label = "Expiry Date",
                displayOrder = 5,
                cardFaceSlot = "secondary",
                inputType = "date"
            ),
            DocumentFieldDefinition(
                key = "contact_number",
                label = "Phone Number",
                displayOrder = 6,
                cardFaceSlot = "secondary",
                inputType = "phone",
                quickCopy = true
            ),
            DocumentFieldDefinition(
                key = "notes",
                label = "Notes",
                displayOrder = 7,
                cardFaceSlot = "secondary",
                inputType = "text"
            ),
            DocumentFieldDefinition(
                key = "barcode_value",
                label = "Barcode",
                displayOrder = 8,
                cardFaceSlot = "secondary",
                inputType = "text"
            ),
            DocumentFieldDefinition(
                key = "qr_code",
                label = "QR Code",
                displayOrder = 9,
                cardFaceSlot = "secondary",
                inputType = "text"
            )
        )
    )
    return ResolvedDocumentType(
        packId = "global",
        packVersion = "1.0.0",
        qualifiedTypeId = "custom:card",
        definition = definition,
        effectiveCaptureModes = definition.captureModes,
        effectiveSupportedScans = definition.supportedScans,
        isDegraded = false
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
