package com.impactflowlabs.cardkeeper.data.repository

import com.impactflowlabs.cardkeeper.data.model.SearchResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

private val searchMetadataJson = Json { ignoreUnknownKeys = true }

private fun parseSearchTags(tagsJson: String?): List<String> {
        val raw = tagsJson?.takeIf { it.isNotBlank() } ?: return emptyList()
        return runCatching { searchMetadataJson.decodeFromString<List<String>>(raw) }
                .getOrDefault(emptyList())
                .filter { it.isNotBlank() }
}

private fun formatSearchLastFour(value: String?): String {
        val normalized = value?.filterNot { it.isWhitespace() }.orEmpty()
        if (normalized.isEmpty()) return ""
        return if (normalized.length <= 4) "•".repeat(normalized.length)
        else "•••• ${normalized.takeLast(4)}"
}

class SearchRepository(
        private val financialRepository: FinancialRepository,
        private val identityRepository: IdentityRepository,
        private val passportRepository: PassportRepository,
        private val greenCardRepository: GreenCardRepository,
        private val aadharCardRepository: AadharCardRepository,
        private val rewardCardRepository: RewardCardRepository,
        private val giftCardRepository: GiftCardRepository,
        private val panCardRepository: PanCardRepository,
        private val customCardRepository: CustomCardRepository? = null,
        private val documentRecordRepository: DocumentRecordRepository? = null
) {
        fun search(query: String): Flow<List<SearchResult>> {
                val lowerQuery = query.lowercase().trim()

                // Check if user is searching by type
                val searchByType =
                        when {
                                lowerQuery.contains("green") && lowerQuery.contains("card") ->
                                        "greencard"
                                lowerQuery == "greencard" || lowerQuery == "gc" -> "greencard"
                                lowerQuery == "passport" || lowerQuery == "passports" -> "passport"
                                lowerQuery == "identity" ||
                                        lowerQuery == "id" ||
                                        lowerQuery == "document" ||
                                        lowerQuery == "documents" ||
                                        lowerQuery == "driver" ||
                                        lowerQuery == "license" ||
                                        lowerQuery == "dl" ||
                                        lowerQuery.contains("driver") &&
                                                lowerQuery.contains("license") -> "identity"
                                lowerQuery == "aadhar" ||
                                        lowerQuery == "aadhaar" ||
                                        lowerQuery == "adhaar" ||
                                        lowerQuery.contains("aadhar") ||
                                        lowerQuery.contains("आधार") -> "aadhar"
                                lowerQuery == "finance" ||
                                        lowerQuery == "financial" ||
                                        lowerQuery == "bank" ||
                                        lowerQuery == "credit" ||
                                        lowerQuery == "debit" ||
                                        lowerQuery == "atm" ||
                                        lowerQuery.contains("credit") &&
                                                lowerQuery.contains("card") ||
                                        lowerQuery.contains("debit") &&
                                                lowerQuery.contains("card") ||
                                        lowerQuery.contains("atm") && lowerQuery.contains("card") ->
                                        "finance"
                                lowerQuery == "rewards" ||
                                        lowerQuery == "reward" ||
                                        lowerQuery == "library" -> "rewards"
                                lowerQuery == "gift" ||
                                        lowerQuery == "giftcard" ||
                                        lowerQuery == "giftcards" -> "giftcard"
                                lowerQuery == "pan" ||
                                        lowerQuery == "pancard" ||
                                        lowerQuery.contains("pan") && lowerQuery.contains("card") -> "pancard"
                                lowerQuery == "custom" ||
                                        lowerQuery == "other" ||
                                        lowerQuery.contains("custom") -> "custom"
                                else -> null
                        }

                val financialSearch = financialRepository.searchAccounts(query)
                val identitySearch = identityRepository.searchDocuments(query)
                val passportSearch = passportRepository.searchPassports(query)
                val greenCardSearch = greenCardRepository.searchGreenCards(query)
                val aadharSearch = aadharCardRepository.searchAadharCards(query)
                val rewardSearch = rewardCardRepository.searchRewardCards(query)
                val giftCardSearch = giftCardRepository.searchGiftCards(query)
                val panCardSearch = panCardRepository.searchPanCards(query)
                val customCardSearch = customCardRepository?.searchCustomCards(query) ?: flowOf(emptyList())
                val dynamicDocsFlow = documentRecordRepository?.observeAll() ?: flowOf(emptyList())

                // Also get all items for type-based search
                val allFinancial = financialRepository.allAccounts
                val allIdentity = identityRepository.allDocuments
                val allPassports = passportRepository.allPassports
                val allGreenCards = greenCardRepository.allGreenCards
                val allAadharCards = aadharCardRepository.allAadharCards
                val allRewardCards = rewardCardRepository.getAllRewardCards()
                val allGiftCards = giftCardRepository.getAllGiftCards()
                val allPanCards = panCardRepository.allPanCards
                val allCustomCards = customCardRepository?.getAllCustomCards() ?: flowOf(emptyList())

                return combine(
                        financialSearch,
                        identitySearch,
                        passportSearch,
                        greenCardSearch,
                        aadharSearch,
                        rewardSearch,
                        giftCardSearch,
                        panCardSearch,
                        customCardSearch,
                        allFinancial,
                        allIdentity,
                        allPassports,
                        allGreenCards,
                        allAadharCards,
                        allRewardCards,
                        allGiftCards,
                        allPanCards,
                        allCustomCards,
                        dynamicDocsFlow
                ) { results ->
                        @Suppress("UNCHECKED_CAST")
                        val accounts =
                                results[0] as
                                        List<com.impactflowlabs.cardkeeper.data.entity.FinancialAccount>
                        @Suppress("UNCHECKED_CAST")
                        val identities =
                                results[1] as
                                        List<com.impactflowlabs.cardkeeper.data.entity.IdentityDocument>
                        @Suppress("UNCHECKED_CAST")
                        val passports =
                                results[2] as List<com.impactflowlabs.cardkeeper.data.entity.Passport>
                        @Suppress("UNCHECKED_CAST")
                        val greenCards =
                                results[3] as List<com.impactflowlabs.cardkeeper.data.entity.GreenCard>
                        @Suppress("UNCHECKED_CAST")
                        val aadharCards =
                                results[4] as List<com.impactflowlabs.cardkeeper.data.entity.AadharCard>
                        @Suppress("UNCHECKED_CAST")
                        val rewardCards =
                                results[5] as List<com.impactflowlabs.cardkeeper.data.entity.RewardCard>
                        @Suppress("UNCHECKED_CAST")
                        val giftCards =
                                results[6] as List<com.impactflowlabs.cardkeeper.data.entity.GiftCard>
                        @Suppress("UNCHECKED_CAST")
                        val panCards =
                                results[7] as List<com.impactflowlabs.cardkeeper.data.entity.PanCard>

                        @Suppress("UNCHECKED_CAST")
                        val customCards =
                                results[8] as List<com.impactflowlabs.cardkeeper.data.entity.CustomCard>
                        @Suppress("UNCHECKED_CAST")
                        val allAccounts =
                                results[9] as
                                        List<com.impactflowlabs.cardkeeper.data.entity.FinancialAccount>
                        @Suppress("UNCHECKED_CAST")
                        val allIdentities =
                                results[10] as
                                        List<com.impactflowlabs.cardkeeper.data.entity.IdentityDocument>
                        @Suppress("UNCHECKED_CAST")
                        val allPassportsList =
                                results[11] as List<com.impactflowlabs.cardkeeper.data.entity.Passport>
                        @Suppress("UNCHECKED_CAST")
                        val allGreenCardsList =
                                results[12] as List<com.impactflowlabs.cardkeeper.data.entity.GreenCard>
                        @Suppress("UNCHECKED_CAST")
                        val allAadharCardsList =
                                results[13] as List<com.impactflowlabs.cardkeeper.data.entity.AadharCard>
                        @Suppress("UNCHECKED_CAST")
                        val allRewardCardsList =
                                results[14] as List<com.impactflowlabs.cardkeeper.data.entity.RewardCard>
                        @Suppress("UNCHECKED_CAST")
                        val allGiftCardsList =
                                results[15] as List<com.impactflowlabs.cardkeeper.data.entity.GiftCard>
                        @Suppress("UNCHECKED_CAST")
                        val allPanCardsList =
                                results[16] as List<com.impactflowlabs.cardkeeper.data.entity.PanCard>
                        @Suppress("UNCHECKED_CAST")
                        val allCustomCardsList =
                                results[17] as List<com.impactflowlabs.cardkeeper.data.entity.CustomCard>
                        @Suppress("UNCHECKED_CAST")
                        val allDynamicDocs =
                                (results[18] as List<com.impactflowlabs.cardkeeper.data.model.DocumentRecord>)
                                        .filterNot { it.id.startsWith("legacy:") }

                        val searchResults = mutableListOf<SearchResult>()
                        val addedIds =
                                mutableSetOf<String>() // Track added items to avoid duplicates

                        // Helper to add financial account
                        fun addFinancialResult(
                                account: com.impactflowlabs.cardkeeper.data.entity.FinancialAccount
                        ) {
                                val key = "finance_${account.id}"
                                if (key !in addedIds) {
                                        addedIds.add(key)
                                        searchResults.add(
                                                SearchResult(
                                                        id = account.id,
                                                        title = account.institutionName,
                                                        subtitle = listOfNotNull(
                                                                account.accountName.takeIf { it.isNotBlank() },
                                                                formatSearchLastFour(account.number).takeIf { it.isNotBlank() }
                                                        ).joinToString(" • "),
                                                        type = "Finance",
                                                        originalType = account.type.name,
                                                        logoUrl = account.logoImagePath
                                                                        ?: account.frontImagePath,
                                                        secondaryText = account.expiryDate?.takeIf { it.isNotBlank() }?.let { "EXP $it" },
                                                        expiryDate = account.expiryDate
                                                )
                                        )
                                }
                        }

                        // Helper to add identity document
                        fun addIdentityResult(
                                identity: com.impactflowlabs.cardkeeper.data.entity.IdentityDocument
                        ) {
                                val key = "identity_${identity.id}"
                                if (key !in addedIds) {
                                        addedIds.add(key)
                                        searchResults.add(
                                                SearchResult(
                                                        id = identity.id,
                                                        title = identity.type.name.split("_").joinToString(" ") { part ->
                                                                part.lowercase().replaceFirstChar { it.uppercase() }
                                                        },
                                                        subtitle = listOfNotNull(
                                                                identity.holderName.takeIf { it.isNotBlank() },
                                                                formatSearchLastFour(identity.docNumber).takeIf { it.isNotBlank() }
                                                        ).joinToString(" • ").ifBlank { identity.country },
                                                        type = "Identity",
                                                        originalType = identity.type.name,
                                                        logoUrl = identity.frontImagePath,
                                                        secondaryText = identity.expiryDate?.takeIf { it.isNotBlank() }?.let { "Expires: $it" },
                                                        expiryDate = identity.expiryDate
                                                )
                                        )
                                }
                        }

                        // Helper to add passport
                        fun addPassportResult(passport: com.impactflowlabs.cardkeeper.data.entity.Passport) {
                                val key = "passport_${passport.id}"
                                if (key !in addedIds) {
                                        addedIds.add(key)
                                        searchResults.add(
                                                SearchResult(
                                                        id = passport.id,
                                                        title = "Passport - ${passport.countryCode}",
                                                        subtitle = listOfNotNull(
                                                                listOfNotNull(passport.givenNames, passport.surname)
                                                                        .filter { it.isNotBlank() }
                                                                        .joinToString(" ")
                                                                        .takeIf { it.isNotBlank() },
                                                                formatSearchLastFour(passport.passportNumber).takeIf { it.isNotBlank() }
                                                        ).joinToString(" • "),
                                                        type = "Passport",
                                                        originalType = "PASSPORT",
                                                        logoUrl = passport.frontImagePath,
                                                        secondaryText = passport.dateOfExpiry?.takeIf { it.isNotBlank() }?.let { "Expires: $it" },
                                                        expiryDate = passport.dateOfExpiry
                                                )
                                        )
                                }
                        }

                        // Helper to add green card
                        fun addGreenCardResult(gc: com.impactflowlabs.cardkeeper.data.entity.GreenCard) {
                                val key = "greencard_${gc.id}"
                                if (key !in addedIds) {
                                        addedIds.add(key)
                                        searchResults.add(
                                                SearchResult(
                                                        id = gc.id,
                                                        title = "Green Card",
                                                        subtitle = listOfNotNull(
                                                                listOf(gc.givenName, gc.surname).filter { it.isNotBlank() }.joinToString(" ").takeIf { it.isNotBlank() },
                                                                formatSearchLastFour(gc.uscisNumber).takeIf { it.isNotBlank() }
                                                        ).joinToString(" • "),
                                                        type = "Green Card",
                                                        originalType = "GREEN_CARD",
                                                        logoUrl = gc.frontImagePath,
                                                        secondaryText = gc.expiryDate.takeIf { it.isNotBlank() }?.let { "Expires: $it" },
                                                        expiryDate = gc.expiryDate
                                                )
                                        )
                                }
                        }

                        // Helper to add aadhar card
                        fun addAadharResult(aadhar: com.impactflowlabs.cardkeeper.data.entity.AadharCard) {
                                val key = "aadhar_${aadhar.id}"
                                if (key !in addedIds) {
                                        addedIds.add(key)
                                        val maskedNumber = formatSearchLastFour(aadhar.uid?.takeIf { it.isNotBlank() } ?: aadhar.maskedAadhaarNumber)
                                        searchResults.add(
                                                SearchResult(
                                                        id = aadhar.id,
                                                        title = "Aadhaar Card",
                                                        subtitle = listOfNotNull(
                                                                aadhar.holderName.takeIf { it.isNotBlank() },
                                                                maskedNumber.takeIf { it.isNotBlank() }
                                                        ).joinToString(" • "),
                                                        type = "Aadhar",
                                                        originalType = "AADHAR",
                                                        logoUrl = aadhar.frontImagePath,
                                                        secondaryText = aadhar.dob.takeIf { it.isNotBlank() }?.let { "DOB: $it" }
                                                )
                                        )
                                }
                        }

                        // Helper to add gift card
                        fun addGiftCardResult(gc: com.impactflowlabs.cardkeeper.data.entity.GiftCard) {
                                val key = "gift_${gc.id}"
                                if (key !in addedIds) {
                                        addedIds.add(key)
                                        val maskedNumber = formatSearchLastFour(
                                                gc.qrCode?.takeIf { it.isNotBlank() } ?: gc.cardNumber
                                        )
                                        searchResults.add(
                                                SearchResult(
                                                        id = gc.id,
                                                        title = gc.providerName,
                                                        subtitle = if (maskedNumber.isNotBlank()) "Card $maskedNumber" else "Gift Card",
                                                        type = "Gift Card",
                                                        originalType = "GIFT_CARD",
                                                        logoUrl = gc.logoImagePath ?: gc.frontImagePath
                                                )
                                        )
                                }
                        }
                        // Helper to add reward card
                        fun addRewardResult(rewardCard: com.impactflowlabs.cardkeeper.data.entity.RewardCard) {
                                val key = "reward_${rewardCard.id}"
                                if (key !in addedIds) {
                                        addedIds.add(key)
                                        searchResults.add(
                                                SearchResult(
                                                        id = rewardCard.id,
                                                        title = rewardCard.name,
                                                        subtitle = formatSearchLastFour(rewardCard.barcode).ifBlank { "Rewards Card" },
                                                        type = "Rewards",
                                                        originalType = rewardCard.type.name,
                                                        logoUrl = rewardCard.logoImagePath ?: rewardCard.frontImagePath,
                                                        secondaryText = rewardCard.linkedPhoneNumber?.takeIf { it.isNotBlank() }?.let { "Phone: $it" }
                                                )
                                        )
                                }
                        }

                        // Helper to add Pan Card
                        fun addPanCardResult(panCard: com.impactflowlabs.cardkeeper.data.entity.PanCard) {
                                val key = "pancard_${panCard.id}"
                                if (key !in addedIds) {
                                        addedIds.add(key)
                                        searchResults.add(
                                                SearchResult(
                                                        id = panCard.id,
                                                        title = "PAN Card",
                                                        subtitle = listOfNotNull(
                                                                panCard.holderName.takeIf { it.isNotBlank() }?.uppercase(),
                                                                formatSearchLastFour(panCard.panNumber).takeIf { it.isNotBlank() }
                                                        ).joinToString(" • "),
                                                        type = "PAN Card",
                                                        originalType = "PAN_CARD",
                                                        logoUrl = panCard.frontImagePath,
                                                        secondaryText = panCard.dob?.takeIf { it.isNotBlank() }?.let { "DOB: $it" }
                                                )
                                        )
                                }
                        }

                        // Helper to add a custom card
                        fun addCustomCardResult(card: com.impactflowlabs.cardkeeper.data.entity.CustomCard) {
                                val key = "custom_${card.id}"
                                if (key !in addedIds) {
                                        addedIds.add(key)
                                        searchResults.add(
                                                SearchResult(
                                                        id = card.id,
                                                        title = card.title,
                                                        subtitle = listOfNotNull(
                                                                card.category.takeIf { it.isNotBlank() },
                                                                formatSearchLastFour(card.cardNumber).takeIf { it.isNotBlank() }
                                                        ).joinToString(" • "),
                                                        type = "Custom",
                                                        originalType = "CUSTOM_CARD",
                                                        logoUrl = card.logoImagePath ?: card.frontImagePath,
                                                        secondaryText = card.expiryDate?.takeIf { it.isNotBlank() }?.let { "Expires: $it" },
                                                        expiryDate = card.expiryDate
                                                )
                                        )
                                }
                        }

                        // Helper to add a dynamic DocumentRecord (metadata-only match over title/type/folder/decoded tags; never inspects sensitive field values)
                        fun addDynamicDocumentResult(
                                record: com.impactflowlabs.cardkeeper.data.model.DocumentRecord
                        ) {
                                val key = "doc_${record.id}"
                                if (key !in addedIds) {
                                        addedIds.add(key)
                                        val typeSlug = record.qualifiedTypeId.substringAfter(':')
                                        val typeLabel = typeSlug.split('_')
                                                .filter { it.isNotBlank() }
                                                .joinToString(" ") { part -> part.replaceFirstChar { it.uppercase() } }
                                                .ifBlank { "Document" }
                                        val categoryLabel = record.category.replaceFirstChar { it.uppercase() }
                                        searchResults.add(
                                                SearchResult(
                                                        id = record.id.hashCode(),
                                                        title = record.displayTitle,
                                                        subtitle = listOfNotNull(
                                                                typeLabel,
                                                                record.folderName?.takeIf { it.isNotBlank() }
                                                        ).joinToString(" • "),
                                                        type = categoryLabel,
                                                        originalType = typeSlug.uppercase(),
                                                        logoUrl = record.frontImageRef,
                                                        recordId = record.id,
                                                        category = record.category
                                                )
                                        )
                                }
                        }

                        fun matchesDynamicQuery(
                                record: com.impactflowlabs.cardkeeper.data.model.DocumentRecord
                        ): Boolean {
                                if (lowerQuery.isBlank()) return false
                                return record.displayTitle.lowercase().contains(lowerQuery) ||
                                        record.qualifiedTypeId.lowercase().contains(lowerQuery) ||
                                        record.category.lowercase().contains(lowerQuery) ||
                                        record.packId.lowercase().contains(lowerQuery) ||
                                        record.folderName?.lowercase()?.contains(lowerQuery) == true ||
                                        parseSearchTags(record.tagsJson).any { it.lowercase().contains(lowerQuery) }
                        }

                        // If searching by type, return all items of that type
                        when (searchByType) {
                                "greencard" -> allGreenCardsList.forEach { addGreenCardResult(it) }
                                "passport" -> allPassportsList.forEach { addPassportResult(it) }
                                "identity" -> {
                                        allIdentities.forEach { addIdentityResult(it) }
                                        allDynamicDocs.filter { it.category == "identity" || matchesDynamicQuery(it) }
                                                .forEach { addDynamicDocumentResult(it) }
                                }
                                "aadhar" -> allAadharCardsList.forEach { addAadharResult(it) }
                                "finance" -> {
                                        allAccounts
                                                .filter {
                                                        it.type !=
                                                                com.impactflowlabs.cardkeeper.data.entity
                                                                        .AccountType.REWARDS_CARD &&
                                                                it.type !=
                                                                        com.impactflowlabs.cardkeeper.data
                                                                                .entity.AccountType
                                                                                .LIBRARY_CARD
                                                }
                                                .forEach { addFinancialResult(it) }
                                        allDynamicDocs.filter { it.category == "finance" || matchesDynamicQuery(it) }
                                                .forEach { addDynamicDocumentResult(it) }
                                }
                                "rewards" -> {
                                        allRewardCardsList.forEach { addRewardResult(it) }
                                        allDynamicDocs.filter { it.category == "rewards" || matchesDynamicQuery(it) }
                                                .forEach { addDynamicDocumentResult(it) }
                                }
                                "giftcard" -> allGiftCardsList.forEach { addGiftCardResult(it) }
                                "pancard" -> allPanCardsList.forEach { addPanCardResult(it) }
                                "custom" -> allCustomCardsList.forEach { addCustomCardResult(it) }
                                else -> {
                                        // Regular field-based search
                                        accounts.forEach { addFinancialResult(it) }
                                        identities.forEach { addIdentityResult(it) }
                                        passports.forEach { addPassportResult(it) }
                                        greenCards.forEach { addGreenCardResult(it) }
                                        aadharCards.forEach { addAadharResult(it) }
                                        rewardCards.forEach { addRewardResult(it) }
                                        giftCards.forEach { addGiftCardResult(it) }
                                        panCards.forEach { addPanCardResult(it) }
                                        customCards.forEach { addCustomCardResult(it) }
                                        allDynamicDocs.filter(::matchesDynamicQuery)
                                                .forEach { addDynamicDocumentResult(it) }
                                }
                        }

                        searchResults.sortedBy { it.title }
                }
        }
}
