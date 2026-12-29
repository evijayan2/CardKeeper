package com.impactflowlabs.cardkeeper.ui.item.logic

import android.graphics.Bitmap
import com.impactflowlabs.cardkeeper.data.entity.AccountType
import com.impactflowlabs.cardkeeper.data.entity.DocumentType
import com.impactflowlabs.cardkeeper.scanning.DriverLicenseScanner
import com.impactflowlabs.cardkeeper.scanning.DynamicDocumentScanner
import com.impactflowlabs.cardkeeper.scanning.GreenCardScanner
import com.impactflowlabs.cardkeeper.scanning.IdentityScanner
import com.impactflowlabs.cardkeeper.scanning.PassportScanner
import com.impactflowlabs.cardkeeper.scanning.PaymentCardScanner
import com.impactflowlabs.cardkeeper.scanning.RewardsScanner
import com.impactflowlabs.cardkeeper.ui.item.forms.AadharCardFormState
import com.impactflowlabs.cardkeeper.ui.item.forms.CustomCardFormState
import com.impactflowlabs.cardkeeper.ui.item.forms.FinancialFormState
import com.impactflowlabs.cardkeeper.ui.item.forms.GiftCardFormState
import com.impactflowlabs.cardkeeper.ui.item.forms.GreenCardFormState
import com.impactflowlabs.cardkeeper.ui.item.forms.IdentityFormState
import com.impactflowlabs.cardkeeper.ui.item.forms.InsuranceCardFormState
import com.impactflowlabs.cardkeeper.ui.item.forms.PanCardFormState
import com.impactflowlabs.cardkeeper.ui.item.forms.PassportFormState
import com.impactflowlabs.cardkeeper.ui.item.forms.RewardsFormState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Handles the business logic of processing a scanned bitmap and updating the relevant form state.
 * This extracts logic from the UI layer (AddItemRoute).
 */
class ScanResultProcessor(
    private val paymentScanner: PaymentCardScanner,
    private val rewardsScanner: RewardsScanner,
    private val identityScanner: IdentityScanner,
    private val driverLicenseScanner: DriverLicenseScanner,
    private val passportScanner: PassportScanner,
    private val greenCardScanner: GreenCardScanner,
    private val dynamicScanner: DynamicDocumentScanner
) {

    suspend fun process(
        bitmap: Bitmap,
        path: String,
        category: Int,
        isBack: Boolean,
        financialState: FinancialFormState,
        rewardsState: RewardsFormState,
        identityState: IdentityFormState,
        passportState: PassportFormState,
        greenCardState: GreenCardFormState,
        aadharCardState: AadharCardFormState,
        giftCardState: GiftCardFormState,
        panCardState: PanCardFormState,
        insuranceState: InsuranceCardFormState,
        customCardState: CustomCardFormState
    ) {
        android.util.Log.d("ScanResultProcessor", "Processing Scan. Category: $category, isBack: $isBack")
        if (isBack) {
            processBackSide(
                bitmap, path, category,
                financialState, rewardsState, identityState, passportState, greenCardState, 
                aadharCardState, giftCardState, panCardState, insuranceState, customCardState
            )
        } else {
            processFrontSide(
                bitmap, path, category,
                financialState, rewardsState, identityState, passportState, greenCardState, 
                aadharCardState, giftCardState, panCardState, insuranceState, customCardState
            )
        }
    }

    private suspend fun processBackSide(
        bitmap: Bitmap,
        path: String,
        category: Int,
        financialState: FinancialFormState,
        rewardsState: RewardsFormState,
        identityState: IdentityFormState,
        passportState: PassportFormState,
        greenCardState: GreenCardFormState,
        aadharCardState: AadharCardFormState,
        giftCardState: GiftCardFormState,
        panCardState: PanCardFormState,
        insuranceState: InsuranceCardFormState,
        customCardState: CustomCardFormState
    ) {
        when (category) {
            0 -> {
                financialState.backPath = path
                financialState.hasBackImage = true
                val details = paymentScanner.scan(bitmap)
                applyCardDetails(financialState, details)
            }
            3 -> {
                rewardsState.backPath = path
                rewardsState.hasBackImage = true
                val res = rewardsScanner.scan(bitmap)
                    
                // Prioritize actual barcode for the barcode field, use OCR number as fallback if barcode is null or better
                val newBarcode = res.barcode ?: res.cardNumber
                if (newBarcode != null && (rewardsState.barcode.isEmpty() || newBarcode.length > rewardsState.barcode.length)) {
                    rewardsState.barcode = newBarcode
                }
                res.barcodeFormat?.let { rewardsState.barcodeFormat = it }
                res.shopName?.let { rewardsState.institution = it }
            }
            1 -> {
                identityState.backPath = path
                identityState.hasBackImage = true
                if (identityState.type == DocumentType.DRIVER_LICENSE) {
                    val details = driverLicenseScanner.scan(bitmap)
                    if (details.docNumber.isNotEmpty()) identityState.number = details.docNumber
                    if (details.name.isNotEmpty()) {
                        identityState.firstName = details.name.substringBefore(" ")
                        identityState.lastName = details.name.substringAfterLast(" ", "")
                    }
                    if (details.dob.isNotEmpty()) identityState.rawDob = details.dob.filter { it.isDigit() }
                    if (details.expiryDate.isNotEmpty()) identityState.rawExpiry = details.expiryDate.filter { it.isDigit() }
                    if (details.address.isNotEmpty()) identityState.address = details.address
                    
                    // Map additional fields
                    if (details.sex.isNotEmpty()) identityState.sex = details.sex
                    if (details.eyeColor.isNotEmpty()) identityState.eyeColor = details.eyeColor
                    if (details.height.isNotEmpty()) identityState.height = details.height
                    if (details.licenseClass.isNotEmpty()) identityState.licenseClass = details.licenseClass
                    if (details.restrictions.isNotEmpty()) identityState.restrictions = details.restrictions
                    if (details.endorsements.isNotEmpty()) identityState.endorsements = details.endorsements
                    if (details.state.isNotEmpty()) identityState.region = details.state
                    if (details.issuingAuthority.isNotEmpty()) identityState.issuingAuthority = details.issuingAuthority
                } else {
                    val details = identityScanner.scan(bitmap, true)
                    if (identityState.rawDob.isEmpty()) identityState.rawDob = details.dob.filter { it.isDigit() }
                    if (identityState.sex.isEmpty()) identityState.sex = details.sex
                }
            }
            2 -> {
                passportState.backPath = path
                passportState.hasBackImage = true
                val details = passportScanner.scanBack(bitmap)
                details.fatherName?.let { passportState.fatherName = it }
                details.motherName?.let { passportState.motherName = it }
                details.spouseName?.let { passportState.spouseName = it }
                details.address?.let { passportState.address = it }
                details.fileNumber?.let { passportState.fileNumber = it }
            }
            4 -> {
                greenCardState.backPath = path
                greenCardState.hasBackImage = true
                val details = greenCardScanner.scan(bitmap)
                if (details.isMrzData) {
                    if (details.firstName.isNotEmpty()) greenCardState.givenName = details.firstName
                    if (details.lastName.isNotEmpty()) greenCardState.surname = details.lastName
                    if (details.uscisNumber.isNotEmpty()) greenCardState.uscisNumber = details.uscisNumber
                    if (details.dob.isNotEmpty()) greenCardState.rawDob = details.dob.filter { it.isDigit() }
                    if (details.expiryDate.isNotEmpty()) greenCardState.rawExpiryDate = details.expiryDate.filter { it.isDigit() }
                    if (details.sex.isNotEmpty()) greenCardState.sex = details.sex
                    if (details.countryOfBirth.isNotEmpty()) greenCardState.countryOfBirth = details.countryOfBirth
                    if (details.category.isNotEmpty()) greenCardState.category = details.category
                }
            }
            5 -> {
                aadharCardState.backPath = path
                aadharCardState.hasBackImage = true
                val fields = dynamicScanner.scan(DynamicDocumentScanner.TYPE_AADHAAR, bitmap)
                val uid = fields["uid"].orEmpty()
                if (uid.isNotEmpty() && aadharCardState.uid.isEmpty()) {
                    aadharCardState.uid = uid
                }
                fields["address"]?.takeIf { it.isNotEmpty() && aadharCardState.address.isEmpty() }?.let {
                    aadharCardState.address = it
                }
                fields["pincode"]?.takeIf { it.isNotEmpty() && aadharCardState.pincode.isEmpty() }?.let {
                    aadharCardState.pincode = it
                }
            }
            6 -> {
                giftCardState.backPath = path
                giftCardState.hasBackImage = true
                val res = rewardsScanner.scan(bitmap)
                
                res.barcodeFormat?.let { giftCardState.barcodeFormat = it }
            }
            7 -> {
                panCardState.backPath = path
                panCardState.hasBackImage = true
            }
            8 -> {
                insuranceState.backPath = path
                insuranceState.hasBackImage = true
                android.util.Log.d("ScanResultProcessor", "Insurance Card Back Image saved.")
            }
            9 -> {
                customCardState.backPath = path
                customCardState.hasBackImage = true
            }
        }
    }

    private suspend fun processFrontSide(
        bitmap: Bitmap,
        path: String,
        category: Int,
        financialState: FinancialFormState,
        rewardsState: RewardsFormState,
        identityState: IdentityFormState,
        passportState: PassportFormState,
        greenCardState: GreenCardFormState,
        aadharCardState: AadharCardFormState,
        giftCardState: GiftCardFormState,
        panCardState: PanCardFormState,
        insuranceState: InsuranceCardFormState,
        customCardState: CustomCardFormState
    ) {
        when (category) {
            0 -> { // Financial Account
                financialState.frontPath = path
                financialState.hasFrontImage = true
                android.util.Log.d("ScanResultProcessor", "Processing Front Side. Category: $category, AccountType: ${financialState.type}")
                
                if (financialState.type == AccountType.BANK_ACCOUNT) {
                    val fields = dynamicScanner.scan(DynamicDocumentScanner.TYPE_CHEQUE, bitmap)
                    fields["account_number"]?.takeIf { it.isNotEmpty() }?.let { financialState.number = it }
                    fields["routing_number"]?.takeIf { it.isNotEmpty() }?.let { financialState.routing = it }
                    fields["bank_name"]?.takeIf { it.isNotEmpty() }?.let { financialState.institution = it }
                    fields["ifsc_code"]?.takeIf { it.isNotEmpty() }?.let { financialState.ifsc = it }
                    fields["holder_name"]?.takeIf { it.isNotEmpty() }?.let { financialState.holder = it }
                } else {
                    // Start a fresh session on front scans so stale fields from a prior card never bleed through.
                    paymentScanner.resetSession()
                    val details = paymentScanner.scan(bitmap)
                    applyCardDetails(financialState, details)
                }
            }
            3 -> {
                rewardsState.frontPath = path
                rewardsState.hasFrontImage = true
                val res = rewardsScanner.scan(bitmap)
                    
                val newBarcode = res.barcode ?: res.cardNumber
                if (newBarcode != null && (rewardsState.barcode.isEmpty() || newBarcode.length > rewardsState.barcode.length)) {
                    rewardsState.barcode = newBarcode
                }
                res.barcodeFormat?.let { rewardsState.barcodeFormat = it }
                res.shopName?.let { rewardsState.institution = it }
                if (rewardsState.logoPath == null) rewardsState.logoPath = path
            }
            1 -> {
                identityState.frontPath = path
                identityState.hasFrontImage = true
                val details = identityScanner.scan(bitmap, false)
                if (identityState.number.isEmpty()) identityState.number = details.docNumber
                if (identityState.firstName.isEmpty()) identityState.firstName = details.name.substringBefore(" ")
                if (identityState.lastName.isEmpty()) identityState.lastName = details.name.substringAfter(" ", "")
                if (identityState.rawDob.isEmpty()) identityState.rawDob = details.dob.filter { it.isDigit() }
            }
            2 -> {
                passportState.frontPath = path
                passportState.hasFrontImage = true
                val details = passportScanner.scanFront(bitmap)
                details.passportNumber?.let { passportState.passportNumber = it }
                details.surname?.let { passportState.surname = it }
                details.givenNames?.let { passportState.givenNames = it }
                details.dob?.let { passportState.rawDob = it.filter { c -> c.isDigit() } }
                details.sex?.let { passportState.sex = it }
                details.dateOfExpiry?.let { passportState.rawDateOfExpiry = it.filter { c -> c.isDigit() } }
                details.dateOfIssue?.let { passportState.rawDateOfIssue = it.filter { c -> c.isDigit() } }
                details.nationality?.let { passportState.nationality = it }
                details.placeOfBirth?.let { passportState.placeOfBirth = it }
                details.placeOfIssue?.let { passportState.placeOfIssue = it }
                details.authority?.let { passportState.authority = it }
                if (details.countryCode.isNotBlank()) passportState.countryCode = details.countryCode
            }
            4 -> {
                greenCardState.frontPath = path
                greenCardState.hasFrontImage = true
                val details = greenCardScanner.scan(bitmap)
                if (details.firstName.isNotEmpty()) greenCardState.givenName = details.firstName
                if (details.lastName.isNotEmpty()) greenCardState.surname = details.lastName
                if (details.uscisNumber.isNotEmpty()) greenCardState.uscisNumber = details.uscisNumber
                if (details.sex.isNotEmpty()) greenCardState.sex = details.sex
                if (details.countryOfBirth.isNotEmpty()) greenCardState.countryOfBirth = details.countryOfBirth
                if (details.category.isNotEmpty()) greenCardState.category = details.category
            }
            5 -> {
                aadharCardState.frontPath = path
                aadharCardState.hasFrontImage = true
                val fields = dynamicScanner.scan(DynamicDocumentScanner.TYPE_AADHAAR, bitmap)
                fields["uid"]?.takeIf { it.isNotEmpty() && aadharCardState.uid.isEmpty() }?.let {
                    aadharCardState.uid = it
                }
                fields["holder_name"]?.takeIf { it.isNotEmpty() && aadharCardState.holderName.isEmpty() }?.let {
                    aadharCardState.holderName = it
                }
                fields["dob"]?.takeIf { it.isNotEmpty() && aadharCardState.rawDob.isEmpty() }?.let {
                    aadharCardState.rawDob = it.filter { c -> c.isDigit() }
                }
                fields["sex"]?.takeIf { it.isNotEmpty() && aadharCardState.gender.isEmpty() }?.let {
                    aadharCardState.gender = it
                }
                fields["address"]?.takeIf { it.isNotEmpty() && aadharCardState.address.isEmpty() }?.let {
                    aadharCardState.address = it
                }
                fields["pincode"]?.takeIf { it.isNotEmpty() && aadharCardState.pincode.isEmpty() }?.let {
                    aadharCardState.pincode = it
                }
            }
            6 -> {
                giftCardState.frontPath = path
                giftCardState.hasFrontImage = true
                val res = rewardsScanner.scan(bitmap)
                
                res.barcode?.let { if (giftCardState.barcode.orEmpty().isEmpty() || it.length > giftCardState.barcode.orEmpty().length) giftCardState.barcode = it }
                res.cardNumber?.let { if (giftCardState.cardNumber.isEmpty() || it.length > giftCardState.cardNumber.length) giftCardState.cardNumber = it }
                res.barcodeFormat?.let { giftCardState.barcodeFormat = it }
                res.shopName?.let { if (giftCardState.providerName.isEmpty()) giftCardState.providerName = it }
            }
            7 -> {
                withContext(Dispatchers.Main.immediate) {
                    panCardState.frontPath = path
                    panCardState.hasFrontImage = true
                }
                val fields = dynamicScanner.scan(DynamicDocumentScanner.TYPE_PAN, bitmap)
                withContext(Dispatchers.Main.immediate) {
                    fields["pan_number"]?.takeIf { it.isNotEmpty() }?.let { panCardState.panNumber = it }
                    fields["holder_name"]?.takeIf { it.isNotEmpty() }?.let { panCardState.holderName = it }
                    fields["father_name"]?.takeIf { it.isNotEmpty() }?.let { panCardState.fatherName = it }
                    fields["dob"]?.takeIf { it.isNotEmpty() }?.let { panCardState.rawDob = it.filter { c -> c.isDigit() } }
                }
            }
            8 -> {
                insuranceState.frontPath = path
                insuranceState.hasFrontImage = true
                val fields = dynamicScanner.scan(DynamicDocumentScanner.TYPE_HEALTH_INSURANCE, bitmap)
                fields["provider_name"]?.takeIf { it.isNotEmpty() }?.let { insuranceState.providerName = it }
                fields["member_id"]?.takeIf { it.isNotEmpty() }?.let { insuranceState.memberId = it }
                fields["group_number"]?.takeIf { it.isNotEmpty() }?.let { insuranceState.groupNumber = it }
                fields["policy_number"]?.takeIf { it.isNotEmpty() }?.let { insuranceState.policyNumber = it }
                fields["plan_name"]?.takeIf { it.isNotEmpty() }?.let { insuranceState.planName = it }
                fields["policy_holder_name"]?.takeIf { it.isNotEmpty() }?.let { insuranceState.policyHolderName = it }
            }
            9 -> {
                customCardState.frontPath = path
                customCardState.hasFrontImage = true
            }
        }
    }

    private fun applyCardDetails(
        financialState: FinancialFormState,
        details: com.impactflowlabs.cardkeeper.util.CardDetails
    ) {
        if (financialState.number.isEmpty()) financialState.number = details.number
        if (financialState.expiry.isEmpty()) financialState.expiry = details.expiryDate
        if (financialState.cvv.isEmpty()) financialState.cvv = details.securityCode
        if (financialState.holder.isEmpty()) financialState.holder = details.ownerName
        if (financialState.institution.isEmpty()) financialState.institution = details.bankName
        if (financialState.accName.isEmpty()) financialState.accName = details.corporateName
        if (financialState.contact.isEmpty()) financialState.contact = details.phoneNumber

        if (financialState.network.isEmpty() && details.scheme.isNotEmpty() && details.scheme != "Unknown") {
            financialState.network = details.scheme
        }

        if (details.cardType.equals("Debit", ignoreCase = true)) {
            financialState.type = AccountType.DEBIT_CARD
        } else if (details.cardType.equals("Credit", ignoreCase = true)) {
            financialState.type = AccountType.CREDIT_CARD
        }
    }
}
