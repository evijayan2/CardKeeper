package com.impactflowlabs.cardkeeper.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.impactflowlabs.cardkeeper.data.entity.AadharCard
import com.impactflowlabs.cardkeeper.data.entity.AccountType
import com.impactflowlabs.cardkeeper.data.entity.BankAccountSubType
import com.impactflowlabs.cardkeeper.data.entity.DocumentType
import com.impactflowlabs.cardkeeper.data.entity.FinancialAccount
import com.impactflowlabs.cardkeeper.data.entity.GiftCard
import com.impactflowlabs.cardkeeper.data.entity.GreenCard
import com.impactflowlabs.cardkeeper.data.entity.IdentityDocument
import com.impactflowlabs.cardkeeper.data.entity.PanCard
import com.impactflowlabs.cardkeeper.data.entity.RewardCard
import com.impactflowlabs.cardkeeper.data.model.OrganizationAssignment
import com.impactflowlabs.cardkeeper.data.repository.AadharCardRepository
import com.impactflowlabs.cardkeeper.data.repository.FinancialRepository
import com.impactflowlabs.cardkeeper.data.repository.GiftCardRepository
import com.impactflowlabs.cardkeeper.data.repository.GreenCardRepository
import com.impactflowlabs.cardkeeper.data.repository.IdentityRepository
import com.impactflowlabs.cardkeeper.data.repository.OrganizationRepository
import com.impactflowlabs.cardkeeper.data.repository.PanCardRepository
import com.impactflowlabs.cardkeeper.data.repository.RewardCardRepository
import com.impactflowlabs.cardkeeper.monetization.FeatureGate
import com.impactflowlabs.cardkeeper.monetization.ProTrigger
import com.impactflowlabs.cardkeeper.monetization.SaveOutcome
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class AddItemViewModel(
        private val financialRepository: FinancialRepository,
        private val identityRepository: IdentityRepository,
        private val passportRepository: com.impactflowlabs.cardkeeper.data.repository.PassportRepository,
        private val greenCardRepository: GreenCardRepository,
        private val aadharCardRepository: AadharCardRepository,

        private val giftCardRepository: GiftCardRepository,
        private val panCardRepository: PanCardRepository,
        private val rewardCardRepository: RewardCardRepository,
        private val insuranceCardRepository: com.impactflowlabs.cardkeeper.data.repository.InsuranceCardRepository,
        private val customCardRepository: com.impactflowlabs.cardkeeper.data.repository.CustomCardRepository,
        private val expirationScheduler: com.impactflowlabs.cardkeeper.domain.ExpirationScheduler,
        private val organizationRepository: OrganizationRepository,
        private val documentRecordRepository: com.impactflowlabs.cardkeeper.data.repository.DocumentRecordRepository? = null,
        private val writeMutex: Mutex = Mutex(),
        private val featureGate: FeatureGate = FeatureGate.AllowAll
) : ViewModel() {

        private val _proRequiredEvents = MutableSharedFlow<ProTrigger>(extraBufferCapacity = 1)

        /** Emits [ProTrigger.CARD_LIMIT] when a legacy id-based add is blocked (KARDS-304). */
        val proRequiredEvents: SharedFlow<ProTrigger> = _proRequiredEvents.asSharedFlow()

        private fun notifyProRequired() {
                _proRequiredEvents.tryEmit(ProTrigger.CARD_LIMIT)
        }

        private fun nowEpochMs(): Long = kotlinx.datetime.Clock.System.now().toEpochMilliseconds()

        private fun deleteSyncedRecord(kind: String, id: Int) {
                documentRecordRepository?.deleteById(
                        com.impactflowlabs.cardkeeper.data.mapper.LegacyRecordRouteResolver.recordId(kind, id)
                )
        }

        suspend fun getOrganization(itemType: String, itemId: Int): OrganizationAssignment? =
                organizationRepository.getAssignment(itemType, itemId)

        suspend fun saveOrganization(itemType: String, itemId: Int, folderName: String?, tags: List<String>) {
                organizationRepository.setAssignment(itemType, itemId, folderName, tags)
        }

        private fun scheduleExpirationCheck() {
                expirationScheduler.scheduleExpirationCheck()
        }

        fun saveFinancialAccount(
                id: Int = 0,
                type: AccountType,
                institution: String,
                name: String,
                holder: String,
                number: String,
                routing: String,
                ifsc: String,
                swift: String = "",
                expiryDate: String?,
                cvv: String?,
                pin: String?,
                notes: String?,
                contact: String?,
                cardNetwork: String?,
                frontImagePath: String?,
                backImagePath: String?,
                barcode: String? = null,
                barcodeFormat: Int? = null,
                linkedPhoneNumber: String? = null,
                logoImagePath: String? = null,
                // New bank account fields
                accountSubType: BankAccountSubType? = null,
                wireNumber: String? = null,
                branchAddress: String? = null,
                branchContactNumber: String? = null,
                bankWebUrl: String? = null,
                bankBrandColor: Long? = null,
                holderAddress: String? = null
        ) = viewModelScope.launch {
                        val account =
                                FinancialAccount(
                                        id = id,
                                        type = type,
                                        institutionName = institution,
                                        accountName = name,
                                        holderName = holder,
                                        number = number,
                                        routingNumber = routing.ifBlank { null },
                                        ifscCode = ifsc.ifBlank { null },
                                        swiftCode = swift.ifBlank { null },
                                        cvv = cvv?.ifBlank { null },
                                        cardPin = pin?.ifBlank { null },
                                        notes = notes?.ifBlank { null },
                                        lostCardContactNumber = contact?.ifBlank { null },
                                        expiryDate = expiryDate?.ifBlank { null },
                                        cardNetwork = cardNetwork?.ifBlank { null },
                                        frontImagePath = frontImagePath,
                                        backImagePath = backImagePath,
                                        barcode = barcode?.ifBlank { null },
                                        barcodeFormat = barcodeFormat,
                                        linkedPhoneNumber = linkedPhoneNumber?.ifBlank { null },
                                        logoImagePath = logoImagePath,
                                        // New bank account fields
                                        accountSubType = accountSubType,
                                        wireNumber = wireNumber?.ifBlank { null },
                                        branchAddress = branchAddress?.ifBlank { null },
                                        branchContactNumber = branchContactNumber?.ifBlank { null },
                                        bankWebUrl = bankWebUrl?.ifBlank { null },
                                        bankBrandColor = bankBrandColor,
                                        holderAddress = holderAddress?.ifBlank { null }
                                )
                        writeMutex.withLock {
                                if (id <= 0 && !featureGate.canAddCard()) {
                                        notifyProRequired()
                                        return@launch
                                }
                                val saved = if (id > 0) {
                                        financialRepository.updateAccount(account)
                                        account
                                } else {
                                        val insertedId = financialRepository.insertAccount(account)
                                        account.copy(id = insertedId)
                                }
                                documentRecordRepository?.upsert(
                                        com.impactflowlabs.cardkeeper.data.mapper.LegacyDocumentRecordConverter
                                                .fromFinancialAccount(saved, nowEpochMs())
                                )
                        }
                        scheduleExpirationCheck()
                }

        suspend fun saveFinancialAccount(account: FinancialAccount, folderName: String? = null, tags: List<String> = emptyList()): SaveOutcome {
                        writeMutex.withLock {
                                if (account.id <= 0 && !featureGate.canAddCard()) {
                                        return SaveOutcome.PRO_REQUIRED
                                }
                                val saved = if (account.id > 0) {
                                        financialRepository.updateAccount(account)
                                        saveOrganization("financial", account.id, folderName, tags)
                                        account
                                } else {
                                        val insertedId = financialRepository.insertAccount(account)
                                        saveOrganization("financial", insertedId, folderName, tags)
                                        account.copy(id = insertedId)
                                }
                                documentRecordRepository?.upsert(
                                        com.impactflowlabs.cardkeeper.data.mapper.LegacyDocumentRecordConverter
                                                .fromFinancialAccount(saved, nowEpochMs())
                                )
                        }
                        scheduleExpirationCheck()
                        return SaveOutcome.SAVED
                }

        suspend fun getFinancialAccount(id: Int) = financialRepository.getAccountById(id)

        suspend fun getIdentityDocument(id: Int) = identityRepository.getDocumentById(id)

        suspend fun getPassport(id: Int) = passportRepository.getPassport(id)

        suspend fun getGreenCard(id: Int) = greenCardRepository.getGreenCard(id)

        suspend fun getAadharCard(id: Int) = aadharCardRepository.getAadharCard(id)

        suspend fun getGiftCard(id: Int) = giftCardRepository.getGiftCardById(id)

        fun saveIdentityDocument(
                id: Int = 0,
                type: DocumentType,
                country: String,
                docNumber: String,
                holder: String,
                expiryDate: String?,
                frontImagePath: String?,
                backImagePath: String?,
                state: String?,
                address: String?,
                dob: String?,
                sex: String?,
                eyeColor: String?,
                height: String?,
                licenseClass: String?,
                restrictions: String?,
                endorsements: String?,
                issuingAuthority: String?
        ) = viewModelScope.launch {
                        val doc =
                                IdentityDocument(
                                        id = id,
                                        type = type,
                                        country = country,
                                        docNumber = docNumber,
                                        holderName = holder,
                                        expiryDate = expiryDate,
                                        issuingAuthority = issuingAuthority,
                                        frontImagePath = frontImagePath,
                                        backImagePath = backImagePath,
                                        state = state,
                                        address = address,
                                        dob = dob,
                                        sex = sex,
                                        eyeColor = eyeColor,
                                        height = height,
                                        licenseClass = licenseClass,
                                        restrictions = restrictions,
                                        endorsements = endorsements
                                )
                        writeMutex.withLock {
                                if (id <= 0 && !featureGate.canAddCard()) {
                                        notifyProRequired()
                                        return@launch
                                }
                                if (id > 0) {
                                        identityRepository.updateDocument(doc)
                                } else {
                                        identityRepository.insertDocument(doc)
                                }
                        }
                        scheduleExpirationCheck()
                }

        suspend fun saveIdentityDocument(document: IdentityDocument, folderName: String? = null, tags: List<String> = emptyList()): SaveOutcome {
                        writeMutex.withLock {
                                if (document.id <= 0 && !featureGate.canAddCard()) {
                                        return SaveOutcome.PRO_REQUIRED
                                }
                                val saved = if (document.id > 0) {
                                        identityRepository.updateDocument(document)
                                        saveOrganization("identity", document.id, folderName, tags)
                                        document
                                } else {
                                        val insertedId = identityRepository.insertDocument(document)
                                        saveOrganization("identity", insertedId, folderName, tags)
                                        document.copy(id = insertedId)
                                }
                                documentRecordRepository?.upsert(
                                        com.impactflowlabs.cardkeeper.data.mapper.LegacyDocumentRecordConverter
                                                .fromIdentityDocument(saved, nowEpochMs())
                                )
                        }
                        scheduleExpirationCheck()
                        return SaveOutcome.SAVED
                }

        suspend fun savePassport(passport: com.impactflowlabs.cardkeeper.data.entity.Passport, folderName: String? = null, tags: List<String> = emptyList()): SaveOutcome {
                        writeMutex.withLock {
                                if (passport.id <= 0 && !featureGate.canAddCard()) {
                                        return SaveOutcome.PRO_REQUIRED
                                }
                                val saved = if (passport.id > 0) {
                                        passportRepository.update(passport)
                                        saveOrganization("passport", passport.id, folderName, tags)
                                        passport
                                } else {
                                        val insertedId = passportRepository.insert(passport)
                                        saveOrganization("passport", insertedId, folderName, tags)
                                        passport.copy(id = insertedId)
                                }
                                documentRecordRepository?.upsert(
                                        com.impactflowlabs.cardkeeper.data.mapper.LegacyDocumentRecordConverter
                                                .fromPassport(saved, nowEpochMs())
                                )
                        }
                        scheduleExpirationCheck()
                        return SaveOutcome.SAVED
                }

        fun deleteIdentityDocument(document: IdentityDocument) {
                viewModelScope.launch {
                    writeMutex.withLock {
                        identityRepository.deleteDocument(document)
                        organizationRepository.deleteAssignment("identity", document.id)
                        deleteSyncedRecord(com.impactflowlabs.cardkeeper.data.mapper.LegacyRecordRouteResolver.KIND_IDENTITY, document.id)
                    }
                    scheduleExpirationCheck()
                }
        }

        fun deletePassport(passport: com.impactflowlabs.cardkeeper.data.entity.Passport) {
                viewModelScope.launch {
                    writeMutex.withLock {
                        passportRepository.delete(passport)
                        organizationRepository.deleteAssignment("passport", passport.id)
                        deleteSyncedRecord(com.impactflowlabs.cardkeeper.data.mapper.LegacyRecordRouteResolver.KIND_PASSPORT, passport.id)
                    }
                    scheduleExpirationCheck()
                }
        }

        suspend fun saveGreenCard(greenCard: GreenCard, folderName: String? = null, tags: List<String> = emptyList()): SaveOutcome {
                        writeMutex.withLock {
                                if (greenCard.id <= 0 && !featureGate.canAddCard()) {
                                        return SaveOutcome.PRO_REQUIRED
                                }
                                val saved = if (greenCard.id > 0) {
                                        greenCardRepository.update(greenCard)
                                        saveOrganization("greencard", greenCard.id, folderName, tags)
                                        greenCard
                                } else {
                                        val insertedId = greenCardRepository.insert(greenCard)
                                        saveOrganization("greencard", insertedId, folderName, tags)
                                        greenCard.copy(id = insertedId)
                                }
                                documentRecordRepository?.upsert(
                                        com.impactflowlabs.cardkeeper.data.mapper.LegacyDocumentRecordConverter
                                                .fromGreenCard(saved, nowEpochMs())
                                )
                        }
                        scheduleExpirationCheck()
                        return SaveOutcome.SAVED
                }

        fun deleteGreenCard(greenCard: GreenCard) {
                viewModelScope.launch {
                    writeMutex.withLock {
                        greenCardRepository.delete(greenCard)
                        organizationRepository.deleteAssignment("greencard", greenCard.id)
                        deleteSyncedRecord(com.impactflowlabs.cardkeeper.data.mapper.LegacyRecordRouteResolver.KIND_GREEN_CARD, greenCard.id)
                    }
                    scheduleExpirationCheck()
                }
        }

        suspend fun saveAadharCard(aadharCard: AadharCard, folderName: String? = null, tags: List<String> = emptyList()): SaveOutcome {
                        writeMutex.withLock {
                                if (aadharCard.id <= 0 && !featureGate.canAddCard()) {
                                        return SaveOutcome.PRO_REQUIRED
                                }
                                val saved = if (aadharCard.id > 0) {
                                        aadharCardRepository.update(aadharCard)
                                        saveOrganization("aadhar", aadharCard.id, folderName, tags)
                                        aadharCard
                                } else {
                                        val insertedId = aadharCardRepository.insert(aadharCard)
                                        saveOrganization("aadhar", insertedId, folderName, tags)
                                        aadharCard.copy(id = insertedId)
                                }
                                documentRecordRepository?.upsert(
                                        com.impactflowlabs.cardkeeper.data.mapper.LegacyDocumentRecordConverter
                                                .fromAadharCard(saved, nowEpochMs())
                                )
                        }
                        scheduleExpirationCheck()
                        return SaveOutcome.SAVED
                }

        fun deleteAadharCard(aadharCard: AadharCard) {
                viewModelScope.launch {
                    writeMutex.withLock {
                        aadharCardRepository.delete(aadharCard)
                        organizationRepository.deleteAssignment("aadhar", aadharCard.id)
                        deleteSyncedRecord(com.impactflowlabs.cardkeeper.data.mapper.LegacyRecordRouteResolver.KIND_AADHAAR, aadharCard.id)
                    }
                    scheduleExpirationCheck()
                }
        }

        suspend fun saveGiftCard(giftCard: GiftCard, folderName: String? = null, tags: List<String> = emptyList()): SaveOutcome {
                        writeMutex.withLock {
                                if (giftCard.id <= 0 && !featureGate.canAddCard()) {
                                        return SaveOutcome.PRO_REQUIRED
                                }
                                val saved = if (giftCard.id > 0) {
                                        giftCardRepository.updateGiftCard(giftCard)
                                        saveOrganization("giftcard", giftCard.id, folderName, tags)
                                        giftCard
                                } else {
                                        val insertedId = giftCardRepository.insertGiftCard(giftCard)
                                        saveOrganization("giftcard", insertedId, folderName, tags)
                                        giftCard.copy(id = insertedId)
                                }
                                documentRecordRepository?.upsert(
                                        com.impactflowlabs.cardkeeper.data.mapper.LegacyDocumentRecordConverter
                                                .fromGiftCard(saved, nowEpochMs())
                                )
                        }
                        scheduleExpirationCheck()
                        return SaveOutcome.SAVED
                }

        fun deleteGiftCard(giftCard: GiftCard) {
                viewModelScope.launch {
                    writeMutex.withLock {
                        giftCardRepository.deleteGiftCard(giftCard)
                        organizationRepository.deleteAssignment("giftcard", giftCard.id)
                        deleteSyncedRecord(com.impactflowlabs.cardkeeper.data.mapper.LegacyRecordRouteResolver.KIND_GIFT_CARD, giftCard.id)
                    }
                    scheduleExpirationCheck()
                }
        }

        suspend fun savePanCard(panCard: PanCard, folderName: String? = null, tags: List<String> = emptyList()): SaveOutcome {
                writeMutex.withLock {
                        if (panCard.id <= 0 && !featureGate.canAddCard()) {
                                return SaveOutcome.PRO_REQUIRED
                        }
                        val saved = if (panCard.id > 0) {
                                panCardRepository.update(panCard)
                                saveOrganization("pancard", panCard.id, folderName, tags)
                                panCard
                        } else {
                                val insertedId = panCardRepository.insert(panCard)
                                saveOrganization("pancard", insertedId, folderName, tags)
                                panCard.copy(id = insertedId)
                        }
                        documentRecordRepository?.upsert(
                                com.impactflowlabs.cardkeeper.data.mapper.LegacyDocumentRecordConverter
                                        .fromPanCard(saved, nowEpochMs())
                        )
                }
                scheduleExpirationCheck()
                return SaveOutcome.SAVED
        }

        fun deletePanCard(panCard: PanCard) {
                viewModelScope.launch {
                    writeMutex.withLock {
                        panCardRepository.delete(panCard)
                        organizationRepository.deleteAssignment("pancard", panCard.id)
                        deleteSyncedRecord(com.impactflowlabs.cardkeeper.data.mapper.LegacyRecordRouteResolver.KIND_PAN, panCard.id)
                    }
                    scheduleExpirationCheck()
                }
        }

        suspend fun saveRewardCard(rewardCard: RewardCard, folderName: String? = null, tags: List<String> = emptyList()): SaveOutcome {
                writeMutex.withLock {
                        if (rewardCard.id <= 0 && !featureGate.canAddCard()) {
                                return SaveOutcome.PRO_REQUIRED
                        }
                        val saved = if (rewardCard.id > 0) {
                                rewardCardRepository.updateRewardCard(rewardCard)
                                saveOrganization("rewards", rewardCard.id, folderName, tags)
                                rewardCard
                        } else {
                                val insertedId = rewardCardRepository.insertRewardCard(rewardCard)
                                saveOrganization("rewards", insertedId, folderName, tags)
                                rewardCard.copy(id = insertedId)
                        }
                        documentRecordRepository?.upsert(
                                com.impactflowlabs.cardkeeper.data.mapper.LegacyDocumentRecordConverter
                                        .fromRewardCard(saved, nowEpochMs())
                        )
                }
                scheduleExpirationCheck()
                return SaveOutcome.SAVED
        }

        suspend fun saveInsuranceCard(insuranceCard: com.impactflowlabs.cardkeeper.data.entity.InsuranceCard, folderName: String? = null, tags: List<String> = emptyList()): SaveOutcome {
                writeMutex.withLock {
                        if (insuranceCard.id <= 0 && !featureGate.canAddCard()) {
                                return SaveOutcome.PRO_REQUIRED
                        }
                        val saved = if (insuranceCard.id > 0) {
                                insuranceCardRepository.update(insuranceCard)
                                saveOrganization("insurance", insuranceCard.id, folderName, tags)
                                insuranceCard
                        } else {
                                val insertedId = insuranceCardRepository.insert(insuranceCard)
                                saveOrganization("insurance", insertedId, folderName, tags)
                                insuranceCard.copy(id = insertedId)
                        }
                        documentRecordRepository?.upsert(
                                com.impactflowlabs.cardkeeper.data.mapper.LegacyDocumentRecordConverter
                                        .fromInsuranceCard(saved, nowEpochMs())
                        )
                }
                scheduleExpirationCheck()
                return SaveOutcome.SAVED
        }

        fun deleteInsuranceCard(insuranceCard: com.impactflowlabs.cardkeeper.data.entity.InsuranceCard) {
                viewModelScope.launch {
                    writeMutex.withLock {
                        insuranceCardRepository.delete(insuranceCard)
                        organizationRepository.deleteAssignment("insurance", insuranceCard.id)
                        deleteSyncedRecord(com.impactflowlabs.cardkeeper.data.mapper.LegacyRecordRouteResolver.KIND_INSURANCE, insuranceCard.id)
                    }
                    scheduleExpirationCheck()
                }
        }

        suspend fun getCustomCard(id: Int) = customCardRepository.getCustomCardById(id)

        suspend fun saveCustomCard(customCard: com.impactflowlabs.cardkeeper.data.entity.CustomCard, folderName: String? = null, tags: List<String> = emptyList()): SaveOutcome {
                writeMutex.withLock {
                        if (customCard.id <= 0 && !featureGate.canAddCard()) {
                                return SaveOutcome.PRO_REQUIRED
                        }
                        val saved = if (customCard.id > 0) {
                                customCardRepository.updateCustomCard(customCard)
                                saveOrganization("customcard", customCard.id, folderName, tags)
                                customCard
                        } else {
                                val insertedId = customCardRepository.insertCustomCard(customCard)
                                saveOrganization("customcard", insertedId, folderName, tags)
                                customCard.copy(id = insertedId)
                        }
                        documentRecordRepository?.upsert(
                                com.impactflowlabs.cardkeeper.data.mapper.LegacyDocumentRecordConverter
                                        .fromCustomCard(saved, nowEpochMs())
                        )
                }
                scheduleExpirationCheck()
                return SaveOutcome.SAVED
        }

        fun deleteCustomCard(customCard: com.impactflowlabs.cardkeeper.data.entity.CustomCard) {
                viewModelScope.launch {
                        writeMutex.withLock {
                                customCardRepository.deleteCustomCard(customCard)
                                organizationRepository.deleteAssignment("customcard", customCard.id)
                                deleteSyncedRecord(com.impactflowlabs.cardkeeper.data.mapper.LegacyRecordRouteResolver.KIND_CUSTOM_CARD, customCard.id)
                        }
                        scheduleExpirationCheck()
                }
        }

        fun getItem(id: Int?, type: String?): kotlinx.coroutines.flow.Flow<Any?> =
                kotlinx.coroutines.flow.flow {
                        if (id == null || id == 0) {
                                emit(null)
                        } else {
                                if (type == "financial") {
                                        emit(financialRepository.getAccountById(id))
                                } else if (type == "rewards" || type == "REWARDS_CARD") {
                                        emit(rewardCardRepository.getRewardCardById(id))
                                } else if (type == "identity" || type == "DRIVER_LICENSE") {
                                        emit(identityRepository.getDocumentById(id))
                                } else if (type == "passport" || type == "PASSPORT") {
                                        emitAll(passportRepository.getPassport(id))
                                } else if (type == "greencard") {
                                        emitAll(greenCardRepository.getGreenCard(id))
                                } else if (type == "aadhar") {
                                        emitAll(aadharCardRepository.getAadharCard(id))
                                } else if (type == "giftcard") {
                                        emit(giftCardRepository.getGiftCardById(id))
                                } else if (type == "pancard") {
                                        emitAll(panCardRepository.getPanCard(id))
                                } else if (type == "insurance") {
                                        emitAll(insuranceCardRepository.getInsuranceCard(id))
                                } else if (type == "customcard") {
                                        emit(customCardRepository.getCustomCardById(id))
                                }
                        }
                }
}
