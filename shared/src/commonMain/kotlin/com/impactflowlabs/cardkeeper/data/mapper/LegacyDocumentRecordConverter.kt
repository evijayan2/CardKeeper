package com.impactflowlabs.cardkeeper.data.mapper

import com.impactflowlabs.cardkeeper.data.entity.AadharCard
import com.impactflowlabs.cardkeeper.data.entity.AccountType
import com.impactflowlabs.cardkeeper.data.entity.CustomCard
import com.impactflowlabs.cardkeeper.data.entity.CustomCardCategories
import com.impactflowlabs.cardkeeper.data.entity.DocumentType
import com.impactflowlabs.cardkeeper.data.entity.FinancialAccount
import com.impactflowlabs.cardkeeper.data.entity.GiftCard
import com.impactflowlabs.cardkeeper.data.entity.GreenCard
import com.impactflowlabs.cardkeeper.data.entity.IdentityDocument
import com.impactflowlabs.cardkeeper.data.entity.InsuranceCard
import com.impactflowlabs.cardkeeper.data.entity.PanCard
import com.impactflowlabs.cardkeeper.data.entity.Passport
import com.impactflowlabs.cardkeeper.data.entity.RewardCard
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord

/**
 * Lossless, idempotent converters from the 10 legacy Room/SQLDelight entities into generic
 * [DocumentRecord] rows (`KARDS-217`). Deterministic IDs prevent duplicates across re-runs.
 */
object LegacyDocumentRecordConverter {

    fun fromFinancialAccount(account: FinancialAccount, timestampMs: Long): DocumentRecord {
        val isBank = account.type == AccountType.BANK_ACCOUNT
        val qualifiedTypeId = if (isBank) "global:cheque" else "global:credit_card"
        val fields = DocumentRecord.encodeFields(
            mapOf(
                "issuer" to if (!isBank) account.institutionName else null,
                "bank_name" to if (isBank) account.institutionName else null,
                "account_name" to account.accountName,
                "account_sub_type" to account.accountSubType?.name?.replace('_', ' '),
                "cardholder_name" to if (!isBank) account.holderName else null,
                "holder_name" to if (isBank) account.holderName else null,
                "holder_address" to account.holderAddress,
                "card_number" to if (!isBank) account.number else null,
                "account_number" to if (isBank) account.number else null,
                "cvv" to account.cvv,
                "pin" to account.cardPin,
                "expiry_date" to account.expiryDate,
                "card_scheme" to account.cardNetwork,
                "routing_number" to account.routingNumber,
                "ifsc_code" to account.ifscCode,
                "swift_code" to account.swiftCode,
                "branch_code" to account.branchCode,
                "wire_number" to account.wireNumber,
                "branch_address" to account.branchAddress,
                "branch_contact_number" to account.branchContactNumber,
                "linked_phone_number" to account.linkedPhoneNumber,
                "customer_service_number" to account.lostCardContactNumber,
                "bank_web_url" to account.bankWebUrl,
                "pin_hint" to account.pinHint,
                "bank_brand_color" to account.bankBrandColor?.toString(),
                "statement_date" to account.statementDate?.toString(),
                "color_theme" to account.colorTheme?.toString(),
                "legacy_account_type" to account.type.name,
                "notes" to account.notes
            )
        )
        return DocumentRecord(
            id = "legacy:financial:${account.id}",
            qualifiedTypeId = qualifiedTypeId,
            packId = "global",
            category = "finance",
            displayTitle = account.accountName.ifBlank { account.institutionName },
            fieldsJson = fields,
            barcodePayload = account.barcode,
            barcodeFormat = account.barcodeFormat?.toString(),
            frontImageRef = account.frontImagePath,
            backImageRef = account.backImagePath,
            extraImageRefsJson = DocumentRecord.encodeExtraImageRefs(listOfNotNull(account.logoImagePath)),
            createdAt = timestampMs,
            updatedAt = timestampMs
        )
    }

    fun fromAadharCard(card: AadharCard, timestampMs: Long): DocumentRecord = DocumentRecord(
        id = "legacy:aadhaar:${card.id}",
        qualifiedTypeId = "in:aadhaar",
        packId = "in",
        category = "identity",
        displayTitle = card.holderName.ifBlank { "Aadhaar Card" },
        fieldsJson = DocumentRecord.encodeFields(
            mapOf(
                "holder_name" to card.holderName,
                "masked_aadhaar_number" to card.maskedAadhaarNumber,
                "uid" to card.uid,
                "vid" to card.vid,
                "dob" to card.dob,
                "sex" to card.gender,
                "address" to card.address,
                "pincode" to card.pincode,
                "reference_id" to card.referenceId,
                "enrollment_number" to card.enrollmentNumber,
                "mobile" to card.mobile,
                "email" to card.email,
                "photo_base64" to card.photoBase64,
                "qr_timestamp" to card.timestamp,
                "digital_signature" to card.digitalSignature,
                "certificate_id" to card.certificateId
            )
        ),
        barcodePayload = card.qrData,
        barcodeFormat = if (!card.qrData.isNullOrBlank()) QR_CODE_FORMAT else null,
        frontImageRef = card.frontImagePath,
        backImageRef = card.backImagePath,
        createdAt = timestampMs,
        updatedAt = timestampMs
    )

    fun fromPanCard(card: PanCard, timestampMs: Long): DocumentRecord = DocumentRecord(
        id = "legacy:pan:${card.id}",
        qualifiedTypeId = "in:pan",
        packId = "in",
        category = "identity",
        displayTitle = card.holderName.ifBlank { "PAN Card" },
        fieldsJson = DocumentRecord.encodeFields(
            mapOf(
                "pan_number" to card.panNumber,
                "holder_name" to card.holderName,
                "father_name" to card.fatherName,
                "dob" to card.dob,
                "issue_date" to card.issueDate,
                "acknowledgement_number" to card.acknowledgementNumber
            )
        ),
        frontImageRef = card.frontImagePath,
        backImageRef = card.backImagePath,
        createdAt = timestampMs,
        updatedAt = timestampMs
    )

    fun fromPassport(passport: Passport, timestampMs: Long): DocumentRecord {
        val fullName = listOfNotNull(passport.givenNames, passport.surname)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        return DocumentRecord(
            id = "legacy:passport:${passport.id}",
            qualifiedTypeId = "global:passport",
            packId = "global",
            category = "travel",
            displayTitle = fullName.ifBlank { "Passport ${passport.countryCode}".trim() },
            fieldsJson = DocumentRecord.encodeFields(
                mapOf(
                    "passport_number" to passport.passportNumber,
                    "country_code" to passport.countryCode,
                    "surname" to passport.surname,
                    "given_names" to passport.givenNames,
                    "nationality" to passport.nationality,
                    "dob" to passport.dob,
                    "place_of_birth" to passport.placeOfBirth,
                    "sex" to passport.sex,
                    "date_of_issue" to passport.dateOfIssue,
                    "date_of_expiry" to passport.dateOfExpiry,
                    "authority" to passport.authority,
                    "endorsements" to passport.endorsements,
                    "father_name" to passport.fatherName,
                    "mother_name" to passport.motherName,
                    "spouse_name" to passport.spouseName,
                    "address" to passport.address,
                    "place_of_issue" to passport.placeOfIssue,
                    "file_number" to passport.fileNumber
                )
            ),
            frontImageRef = passport.frontImagePath,
            backImageRef = passport.backImagePath,
            extraImageRefsJson = DocumentRecord.encodeExtraImageRefs(passport.extraImagePaths),
            createdAt = timestampMs,
            updatedAt = timestampMs
        )
    }

    fun fromGreenCard(card: GreenCard, timestampMs: Long): DocumentRecord {
        val fullName = listOf(card.givenName, card.surname).filter { it.isNotBlank() }.joinToString(" ")
        return DocumentRecord(
            id = "legacy:greencard:${card.id}",
            qualifiedTypeId = "us:green_card",
            packId = "us",
            category = "travel",
            displayTitle = fullName.ifBlank { "Green Card" },
            fieldsJson = DocumentRecord.encodeFields(
                mapOf(
                    "given_name" to card.givenName,
                    "surname" to card.surname,
                    "uscis_number" to card.uscisNumber,
                    "category" to card.category,
                    "country_of_birth" to card.countryOfBirth,
                    "dob" to card.dob,
                    "sex" to card.sex,
                    "expiry_date" to card.expiryDate,
                    "resident_since" to card.residentSince
                )
            ),
            frontImageRef = card.frontImagePath,
            backImageRef = card.backImagePath,
            createdAt = timestampMs,
            updatedAt = timestampMs
        )
    }

    fun packIdForIdentityDocument(doc: IdentityDocument): String {
        val country = doc.country.trim().uppercase()
        val isIndia = country in setOf("IN", "IND", "INDIA")
        return when (doc.type) {
            DocumentType.PASSPORT -> "global"
            DocumentType.GREEN_CARD, DocumentType.SSN -> "us"
            DocumentType.AADHAR, DocumentType.PAN, DocumentType.VOTER_ID -> "in"
            DocumentType.DRIVER_LICENSE, DocumentType.OTHER -> if (isIndia) "in" else "us"
        }
    }

    fun fromIdentityDocument(doc: IdentityDocument, timestampMs: Long): DocumentRecord {
        val country = doc.country.trim().uppercase()
        val isIndia = country in setOf("IN", "IND", "INDIA")
        val packId = packIdForIdentityDocument(doc)
        val (typeId, category) = when (doc.type) {
            DocumentType.PASSPORT -> "passport" to "travel"
            DocumentType.GREEN_CARD -> "green_card" to "travel"
            DocumentType.AADHAR -> "aadhaar" to "identity"
            DocumentType.PAN -> "pan" to "identity"
            DocumentType.DRIVER_LICENSE ->
                if (packId == "in") "driving_license" to "identity"
                else "drivers_license" to "identity"
            DocumentType.SSN -> "ssn" to "identity"
            DocumentType.VOTER_ID -> "voter_id" to "identity"
            DocumentType.OTHER ->
                if (packId == "in") "driving_license" to "identity"
                else "drivers_license" to "identity"
        }
        val nameParts = doc.holderName.trim().split(Regex("\\s+"), limit = 2)
        val fields = buildMap<String, String?> {
            put("doc_number", doc.docNumber)
            put("holder_name", doc.holderName)
            put("country", doc.country)
            put("state", doc.state)
            put("address", doc.address)
            put("dob", doc.dob)
            put("issue_date", doc.issueDate)
            put("expiry_date", doc.expiryDate)
            put("issuing_authority", doc.issuingAuthority)
            put("sex", doc.sex)
            put("eye_color", doc.eyeColor)
            put("height", doc.height)
            put("license_class", doc.licenseClass)
            put("restrictions", doc.restrictions)
            put("endorsements", doc.endorsements)
            put("metadata", doc.metadata)
            put("legacy_document_type", doc.type.name)
            when (doc.type) {
                DocumentType.PASSPORT -> {
                    put("passport_number", doc.docNumber)
                    put("country_code", doc.country)
                    put("date_of_issue", doc.issueDate)
                    put("date_of_expiry", doc.expiryDate)
                    put("authority", doc.issuingAuthority)
                }
                DocumentType.GREEN_CARD -> put("uscis_number", doc.docNumber)
                DocumentType.AADHAR -> put("masked_aadhaar_number", doc.docNumber)
                DocumentType.PAN -> put("pan_number", doc.docNumber)
                DocumentType.DRIVER_LICENSE -> if (isIndia) put("dl_number", doc.docNumber)
                DocumentType.SSN -> {
                    put("ssn_number", doc.docNumber)
                    put("date_of_issue", doc.issueDate)
                    put("firstname", nameParts.getOrNull(0))
                    put("lastname", nameParts.getOrNull(1))
                }
                DocumentType.VOTER_ID -> {
                    put("epic_number", doc.docNumber)
                    put("gender", doc.sex)
                }
                DocumentType.OTHER -> Unit
            }
        }
        return DocumentRecord(
            id = "legacy:identity:${doc.id}",
            qualifiedTypeId = "$packId:$typeId",
            packId = packId,
            category = category,
            displayTitle = doc.holderName.ifBlank { doc.type.name.replace('_', ' ') },
            fieldsJson = DocumentRecord.encodeFields(fields),
            frontImageRef = doc.frontImagePath,
            backImageRef = doc.backImagePath,
            createdAt = timestampMs,
            updatedAt = timestampMs
        )
    }

    fun fromInsuranceCard(card: InsuranceCard, timestampMs: Long): DocumentRecord = DocumentRecord(
        id = "legacy:insurance:${card.id}",
        qualifiedTypeId = "us:health_insurance",
        packId = "us",
        category = "finance",
        displayTitle = card.providerName.ifBlank { card.planName.orEmpty().ifBlank { "Insurance Card" } },
        fieldsJson = DocumentRecord.encodeFields(
            mapOf(
                "provider_name" to card.providerName,
                "plan_name" to card.planName,
                "policy_number" to card.policyNumber,
                "group_number" to card.groupNumber,
                "member_id" to card.memberId,
                "policy_holder_name" to card.policyHolderName,
                "expiry_date" to card.expiryDate,
                "website" to card.website,
                "customer_service_number" to card.customerServiceNumber,
                "insurance_type" to card.type.name,
                "color_theme" to card.colorTheme?.toString(),
                "notes" to card.notes
            )
        ),
        frontImageRef = card.frontImagePath,
        backImageRef = card.backImagePath,
        createdAt = timestampMs,
        updatedAt = timestampMs
    )

    fun fromGiftCard(card: GiftCard, timestampMs: Long): DocumentRecord = DocumentRecord(
        id = "legacy:giftcard:${card.id}",
        qualifiedTypeId = "global:gift_card",
        packId = "global",
        category = "rewards",
        displayTitle = card.providerName.ifBlank { "Gift Card" },
        fieldsJson = DocumentRecord.encodeFields(
            mapOf(
                "provider_name" to card.providerName,
                "card_number" to card.cardNumber,
                "pin" to card.pin,
                "barcode_value" to card.barcode,
                "qr_code" to card.qrCode,
                "notes" to card.notes
            )
        ),
        barcodePayload = card.barcode ?: card.qrCode,
        barcodeFormat = card.barcodeFormat?.toString()
            ?: if (card.barcode.isNullOrBlank() && !card.qrCode.isNullOrBlank()) QR_CODE_FORMAT else null,
        frontImageRef = card.frontImagePath,
        backImageRef = card.backImagePath,
        extraImageRefsJson = DocumentRecord.encodeExtraImageRefs(listOfNotNull(card.logoImagePath)),
        createdAt = timestampMs,
        updatedAt = timestampMs
    )

    fun fromRewardCard(card: RewardCard, timestampMs: Long): DocumentRecord = DocumentRecord(
        id = "legacy:rewards:${card.id}",
        qualifiedTypeId = "global:rewards_card",
        packId = "global",
        category = "rewards",
        displayTitle = card.name.ifBlank { "Rewards Card" },
        fieldsJson = DocumentRecord.encodeFields(
            mapOf(
                "name" to card.name,
                "barcode_value" to card.barcode,
                "linked_phone_number" to card.linkedPhoneNumber,
                "legacy_account_type" to card.type.name,
                "notes" to card.notes
            )
        ),
        barcodePayload = card.barcode,
        barcodeFormat = card.barcodeFormat?.toString(),
        frontImageRef = card.frontImagePath,
        backImageRef = card.backImagePath,
        extraImageRefsJson = DocumentRecord.encodeExtraImageRefs(listOfNotNull(card.logoImagePath)),
        createdAt = timestampMs,
        updatedAt = timestampMs
    )

    fun fromCustomCard(card: CustomCard, timestampMs: Long): DocumentRecord = DocumentRecord(
        id = "legacy:customcard:${card.id}",
        qualifiedTypeId = "custom:card",
        packId = "global",
        category = CustomCardCategories.normalize(card.category).lowercase(),
        displayTitle = card.title.ifBlank { "Custom Card" },
        fieldsJson = DocumentRecord.encodeFields(
            mapOf(
                "title" to card.title,
                "category" to card.category,
                "card_number" to card.cardNumber,
                "name" to card.name,
                "expiry_date" to card.expiryDate,
                "contact_number" to card.contactNumber,
                "barcode_value" to card.barcode,
                "qr_code" to card.qrCode,
                "notes" to card.notes
            )
        ),
        barcodePayload = card.barcode ?: card.qrCode,
        barcodeFormat = card.barcodeFormat?.toString()
            ?: if (card.barcode.isNullOrBlank() && !card.qrCode.isNullOrBlank()) QR_CODE_FORMAT else null,
        frontImageRef = card.frontImagePath,
        backImageRef = card.backImagePath,
        extraImageRefsJson = DocumentRecord.encodeExtraImageRefs(
            listOfNotNull(card.logoImagePath) + card.extraImagePaths
        ),
        createdAt = timestampMs,
        updatedAt = timestampMs
    )

    /** Matches ML Kit `Barcode.FORMAT_QR_CODE` without pulling Android SDK into `:shared`. */
    const val QR_CODE_FORMAT = "256"
}
