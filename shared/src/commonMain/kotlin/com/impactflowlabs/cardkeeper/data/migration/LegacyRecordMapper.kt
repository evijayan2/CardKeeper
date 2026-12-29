package com.impactflowlabs.cardkeeper.data.migration

import com.impactflowlabs.cardkeeper.Aadhar_cards
import com.impactflowlabs.cardkeeper.Custom_cards
import com.impactflowlabs.cardkeeper.Financial_accounts
import com.impactflowlabs.cardkeeper.Gift_cards
import com.impactflowlabs.cardkeeper.Green_cards
import com.impactflowlabs.cardkeeper.Identity_documents
import com.impactflowlabs.cardkeeper.Insurance_cards
import com.impactflowlabs.cardkeeper.Organization_metadata
import com.impactflowlabs.cardkeeper.Pan_cards
import com.impactflowlabs.cardkeeper.Passports
import com.impactflowlabs.cardkeeper.Reward_cards
import com.impactflowlabs.cardkeeper.data.mapper.LegacyDocumentRecordConverter
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord

/**
 * Non-destructive, idempotent mappers converting the 10 legacy SQLDelight entity rows
 * into generic [DocumentRecord] entries with `profileId = "self"` and preserved
 * [Organization_metadata] (`folderName`, `tags`).
 */
object LegacyRecordMapper {

    fun fromFinancialAccount(
        row: Financial_accounts,
        org: Organization_metadata? = null,
        nowEpochMs: Long = 0L
    ): DocumentRecord {
        val typeSlug = when (row.type.uppercase()) {
            "DEBIT_CARD" -> "debit_card"
            "BANK_ACCOUNT", "CHECKING", "SAVINGS" -> "bank_account"
            else -> "credit_card"
        }
        return DocumentRecord(
            id = "legacy:financial_accounts:${row.id}",
            profileId = DocumentRecord.DEFAULT_PROFILE_ID,
            qualifiedTypeId = "global:$typeSlug",
            packId = "global",
            category = "finance",
            displayTitle = row.accountName.ifBlank { row.institutionName },
            fieldsJson = DocumentRecord.encodeFields(
                mapOf(
                    "institution_name" to row.institutionName,
                    "account_name" to row.accountName,
                    "holder_name" to row.holderName,
                    "card_number" to row.number,
                    "cvv" to row.cvv,
                    "expiry_date" to row.expiryDate,
                    "card_network" to row.cardNetwork,
                    "routing_number" to row.routingNumber,
                    "ifsc_code" to row.ifscCode,
                    "swift_code" to row.swiftCode,
                    "linked_phone_number" to row.linkedPhoneNumber,
                    "notes" to row.notes
                )
            ),
            barcodePayload = row.barcode,
            barcodeFormat = row.barcodeFormat?.toString(),
            frontImageRef = row.frontImagePath,
            backImageRef = row.backImagePath,
            folderName = org?.folderName,
            tagsJson = org?.tags,
            createdAt = nowEpochMs,
            updatedAt = nowEpochMs
        )
    }

    fun fromAadharCard(
        row: Aadhar_cards,
        org: Organization_metadata? = null,
        nowEpochMs: Long = 0L
    ): DocumentRecord = DocumentRecord(
        id = "legacy:aadhar_cards:${row.id}",
        profileId = DocumentRecord.DEFAULT_PROFILE_ID,
        qualifiedTypeId = "in:aadhaar",
        packId = "in",
        category = "identity",
        displayTitle = row.holderName.ifBlank { "Aadhaar Card" },
        fieldsJson = DocumentRecord.encodeFields(
            mapOf(
                "holder_name" to row.holderName,
                "masked_aadhaar_number" to row.maskedAadhaarNumber,
                "uid" to row.uid,
                "vid" to row.vid,
                "dob" to row.dob,
                "gender" to row.gender,
                "address" to row.address,
                "pincode" to row.pincode,
                "mobile" to row.mobile,
                "email" to row.email
            )
        ),
        barcodePayload = row.qrData,
        barcodeFormat = if (!row.qrData.isNullOrBlank()) LegacyDocumentRecordConverter.QR_CODE_FORMAT else null,
        frontImageRef = row.frontImagePath,
        backImageRef = row.backImagePath,
        folderName = org?.folderName,
        tagsJson = org?.tags,
        createdAt = nowEpochMs,
        updatedAt = nowEpochMs
    )

    fun fromPanCard(
        row: Pan_cards,
        org: Organization_metadata? = null,
        nowEpochMs: Long = 0L
    ): DocumentRecord = DocumentRecord(
        id = "legacy:pan_cards:${row.id}",
        profileId = DocumentRecord.DEFAULT_PROFILE_ID,
        qualifiedTypeId = "in:pan_card",
        packId = "in",
        category = "identity",
        displayTitle = row.holderName.ifBlank { "PAN Card" },
        fieldsJson = DocumentRecord.encodeFields(
            mapOf(
                "pan_number" to row.panNumber,
                "holder_name" to row.holderName,
                "father_name" to row.fatherName,
                "dob" to row.dob,
                "issue_date" to row.issueDate,
                "acknowledgement_number" to row.acknowledgementNumber
            )
        ),
        frontImageRef = row.frontImagePath,
        backImageRef = row.backImagePath,
        folderName = org?.folderName,
        tagsJson = org?.tags,
        createdAt = nowEpochMs,
        updatedAt = nowEpochMs
    )

    fun fromIdentityDocument(
        row: Identity_documents,
        org: Organization_metadata? = null,
        nowEpochMs: Long = 0L
    ): DocumentRecord {
        val packId = when (row.country.trim().uppercase()) {
            "IN", "IND", "INDIA" -> "in"
            "US", "USA", "UNITED STATES" -> "us"
            else -> "global"
        }
        val typeId = when {
            packId == "in" && row.type.contains("DRIV", ignoreCase = true) -> "driving_license"
            packId == "us" && row.type.contains("DRIV", ignoreCase = true) -> "drivers_license"
            packId == "in" && row.type.contains("VOTER", ignoreCase = true) -> "voter_id"
            else -> row.type.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "identity_document" }
        }
        return DocumentRecord(
            id = "legacy:identity_documents:${row.id}",
            profileId = DocumentRecord.DEFAULT_PROFILE_ID,
            qualifiedTypeId = "$packId:$typeId",
            packId = packId,
            category = "identity",
            displayTitle = row.holderName.ifBlank { row.type },
            fieldsJson = DocumentRecord.encodeFields(
                mapOf(
                    "doc_number" to row.docNumber,
                    "holder_name" to row.holderName,
                    "country" to row.country,
                    "state" to row.state,
                    "dob" to row.dob,
                    "sex" to row.sex,
                    "address" to row.address,
                    "issue_date" to row.issueDate,
                    "expiry_date" to row.expiryDate,
                    "issuing_authority" to row.issuingAuthority,
                    "license_class" to row.licenseClass,
                    "restrictions" to row.restrictions,
                    "endorsements" to row.endorsements
                )
            ),
            frontImageRef = row.frontImagePath,
            backImageRef = row.backImagePath,
            folderName = org?.folderName,
            tagsJson = org?.tags,
            createdAt = nowEpochMs,
            updatedAt = nowEpochMs
        )
    }

    fun fromPassport(
        row: Passports,
        org: Organization_metadata? = null,
        nowEpochMs: Long = 0L
    ): DocumentRecord = DocumentRecord(
        id = "legacy:passports:${row.id}",
        profileId = DocumentRecord.DEFAULT_PROFILE_ID,
        qualifiedTypeId = "global:passport",
        packId = "global",
        category = "travel",
        displayTitle = listOfNotNull(row.givenNames, row.surname).joinToString(" ").ifBlank { "Passport" },
        fieldsJson = DocumentRecord.encodeFields(
            mapOf(
                "passport_number" to row.passportNumber,
                "country_code" to row.countryCode,
                "surname" to row.surname,
                "given_names" to row.givenNames,
                "nationality" to row.nationality,
                "dob" to row.dob,
                "sex" to row.sex,
                "place_of_birth" to row.placeOfBirth,
                "date_of_issue" to row.dateOfIssue,
                "date_of_expiry" to row.dateOfExpiry,
                "authority" to row.authority,
                "file_number" to row.fileNumber
            )
        ),
        frontImageRef = row.frontImagePath,
        backImageRef = row.backImagePath,
        folderName = org?.folderName,
        tagsJson = org?.tags,
        createdAt = nowEpochMs,
        updatedAt = nowEpochMs
    )

    fun fromGreenCard(
        row: Green_cards,
        org: Organization_metadata? = null,
        nowEpochMs: Long = 0L
    ): DocumentRecord = DocumentRecord(
        id = "legacy:green_cards:${row.id}",
        profileId = DocumentRecord.DEFAULT_PROFILE_ID,
        qualifiedTypeId = "us:green_card",
        packId = "us",
        category = "travel",
        displayTitle = "${row.givenName} ${row.surname}".trim().ifBlank { "Green Card" },
        fieldsJson = DocumentRecord.encodeFields(
            mapOf(
                "uscis_number" to row.uscisNumber,
                "surname" to row.surname,
                "given_name" to row.givenName,
                "category" to row.category,
                "country_of_birth" to row.countryOfBirth,
                "dob" to row.dob,
                "sex" to row.sex,
                "expiry_date" to row.expiryDate,
                "resident_since" to row.residentSince
            )
        ),
        frontImageRef = row.frontImagePath,
        backImageRef = row.backImagePath,
        folderName = org?.folderName,
        tagsJson = org?.tags,
        createdAt = nowEpochMs,
        updatedAt = nowEpochMs
    )

    fun fromInsuranceCard(
        row: Insurance_cards,
        org: Organization_metadata? = null,
        nowEpochMs: Long = 0L
    ): DocumentRecord = DocumentRecord(
        id = "legacy:insurance_cards:${row.id}",
        profileId = DocumentRecord.DEFAULT_PROFILE_ID,
        qualifiedTypeId = "global:insurance_card",
        packId = "global",
        category = "finance",
        displayTitle = row.providerName.ifBlank { "Insurance Card" },
        fieldsJson = DocumentRecord.encodeFields(
            mapOf(
                "provider_name" to row.providerName,
                "plan_name" to row.planName,
                "insurance_type" to row.type,
                "policy_number" to row.policyNumber,
                "group_number" to row.groupNumber,
                "member_id" to row.memberId,
                "policy_holder_name" to row.policyHolderName,
                "expiry_date" to row.expiryDate,
                "customer_service_number" to row.customerServiceNumber,
                "notes" to row.notes
            )
        ),
        frontImageRef = row.frontImagePath,
        backImageRef = row.backImagePath,
        folderName = org?.folderName,
        tagsJson = org?.tags,
        createdAt = nowEpochMs,
        updatedAt = nowEpochMs
    )

    fun fromRewardCard(
        row: Reward_cards,
        org: Organization_metadata? = null,
        nowEpochMs: Long = 0L
    ): DocumentRecord = DocumentRecord(
        id = "legacy:reward_cards:${row.id}",
        profileId = DocumentRecord.DEFAULT_PROFILE_ID,
        qualifiedTypeId = "global:reward_card",
        packId = "global",
        category = "rewards",
        displayTitle = row.name.ifBlank { "Reward Card" },
        fieldsJson = DocumentRecord.encodeFields(
            mapOf(
                "name" to row.name,
                "type" to row.type,
                "linked_phone_number" to row.linkedPhoneNumber,
                "notes" to row.notes
            )
        ),
        barcodePayload = row.barcode,
        barcodeFormat = row.barcodeFormat?.toString(),
        frontImageRef = row.frontImagePath,
        backImageRef = row.backImagePath,
        folderName = org?.folderName,
        tagsJson = org?.tags,
        createdAt = nowEpochMs,
        updatedAt = nowEpochMs
    )

    fun fromGiftCard(
        row: Gift_cards,
        org: Organization_metadata? = null,
        nowEpochMs: Long = 0L
    ): DocumentRecord = DocumentRecord(
        id = "legacy:gift_cards:${row.id}",
        profileId = DocumentRecord.DEFAULT_PROFILE_ID,
        qualifiedTypeId = "global:gift_card",
        packId = "global",
        category = "rewards",
        displayTitle = row.providerName.ifBlank { "Gift Card" },
        fieldsJson = DocumentRecord.encodeFields(
            mapOf(
                "provider_name" to row.providerName,
                "card_number" to row.cardNumber,
                "pin" to row.pin,
                "notes" to row.notes
            )
        ),
        barcodePayload = row.barcode ?: row.qrCode,
        barcodeFormat = row.barcodeFormat?.toString() ?: if (!row.qrCode.isNullOrBlank()) "QR_CODE" else null,
        frontImageRef = row.frontImagePath,
        backImageRef = row.backImagePath,
        folderName = org?.folderName,
        tagsJson = org?.tags,
        createdAt = nowEpochMs,
        updatedAt = nowEpochMs
    )

    fun fromCustomCard(
        row: Custom_cards,
        org: Organization_metadata? = null,
        nowEpochMs: Long = 0L
    ): DocumentRecord {
        val normalizedCategory = when (row.category.trim().lowercase()) {
            "finance", "financial" -> "finance"
            "identity", "id" -> "identity"
            "travel" -> "travel"
            else -> "rewards"
        }
        return DocumentRecord(
            id = "legacy:custom_cards:${row.id}",
            profileId = DocumentRecord.DEFAULT_PROFILE_ID,
            qualifiedTypeId = "custom:legacy_card",
            packId = "custom",
            category = normalizedCategory,
            displayTitle = row.title.ifBlank { row.name.orEmpty().ifBlank { "Custom Card" } },
            fieldsJson = DocumentRecord.encodeFields(
                mapOf(
                    "title" to row.title,
                    "name" to row.name,
                    "card_number" to row.cardNumber,
                    "expiry_date" to row.expiryDate,
                    "contact_number" to row.contactNumber,
                    "notes" to row.notes
                )
            ),
            barcodePayload = row.barcode ?: row.qrCode,
            barcodeFormat = row.barcodeFormat?.toString() ?: if (!row.qrCode.isNullOrBlank()) "QR_CODE" else null,
            frontImageRef = row.frontImagePath,
            backImageRef = row.backImagePath,
            folderName = org?.folderName,
            tagsJson = org?.tags,
            createdAt = nowEpochMs,
            updatedAt = nowEpochMs
        )
    }
}
