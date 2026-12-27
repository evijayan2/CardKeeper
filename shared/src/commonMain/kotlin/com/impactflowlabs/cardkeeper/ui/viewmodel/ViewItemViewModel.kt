package com.impactflowlabs.cardkeeper.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.impactflowlabs.cardkeeper.data.entity.AadharCard
import com.impactflowlabs.cardkeeper.data.entity.CustomCard
import com.impactflowlabs.cardkeeper.data.entity.FinancialAccount
import com.impactflowlabs.cardkeeper.data.entity.GiftCard
import com.impactflowlabs.cardkeeper.data.entity.GreenCard
import com.impactflowlabs.cardkeeper.data.entity.IdentityDocument
import com.impactflowlabs.cardkeeper.data.entity.PanCard
import com.impactflowlabs.cardkeeper.data.entity.Passport
import com.impactflowlabs.cardkeeper.data.entity.RewardCard
import com.impactflowlabs.cardkeeper.data.repository.AadharCardRepository
import com.impactflowlabs.cardkeeper.data.repository.CustomCardRepository
import com.impactflowlabs.cardkeeper.data.repository.FinancialRepository
import com.impactflowlabs.cardkeeper.data.repository.GiftCardRepository
import com.impactflowlabs.cardkeeper.data.repository.GreenCardRepository
import com.impactflowlabs.cardkeeper.data.repository.IdentityRepository
import com.impactflowlabs.cardkeeper.data.repository.PanCardRepository
import com.impactflowlabs.cardkeeper.data.repository.PassportRepository
import com.impactflowlabs.cardkeeper.data.repository.RewardCardRepository
import com.impactflowlabs.cardkeeper.data.repository.OrganizationRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class ViewItemViewModel(
    private val financialRepository: FinancialRepository,
    private val giftCardRepository: GiftCardRepository,
    private val identityRepository: IdentityRepository,
    private val passportRepository: PassportRepository,
    private val greenCardRepository: GreenCardRepository,
    private val aadharCardRepository: AadharCardRepository,
    private val panCardRepository: PanCardRepository,
    private val rewardCardRepository: RewardCardRepository,
    private val insuranceCardRepository: com.impactflowlabs.cardkeeper.data.repository.InsuranceCardRepository,
    private val organizationRepository: OrganizationRepository,
    private val customCardRepository: CustomCardRepository? = null,
    private val writeMutex: Mutex = Mutex()
) : ViewModel() {

    private val _selectedAccount = MutableStateFlow<FinancialAccount?>(null)
    val selectedAccount: StateFlow<FinancialAccount?> = _selectedAccount.asStateFlow()

    private val _selectedGiftCard = MutableStateFlow<GiftCard?>(null)
    val selectedGiftCard: StateFlow<GiftCard?> = _selectedGiftCard.asStateFlow()

    private val _selectedIdentityDocument = MutableStateFlow<IdentityDocument?>(null)
    val selectedIdentityDocument: StateFlow<IdentityDocument?> = _selectedIdentityDocument.asStateFlow()

    private val _selectedPassport = MutableStateFlow<Passport?>(null)
    val selectedPassport: StateFlow<Passport?> = _selectedPassport.asStateFlow()

    private val _selectedGreenCard = MutableStateFlow<GreenCard?>(null)
    val selectedGreenCard: StateFlow<GreenCard?> = _selectedGreenCard.asStateFlow()

    private val _selectedAadharCard = MutableStateFlow<AadharCard?>(null)
    val selectedAadharCard: StateFlow<AadharCard?> = _selectedAadharCard.asStateFlow()

    private val _selectedPanCard = MutableStateFlow<PanCard?>(null)
    val selectedPanCard: StateFlow<PanCard?> = _selectedPanCard.asStateFlow()

    private val _selectedRewardCard = MutableStateFlow<RewardCard?>(null)
    val selectedRewardCard: StateFlow<RewardCard?> = _selectedRewardCard.asStateFlow()

    private val _selectedInsuranceCard = MutableStateFlow<com.impactflowlabs.cardkeeper.data.entity.InsuranceCard?>(null)
    val selectedInsuranceCard: StateFlow<com.impactflowlabs.cardkeeper.data.entity.InsuranceCard?> = _selectedInsuranceCard.asStateFlow()

    private val _selectedCustomCard = MutableStateFlow<CustomCard?>(null)
    val selectedCustomCard: StateFlow<CustomCard?> = _selectedCustomCard.asStateFlow()

    private val _fullScreenImage = MutableStateFlow<String?>(null)
    val fullScreenImage: StateFlow<String?> = _fullScreenImage.asStateFlow()

    private val _fullScreenImagePaths = MutableStateFlow<List<String>>(emptyList())
    val fullScreenImagePaths: StateFlow<List<String>> = _fullScreenImagePaths.asStateFlow()

    private val _qrCodeBitmap = MutableStateFlow<Any?>(null) // Any? to avoid Android dependency in KMP if strictly shared, but for now we assume shared logic
    val qrCodeBitmap: StateFlow<Any?> = _qrCodeBitmap.asStateFlow()

    fun loadAccount(id: Int) {
        viewModelScope.launch { _selectedAccount.value = financialRepository.getAccountById(id) }
    }

    fun setFullScreenImage(path: String?) {
        _fullScreenImage.value = path
        if (path == null) {
            _fullScreenImagePaths.value = emptyList()
        } else if (path.startsWith("QR:") || path.startsWith("BARCODE:")) {
            _fullScreenImagePaths.value = emptyList()
        } else {
            _fullScreenImagePaths.value = listOf(path)
        }
    }

    fun setFullScreenImage(path: String?, imagePaths: List<String>) {
        val filteredPaths = imagePaths
            .mapNotNull { it.takeIf { candidate -> candidate.isNotBlank() } }
            .distinct()
        val selectedPath = path?.takeIf { it.isNotBlank() && it in filteredPaths }
        _fullScreenImagePaths.value = filteredPaths
        _fullScreenImage.value = selectedPath
    }

    fun deleteAccount(account: FinancialAccount) {
        viewModelScope.launch {
            writeMutex.withLock {
                financialRepository.deleteAccount(account)
                organizationRepository.deleteAssignment("financial", account.id)
            }
        }
    }

    fun loadGiftCard(id: Int) {
        viewModelScope.launch { 
            val card = giftCardRepository.getGiftCardById(id)
            _selectedGiftCard.value = card
            
            // If card has QR data, generate bitmap
            card?.qrCode?.let { qrData ->
                 // In a real KMP architecture, we'd use a platform-specific generator.
                 // For this hybrid setup, we'll expose the data and let the UI helper do it properly 
                 // OR we move the generator to a shared utility if possible.
                 // Given constraints: We will keep generation in UI *ViewModel* but running on IO dispatcher if we had image libs here.
                 // HOWEVER, `shared` module likely doesn't have Android Bitmap. 
                 // We will stick to state exposure and let the UI COMPONENT handle the heavy lifting via a LaunchedEffect + State,
                 // OR better: we keep the VM pure and just expose the data. 
            }
        }
    }

    fun deleteGiftCard(giftCard: GiftCard) {
        viewModelScope.launch {
            writeMutex.withLock {
                giftCardRepository.deleteGiftCard(giftCard)
                organizationRepository.deleteAssignment("giftcard", giftCard.id)
            }
        }
    }

    fun loadIdentityDocument(id: Int) {
        viewModelScope.launch { _selectedIdentityDocument.value = identityRepository.getDocumentById(id) }
    }

    fun deleteIdentityDocument(document: IdentityDocument) {
        viewModelScope.launch {
            writeMutex.withLock {
                identityRepository.deleteDocument(document)
                organizationRepository.deleteAssignment("identity", document.id)
            }
        }
    }

    fun loadPassport(id: Int) {
        viewModelScope.launch { _selectedPassport.value = passportRepository.getPassport(id).firstOrNull() }
    }

    fun deletePassport(passport: Passport) {
        viewModelScope.launch {
            writeMutex.withLock {
                passportRepository.delete(passport)
                organizationRepository.deleteAssignment("passport", passport.id)
            }
        }
    }

    fun loadGreenCard(id: Int) {
        viewModelScope.launch { _selectedGreenCard.value = greenCardRepository.getGreenCard(id).firstOrNull() }
    }

    fun deleteGreenCard(greenCard: GreenCard) {
        viewModelScope.launch {
            writeMutex.withLock {
                greenCardRepository.delete(greenCard)
                organizationRepository.deleteAssignment("greencard", greenCard.id)
            }
        }
    }

    fun loadAadharCard(id: Int) {
        viewModelScope.launch { _selectedAadharCard.value = aadharCardRepository.getAadharCard(id).firstOrNull() }
    }

    fun deleteAadharCard(aadharCard: AadharCard) {
        viewModelScope.launch {
            writeMutex.withLock {
                aadharCardRepository.delete(aadharCard)
                organizationRepository.deleteAssignment("aadhar", aadharCard.id)
            }
        }
    }

    fun loadPanCard(id: Int) {
        viewModelScope.launch { _selectedPanCard.value = panCardRepository.getPanCard(id).firstOrNull() }
    }

    fun deletePanCard(panCard: PanCard) {
        viewModelScope.launch {
            writeMutex.withLock {
                panCardRepository.delete(panCard)
                organizationRepository.deleteAssignment("pancard", panCard.id)
            }
        }
    }

    fun loadRewardCard(id: Int) {
        viewModelScope.launch { _selectedRewardCard.value = rewardCardRepository.getRewardCardById(id) }
    }

    fun deleteRewardCard(rewardCard: RewardCard) {
        viewModelScope.launch {
            writeMutex.withLock {
                rewardCardRepository.deleteRewardCard(rewardCard)
                organizationRepository.deleteAssignment("rewards", rewardCard.id)
            }
        }
    }

    fun loadInsuranceCard(id: Int) {
        viewModelScope.launch { 
            _selectedInsuranceCard.value = insuranceCardRepository.getInsuranceCard(id).firstOrNull() 
        }
    }

    fun deleteInsuranceCard(insuranceCard: com.impactflowlabs.cardkeeper.data.entity.InsuranceCard) {
        viewModelScope.launch {
            writeMutex.withLock {
                insuranceCardRepository.delete(insuranceCard)
                organizationRepository.deleteAssignment("insurance", insuranceCard.id)
            }
        }
    }

    fun loadCustomCard(id: Int) {
        viewModelScope.launch {
            _selectedCustomCard.value = customCardRepository?.getCustomCardById(id)
        }
    }

    fun deleteCustomCard(customCard: CustomCard) {
        viewModelScope.launch {
            writeMutex.withLock {
                customCardRepository?.deleteCustomCard(customCard)
                organizationRepository.deleteAssignment("customcard", customCard.id)
            }
        }
    }
}
