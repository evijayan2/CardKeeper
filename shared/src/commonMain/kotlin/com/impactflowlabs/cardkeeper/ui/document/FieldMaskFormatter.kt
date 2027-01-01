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
     * - Otherwise, `#` reveals the trailing alphanumeric characters of [value] and the
     *   remaining characters are masked, so a longer value never collapses to the literal
     *   pattern width (e.g. `•••####` over a 10-character value renders `••••••1234`).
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
        val revealCount = pattern.count { it == '#' }

        // Exact-width patterns (e.g. `XXXX-XXXX-####` for Aadhaar, `XXXXX####X` for
        // PAN, `•••• •••• •••• ####` for cards, `XXX••••###` for EPIC): keep the
        // pattern's own layout and separators and reveal only its `#` positions.
        if (slotCount == clean.length && revealCount > 0) {
            return applyPositionalMask(clean, pattern)
        }

        // A value longer than a bullet-style pattern is masked to its own length
        // instead of collapsing onto the pattern's literal characters (e.g. 10 digits
        // against `•••####` must not truncate to the 7 pattern characters — it masks
        // every digit except the trailing `####`). Patterns using `X` placeholders
        // (e.g. EPIC `XXX••••###`) keep their fixed stylistic layout. Patterns without
        // reveal slots (e.g. CVV `•••`) always render their fixed mask width.
        if (clean.length > slotCount && revealCount > 0 && !pattern.contains('X')) {
            return applyLengthScaledTrailingMask(clean, revealCount)
        }

        return applyTrailingMask(clean, pattern)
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

    /**
     * Masks a value using the pattern's layout: `X`/`•`/`*` slots are rendered as mask
     * characters, separators are preserved, and the trailing `#` slots reveal the last
     * characters of [clean]. If the value is shorter than the reveal count, the missing
     * positions stay masked rather than leaking shorter data.
     */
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
                    'X', MASK_CHAR, '*' -> append(ch)
                    else -> append(ch)
                }
            }
        }
    }

    /**
     * Masks a value longer than the pattern's declared width: every character except the
     * trailing `#` positions is masked, and the mask spans the value's real length so a
     * 10-digit value against `•••####` becomes `••••••1234` instead of collapsing onto
     * the 7 literal pattern characters.
     */
    private fun applyLengthScaledTrailingMask(clean: String, revealCount: Int): String {
        val trailing = if (revealCount > 0) clean.takeLast(revealCount) else ""
        val maskedCount = (clean.length - trailing.length).coerceAtLeast(0)
        return MASK_CHAR.toString().repeat(maskedCount) + trailing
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

    // A stored value made only of mask characters (runs of '•'/'*', or an "XXX…" masked
    // prefix) plus the characters the pattern reveals is a partial number, not the full
    // one. Anything else is a complete value shorter than the pattern's slot count —
    // real document numbers vary in length (e.g. 8-character passport numbers against
    // the 9-slot "••••••###" pattern) — so it stays revealable once no companion field
    // above has supplied a fuller value.
    val looksMasked = rawValue.any { it == FieldMaskFormatter.MASK_CHAR || it == '*' } ||
        rawValue.contains("XXX", ignoreCase = true)

    val trailing = compactRaw.takeLast(pattern.count { it == '#' })
    return fieldValues.values.asSequence()
        .map { it.trim() }
        .filter { it.isNotBlank() && !it.equals(rawValue, ignoreCase = true) }
        .firstOrNull { candidate ->
            val compact = candidate.filter { it.isLetterOrDigit() }
            compact.length == slotCount &&
                FieldMaskFormatter.mask(candidate, pattern, sensitive = true) != candidate &&
                (trailing.isEmpty() || compact.endsWith(trailing, ignoreCase = true))
        } ?: rawValue.takeIf {
            !alreadyFullyMasked &&
                !looksMasked &&
                compactRaw.length > pattern.count { it == '#' }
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
    private val BIOMETRIC_REVEAL_CATEGORIES = setOf("identity", "finance", "travel")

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
