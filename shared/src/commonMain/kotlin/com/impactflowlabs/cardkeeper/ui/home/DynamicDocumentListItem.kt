package com.impactflowlabs.cardkeeper.ui.home

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType
import com.impactflowlabs.cardkeeper.ui.common.VaultListItem
import com.impactflowlabs.cardkeeper.ui.common.formatVaultLastFour
import com.impactflowlabs.cardkeeper.ui.common.resolveRegionTag
import com.impactflowlabs.cardkeeper.ui.document.FieldMaskFormatter
import com.impactflowlabs.cardkeeper.util.EXPIRY_FIELD_KEYS
import com.impactflowlabs.cardkeeper.util.isExpiryDateFieldKey
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.home_actions_for_cd
import org.jetbrains.compose.resources.stringResource

/**
 * Renders any schema-driven [DocumentRecord] on its owning Home tab using [VaultListItem],
 * masking sensitive fields by default and showing the pack's region badge.
 */
@Composable
fun DynamicDocumentListItem(
    record: DocumentRecord,
    onClick: (String) -> Unit,
    packDocumentTypesById: Map<String, ResolvedDocumentType> = emptyMap(),
    packCountriesByPackId: Map<String, String> = emptyMap(),
    onQuickActions: ((DocumentRecord) -> Unit)? = null
) {
    val financeGroup = remember(record.category, record.qualifiedTypeId, record.fieldsJson) {
        if (record.category == "finance") resolveFinanceGroup(record) else null
    }
    val icon = when (record.category) {
        "finance" -> when (financeGroup) {
            FinanceGroup.HEALTH_INSURANCE -> Icons.Filled.MedicalServices
            FinanceGroup.BANK_ACCOUNT -> Icons.Filled.AccountBalance
            else -> Icons.Filled.CreditCard
        }
        "identity" -> Icons.Filled.Badge
        "travel" -> Icons.Filled.Book
        "rewards" -> Icons.Filled.CardGiftcard
        else -> Icons.Filled.Badge
    }
    val regionTag = remember(record.packId, packCountriesByPackId) {
        resolveRegionTag(packCountriesByPackId[record.packId] ?: record.packId)
    }
    val listText = remember(record.fieldsJson, record.qualifiedTypeId, record.displayTitle, packDocumentTypesById) {
        buildDynamicListText(record, packDocumentTypesById[record.qualifiedTypeId])
    }

    VaultListItem(
        title = listText.title,
        titleAccessory = listText.titleAccessory,
        subtitle = listText.subtitle,
        secondaryText = listText.secondaryText,
        fallbackIcon = icon,
        iconContentDescription = listText.title,
        imagePath = record.frontImageRef,
        regionTag = regionTag,
        onClick = { onClick(record.id) },
        trailingBadge = if (onQuickActions != null) {
            {
                IconButton(onClick = { onQuickActions(record) }) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(Res.string.home_actions_for_cd, record.displayTitle)
                    )
                }
            }
        } else {
            null
        }
    )
}

/**
 * Lines shown for a document in a Home list, replicating the Play Store screenshot
 * line items: title, subtitle, and an optional third line (expiry or date of birth).
 */
internal data class DynamicListItemText(
    val title: String,
    val subtitle: String?,
    val secondaryText: String?,
    /** Smaller secondary label rendered right after [title] on the first line (e.g. card account name). */
    val titleAccessory: String? = null
)

/** Short-secret field keys that must never serve as a list's masked primary number. */
private val LIST_SECRET_KEYS = setOf("cvv", "cvc", "cvv2", "pin", "card_pin", "password", "passcode", "otp")

/**
 * User-entered label for this specific card/account (e.g. "Sapphire Reserve").
 * Shown on the subtitle line when an issuer already titles the item, as in the
 * Play Store screenshots ("Chase" / "Sapphire Reserve • •••• 4821").
 */
private val LIST_ACCOUNT_KEYS = listOf("account_name", "title")

/** Issuing organisation keys, in preference order, for the list title. */
private val LIST_ORG_KEYS = listOf(
    "issuer", "provider_name", "bank_name", "institution_name", "merchant_name", "merchant", "provider", "bank"
)

/** Full holder-name field keys, in preference order. */
private val LIST_FULL_NAME_KEYS = listOf(
    "holder_name", "cardholder_name", "policy_holder_name", "full_name", "fullname", "name_on_card"
)

private val LIST_GIVEN_NAME_KEYS = listOf("given_names", "given_name", "first_name", "firstname")
private val LIST_SURNAME_KEYS = listOf("surname", "last_name", "lastname")

/** Number-ish keys used for the masked subtitle when no field definitions are available. */
private val LIST_NUMBER_KEYS = listOf(
    "card_number", "account_number", "passport_number", "doc_number", "pan_number", "epic_number",
    "member_id", "uscis_number", "pass_id", "ssn_number", "aadhaar_number", "uid"
)

private val LIST_DOB_KEYS = listOf("dob", "date_of_birth")

/**
 * Builds the lines shown for [record] in a grouped Home list, replicating the
 * Play Store screenshot line items.
 *
 * The section header above the item already names the group (e.g. "Credit Cards"), so the
 * title must not repeat the document-type label stored in `displayTitle`
 * ("Credit Card (John Doe)") — and the parenthesised value there is usually the holder
 * name, which the second line already shows. Line content therefore follows the
 * screenshots per field availability:
 * - Credit/debit cards: issuer as title with the account name in smaller type beside it,
 *   holder • unmasked last digits on line 2, `EXP {expiry}` on line 3
 *   (e.g. "Chase  Sapphire Reserve" / "John Doe • 4821" / "EXP 08/29").
 * - Other finance: issuer/bank as title, then account name • masked number, then `EXP {expiry}`.
 * - Identity/travel: holder name as title (the type label is the group header), then the
 *   masked number, then `Expires: {expiry}` or `DOB: {dob}`
 *   (e.g. "Maya Patel" / "•••• 8291" / "DOB: 12/04/1992").
 * - Insurance/rewards/gift: provider/program name as title, holder • masked number.
 * Every line is de-duplicated against the lines above it so nothing is shown twice.
 */
internal fun buildDynamicListText(
    record: DocumentRecord,
    docType: ResolvedDocumentType?
): DynamicListItemText {
    val fields = runCatching { record.fieldsMap() }.getOrDefault(emptyMap())
    val orderedDefs = docType?.orderedFields().orEmpty()

    fun value(key: String): String? =
        fields[key]?.trim()?.takeIf { it.isNotBlank() }

    fun firstValue(keys: List<String>): String? = keys.firstNotNullOfOrNull { value(it) }

    val personName = firstValue(LIST_FULL_NAME_KEYS)
        ?: run {
            val given = firstValue(LIST_GIVEN_NAME_KEYS)
            val surname = firstValue(LIST_SURNAME_KEYS)
            listOfNotNull(given, surname).joinToString(" ").takeIf { it.isNotBlank() }
        }

    // Credit/debit card rows show only the unmasked trailing digits (e.g. `4821`)
    // without mask characters so the long card number never wraps or ellipsizes.
    // Other document types keep their declarative `maskPattern` output.
    val primaryDef = orderedDefs.firstOrNull { def ->
        def.sensitive &&
            def.key.lowercase() !in LIST_SECRET_KEYS &&
            !value(def.key).isNullOrBlank()
    }
    val primaryEntry = primaryDef?.let { it.key to value(it.key).orEmpty() }
        ?: LIST_NUMBER_KEYS.firstNotNullOfOrNull { key -> value(key)?.let { key to it } }
    val primaryMasked = primaryEntry?.let { (key, raw) ->
        if (key.equals("card_number", ignoreCase = true)) {
            lastFourUnmasked(raw)
        } else if (primaryDef != null) {
            FieldMaskFormatter.mask(raw, primaryDef.maskPattern, sensitive = true)
        } else {
            formatVaultLastFour(raw)
        }
    }

    val genericText = orderedDefs.firstOrNull { def ->
        !def.sensitive &&
            def.inputType == "text" &&
            def.key.lowercase() !in LIST_SECRET_KEYS &&
            !value(def.key).isNullOrBlank()
    }?.let { value(it.key) }

    val orgLabel = firstValue(LIST_ORG_KEYS)
    val accountLabel = firstValue(LIST_ACCOUNT_KEYS)
    val isPaymentCard = primaryEntry?.first?.equals("card_number", ignoreCase = true) == true

    val title = orgLabel
        ?: accountLabel
        ?: personName
        ?: value("name")
        ?: genericText
        ?: primaryMasked
        ?: cleanedDisplayTitle(record)
        ?: record.qualifiedTypeId.substringAfter(':', record.qualifiedTypeId)
            .replace('_', ' ')
            .trim()
            .replaceFirstChar { it.uppercase() }
            .ifBlank { "Document" }

    // Payment cards put the user's account label right after the issuer on the first
    // line ("Chase  Sapphire Reserve"), so the second line is holder + last digits
    // ("John Doe • 4821") and the third line is the expiry.
    val titleAccessory = if (
        isPaymentCard &&
        orgLabel != null &&
        accountLabel != null &&
        !accountLabel.equals(orgLabel, ignoreCase = true)
    ) {
        accountLabel
    } else {
        null
    }

    // Second line: holder name (or the account label when it isn't already on line 1),
    // always followed by the number, and never repeating whatever the title shows.
    val subtitleLabel = when {
        titleAccessory != null -> personName?.takeIf { !it.equals(title, ignoreCase = true) }
        else -> accountLabel?.takeIf { !it.equals(title, ignoreCase = true) }
            ?: personName?.takeIf { !it.equals(title, ignoreCase = true) }
    }

    val subtitle = listOfNotNull(subtitleLabel, primaryMasked)
        .filter { !it.equals(title, ignoreCase = true) && !it.equals(titleAccessory, ignoreCase = true) }
        .distinctBy { it.lowercase() }
        .take(2)
        .joinToString(" • ")
        .ifBlank { null }

    // Third line, as in the screenshots: `EXP {expiry}` on Finance items,
    // `Expires: {expiry}` elsewhere, falling back to `DOB: {dob}` for identity docs.
    // Expiry keys come from the canonical EXPIRY_FIELD_KEYS list (which includes the
    // passport pack's "date_of_expiry") plus any other "*expir*" key in the record, so
    // the line renders even when the pack doc-type is unavailable to the Home list.
    val expiryValue = orderedDefs.firstOrNull { def ->
        def.inputType == "date" &&
            isExpiryDateFieldKey(def.key) &&
            !value(def.key).isNullOrBlank()
    }?.let { value(it.key) }
        ?: firstValue(EXPIRY_FIELD_KEYS)
        ?: fields.entries.firstOrNull { (key, fieldValue) ->
            isExpiryDateFieldKey(key) && fieldValue.isNotBlank()
        }?.value?.trim()?.takeIf { it.isNotBlank() }

    val secondaryText = when {
        !expiryValue.isNullOrBlank() ->
            if (record.category == "finance") "EXP $expiryValue" else "Expires: $expiryValue"
        record.category == "identity" ->
            firstValue(LIST_DOB_KEYS)?.let { "DOB: $it" }
        else -> null
    }

    return DynamicListItemText(
        title = title,
        subtitle = subtitle,
        secondaryText = secondaryText,
        titleAccessory = titleAccessory
    )
}

/**
 * Title pieces for the detail (view-item) screen, mirroring the Home list item the
 * user tapped instead of repeating the persisted `"Credit Card (John Doe)"` format:
 * the identifying value is the heading ("Chase", "Maya Patel"), the account label
 * trails it in smaller type, and the document type is demoted to a quiet subtitle.
 */
data class DocumentDetailTitle(
    val title: String,
    val titleAccessory: String? = null,
    val subtitle: String? = null
)

/** Builds [DocumentDetailTitle] for the view-item screen from [record] and its [docType]. */
fun buildDocumentDetailTitle(
    record: DocumentRecord,
    docType: ResolvedDocumentType?,
    localeTag: String = "en"
): DocumentDetailTitle {
    val listText = buildDynamicListText(record, docType)
    val typeLabel = docType?.localizedDisplayName(localeTag)?.trim()?.takeIf { it.isNotBlank() }
        ?: record.displayTitle.substringBefore('(').trim().takeIf { it.isNotBlank() }
        ?: record.qualifiedTypeId.substringAfter(':', record.qualifiedTypeId)
            .replace('_', ' ')
            .trim()
            .replaceFirstChar { it.uppercase() }
            .ifBlank { null }
    val subtitle = typeLabel?.takeIf { label ->
        !label.equals(listText.title, ignoreCase = true) &&
            !label.equals(listText.titleAccessory, ignoreCase = true)
    }
    return DocumentDetailTitle(
        title = listText.title,
        titleAccessory = listText.titleAccessory,
        subtitle = subtitle
    )
}

/** Returns the trailing four identifier characters with separators stripped, no mask. */
private fun lastFourUnmasked(value: String?): String? =
    value?.filter { it.isLetterOrDigit() }?.takeLast(4)?.takeIf { it.isNotEmpty() }

/**
 * Strips the document-type label from a persisted `displayTitle` of the form
 * `"Credit Card (John Doe)"`, keeping only the identifying value in parentheses.
 * Used only when no field value is available to identify the item.
 */
private fun cleanedDisplayTitle(record: DocumentRecord): String? {
    val raw = record.displayTitle.trim().takeIf { it.isNotBlank() } ?: return null
    val match = Regex("""^.*\(([^()]*)\)\s*$""").find(raw) ?: return raw
    return match.groupValues[1].trim().takeIf { it.isNotBlank() } ?: raw
}
