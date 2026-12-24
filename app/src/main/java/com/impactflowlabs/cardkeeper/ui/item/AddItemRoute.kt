package com.impactflowlabs.cardkeeper.ui.item

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.impactflowlabs.cardkeeper.CardKeeperApplication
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
import com.impactflowlabs.cardkeeper.scanning.AadharQrScanner
import com.impactflowlabs.cardkeeper.scanning.AadharScanner
import com.impactflowlabs.cardkeeper.scanning.ChequeScanner
import com.impactflowlabs.cardkeeper.scanning.DriverLicenseScanner
import com.impactflowlabs.cardkeeper.scanning.GreenCardScanner
import com.impactflowlabs.cardkeeper.scanning.IdentityScanner
import com.impactflowlabs.cardkeeper.scanning.InsuranceCardScanner
import com.impactflowlabs.cardkeeper.scanning.PanCardScanner
import com.impactflowlabs.cardkeeper.scanning.PassportScanner
import com.impactflowlabs.cardkeeper.scanning.PaymentCardScanner
import com.impactflowlabs.cardkeeper.scanning.RewardsScanner
import com.impactflowlabs.cardkeeper.ui.item.forms.rememberAadharCardFormState
import com.impactflowlabs.cardkeeper.ui.item.forms.rememberCustomCardFormState
import com.impactflowlabs.cardkeeper.ui.item.forms.rememberFinancialFormState
import com.impactflowlabs.cardkeeper.ui.item.forms.rememberGiftCardFormState
import com.impactflowlabs.cardkeeper.ui.item.forms.rememberGreenCardFormState
import com.impactflowlabs.cardkeeper.ui.item.forms.rememberIdentityFormState
import com.impactflowlabs.cardkeeper.ui.item.forms.rememberInsuranceCardFormState
import com.impactflowlabs.cardkeeper.ui.item.forms.rememberPanCardFormState
import com.impactflowlabs.cardkeeper.ui.item.forms.rememberPassportFormState
import com.impactflowlabs.cardkeeper.ui.item.forms.rememberRewardsFormState
import com.impactflowlabs.cardkeeper.ui.scanner.BarcodeScanMode
import com.impactflowlabs.cardkeeper.ui.scanner.BarcodeScannerScreen
import com.impactflowlabs.cardkeeper.ui.viewmodel.AddItemViewModel
import com.impactflowlabs.cardkeeper.ui.viewmodel.AppViewModelProvider
import com.impactflowlabs.cardkeeper.util.saveImageToInternalStorage
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddItemRoute(
    documentId: Int?,
    documentType: String?, // "financial" or "identity"
    initialCategory: Int = 0,
    navigateBack: (savedCategory: Int) -> Unit,
    viewModel: AddItemViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activity = context as Activity
    val snackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }

    // Observe global snackbar messages
    LaunchedEffect(Unit) {
        com.impactflowlabs.cardkeeper.ui.common.SnackbarManager.messages.collect { message ->
            snackbarHostState.showSnackbar(
                message = message.message,
                actionLabel = message.actionLabel,
                withDismissAction = message.withDismissAction,
                duration = androidx.compose.material3.SnackbarDuration.Short
            )
        }
    }

    // Type lookup logic
    val typeForLookup = documentType.takeIf { !it.isNullOrEmpty() }
        ?: when (initialCategory) {
            0 -> "financial"
            1 -> "identity"
            2 -> "passport"
            3 -> "rewards" 
            4 -> "greencard"
            5 -> "aadhar"
            6 -> "giftcard"
            7 -> "pancard"
            8 -> "insurance"
            9 -> "customcard"
            else -> "financial"
        }

    val item by viewModel.getItem(documentId, typeForLookup).collectAsState(initial = null)

    var selectedCategory by remember { mutableIntStateOf(if (initialCategory in 0..9) initialCategory else 0) }
    
    // Sync selectedCategory with loaded item
    LaunchedEffect(item) {
        item?.let {
            when (it) {
                is IdentityDocument -> selectedCategory = 1
                is FinancialAccount -> {
                    selectedCategory = 0
                }
                is RewardCard -> {
                    selectedCategory = 3
                }
                is Passport -> selectedCategory = 2
                is GreenCard -> selectedCategory = 4
                is AadharCard -> selectedCategory = 5
                is GiftCard -> selectedCategory = 6
                is PanCard -> selectedCategory = 7
                is InsuranceCard -> selectedCategory = 8
                is CustomCard -> selectedCategory = 9
            }
        }
    }

    // Map initialType string to enum if possible
    val initialAccountType = remember(documentType) {
        when (documentType?.uppercase()) {
            "CREDIT_CARD" -> AccountType.CREDIT_CARD
            "DEBIT_CARD" -> AccountType.DEBIT_CARD
            "BANK_ACCOUNT" -> AccountType.BANK_ACCOUNT
            "REWARDS_CARD" -> AccountType.REWARDS_CARD
            "SCAN_DOCUMENT" -> AccountType.CREDIT_CARD
            else -> null
        }
    }

    // Form States
    val financialState = rememberFinancialFormState(
        account = item as? FinancialAccount,
        initialType = initialAccountType
    )
    val rewardsState = rememberRewardsFormState(
        reward = item as? RewardCard
    )
    val identityState = rememberIdentityFormState(item as? IdentityDocument, null)
    val passportState = rememberPassportFormState(item as? Passport)
    val greenCardState = rememberGreenCardFormState(item as? GreenCard)
    val aadharCardState = rememberAadharCardFormState(item as? AadharCard)
    val giftCardState = rememberGiftCardFormState(item as? GiftCard)
    val panCardState = rememberPanCardFormState(item as? PanCard)
    val insuranceState = rememberInsuranceCardFormState(item as? InsuranceCard)
    val customCardState = rememberCustomCardFormState(item as? CustomCard)
    var organizationFolder by rememberSaveable(documentId, typeForLookup) { mutableStateOf("") }
    var organizationTagsText by rememberSaveable(documentId, typeForLookup) { mutableStateOf("") }
    LaunchedEffect(documentId, typeForLookup, item) {
        if (documentId != null && item != null) {
            viewModel.getOrganization(typeForLookup, documentId)?.let { assignment ->
                organizationFolder = assignment.folderName.orEmpty()
                organizationTagsText = assignment.tags.joinToString(", ")
            }
        }
    }
    val organizationTags: List<String> =
        organizationTagsText.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    // Scanners
    val scannerOptions = remember {
        GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(1)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
    }
    val scanner = remember { GmsDocumentScanning.getClient(scannerOptions) }
    val paymentScanner = remember { PaymentCardScanner(context.applicationContext) }
    val rewardsScanner = remember { RewardsScanner() }
    val identityScanner = remember { IdentityScanner() }
    val driverLicenseScanner = remember { DriverLicenseScanner() }
    val chequeScanner = remember { ChequeScanner(context.applicationContext) }
    val passportScanner = remember { PassportScanner() }
    val greenCardScanner = remember { GreenCardScanner() }
    val aadharScanner = remember { AadharScanner(context.applicationContext) }
    val aadharQrScanner = remember { AadharQrScanner(context) }
    val panCardScanner = remember { PanCardScanner(context.applicationContext) }
    val insuranceCardScanner = remember { InsuranceCardScanner(context.applicationContext) }

    DisposableEffect(paymentScanner, chequeScanner, aadharScanner, panCardScanner, insuranceCardScanner) {
        onDispose {
            paymentScanner.close()
            chequeScanner.close()
            aadharScanner.close()
            panCardScanner.close()
            insuranceCardScanner.close()
        }
    }

    // State for Camera/Barcode logic
    var scanningBack by remember { mutableStateOf(false) }
    var scanningExtraPage by remember { mutableStateOf(false) }
    var showBarcodeScanner by remember { mutableStateOf(false) }
    var barcodeScanMode by remember { mutableStateOf(BarcodeScanMode.ALL_FORMATS) }

    // Scan Processor
    val scanProcessor = remember(
        paymentScanner, rewardsScanner, identityScanner, driverLicenseScanner,
        chequeScanner, passportScanner, greenCardScanner, aadharScanner, panCardScanner, insuranceCardScanner
    ) {
        com.impactflowlabs.cardkeeper.ui.item.logic.ScanResultProcessor(
            paymentScanner, rewardsScanner, identityScanner, driverLicenseScanner,
            chequeScanner, passportScanner, greenCardScanner, aadharScanner, panCardScanner, insuranceCardScanner
        )
    }

    // Document Scanner Launcher
    val scannerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val scanningResult = GmsDocumentScanningResult.fromActivityResultIntent(result.data)
            scanningResult?.pages?.firstOrNull()?.imageUri?.let { uri ->
                scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                    val inputStream = context.contentResolver.openInputStream(uri)
                    val options = BitmapFactory.Options().apply {
                        inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
                    }
                    val bitmap = BitmapFactory.decodeStream(inputStream, null, options)
                    inputStream?.close()

                    bitmap?.let { b ->
                        val path = saveImageToInternalStorage(context, b, "scan_${System.currentTimeMillis()}")
                        if (scanningExtraPage && (selectedCategory == 2 || selectedCategory == 9)) {
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                if (selectedCategory == 2) {
                                    passportState.extraImagePaths = passportState.extraImagePaths + path
                                } else {
                                    customCardState.extraImagePaths = customCardState.extraImagePaths + path
                                }
                                scanningExtraPage = false
                            }
                        } else {
                            scanProcessor.process(
                                bitmap = b, path = path, category = selectedCategory, isBack = scanningBack,
                                financialState = financialState, rewardsState = rewardsState, identityState = identityState,
                                passportState = passportState, greenCardState = greenCardState,
                                aadharCardState = aadharCardState, giftCardState = giftCardState,
                                panCardState = panCardState, insuranceState = insuranceState,
                                customCardState = customCardState
                            )
                        }
                    }
                }
            }
        } else {
            scanningExtraPage = false
        }
    }

    // Logo Picker Launcher
    val logoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let {
            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                val bitmap = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                    val source = android.graphics.ImageDecoder.createSource(context.contentResolver, it)
                    android.graphics.ImageDecoder.decodeBitmap(source)
                } else {
                    @Suppress("DEPRECATION")
                    android.provider.MediaStore.Images.Media.getBitmap(context.contentResolver, it)
                }
                val path = saveImageToInternalStorage(context, bitmap, "logo_${System.currentTimeMillis()}")
                
                // Switch back to Main for state updates if needed, though state is thread-safe mostly
               kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                   if (selectedCategory == 0) financialState.logoPath = path
                   else if (selectedCategory == 3) rewardsState.logoPath = path
                   else if (selectedCategory == 6) giftCardState.logoPath = path
               }
            }
        }
    }

    // Fallback Image Picker Launcher (for Emulators or devices without Play Services ML Kit Document Scanner)
    val cardImagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let { selectedUri ->
            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                val inputStream = context.contentResolver.openInputStream(selectedUri)
                val options = BitmapFactory.Options().apply {
                    inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
                }
                val bitmap = BitmapFactory.decodeStream(inputStream, null, options)
                inputStream?.close()

                bitmap?.let { b ->
                    val path = saveImageToInternalStorage(context, b, "scan_${System.currentTimeMillis()}")
                    if (scanningExtraPage && (selectedCategory == 2 || selectedCategory == 9)) {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                            if (selectedCategory == 2) {
                                passportState.extraImagePaths = passportState.extraImagePaths + path
                            } else {
                                customCardState.extraImagePaths = customCardState.extraImagePaths + path
                            }
                            scanningExtraPage = false
                        }
                    } else {
                        scanProcessor.process(
                            bitmap = b, path = path, category = selectedCategory, isBack = scanningBack,
                            financialState = financialState, rewardsState = rewardsState, identityState = identityState,
                            passportState = passportState, greenCardState = greenCardState,
                            aadharCardState = aadharCardState, giftCardState = giftCardState,
                            panCardState = panCardState, insuranceState = insuranceState,
                            customCardState = customCardState
                        )
                    }
                }
            }
        } ?: run {
            scanningExtraPage = false
        }
    }

    // Camera Permission Launcher & Gating
    var pendingScanAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        val action = pendingScanAction
        pendingScanAction = null
        if (isGranted) {
            action?.invoke()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Camera permission is required to scan cards.")
            }
        }
    }

    val requestCameraAndExecute: (() -> Unit) -> Unit = { action ->
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            action()
        } else {
            pendingScanAction = action
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val launchDocumentScanner: () -> Unit = {
        requestCameraAndExecute {
            val act = activity
            if (act != null) {
                try {
                    scanner.getStartScanIntent(act)
                        .addOnSuccessListener { intentSender ->
                            (context.applicationContext as CardKeeperApplication).isExternalActionActive = true
                            scannerLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                        }
                        .addOnFailureListener { e ->
                            Log.w("AddItemRoute", "Document scanner unavailable on this device/emulator, opening image picker fallback: ${e.message}")
                            scope.launch {
                                snackbarHostState.showSnackbar("Document scanner unavailable on this emulator. Opening file picker...")
                            }
                            (context.applicationContext as CardKeeperApplication).isExternalActionActive = true
                            cardImagePickerLauncher.launch("image/*")
                        }
                } catch (e: Exception) {
                    Log.w("AddItemRoute", "Error launching document scanner, opening image picker fallback: ${e.message}")
                    scope.launch {
                        snackbarHostState.showSnackbar("Document scanner unavailable on this emulator. Opening file picker...")
                    }
                    (context.applicationContext as CardKeeperApplication).isExternalActionActive = true
                    cardImagePickerLauncher.launch("image/*")
                }
            } else {
                (context.applicationContext as CardKeeperApplication).isExternalActionActive = true
                cardImagePickerLauncher.launch("image/*")
            }
        }
    }

    // Auto-launch document scanner once when navigated via "Scan Document"
    var hasAutoLaunchedScan by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(documentId, documentType) {
        if (documentId == null && documentType?.uppercase() == "SCAN_DOCUMENT" && !hasAutoLaunchedScan) {
            hasAutoLaunchedScan = true
            scanningBack = false
            launchDocumentScanner()
        }
    }

    val onScanRequest: (Int, ScanRequestType) -> Unit = { category, type ->
        when (type) {
            ScanRequestType.FRONT -> {
                scanningBack = false
                launchDocumentScanner()
            }
            ScanRequestType.BACK -> {
                scanningBack = true
                scanningExtraPage = false
                launchDocumentScanner()
            }
            ScanRequestType.EXTRA_PAGE -> {
                scanningExtraPage = true
                scanningBack = false
                launchDocumentScanner()
            }
            ScanRequestType.QR -> {
                barcodeScanMode = BarcodeScanMode.QR_CODE
                requestCameraAndExecute {
                    showBarcodeScanner = true
                }
            }
            ScanRequestType.BARCODE -> {
                barcodeScanMode =
                    if (selectedCategory == 1) BarcodeScanMode.PDF417
                    else BarcodeScanMode.ALL_FORMATS
                requestCameraAndExecute {
                    showBarcodeScanner = true
                }
            }
            ScanRequestType.PICK_LOGO -> {
                (context.applicationContext as CardKeeperApplication).isExternalActionActive = true
                logoLauncher.launch("image/*")
            }
        }
    }

    // Custom cards use form category 9 but belong to one of the four high-level Home tabs.
    val categoryToReturn =
        if (selectedCategory == 9) CustomCardCategories.tabIndex(customCardState.category)
        else selectedCategory

    val onSave: () -> Unit = {
        scope.launch {
            try {
                when (selectedCategory) {
                    0 -> {
                        val acc = FinancialAccount(
                            id = if (documentId != null && (typeForLookup == "financial" || typeForLookup == "rewards")) documentId else 0,
                            type = financialState.type,
                            institutionName = financialState.institution,
                            accountName = financialState.accName,
                            holderName = financialState.holder,
                            number = financialState.number,
                            cvv = financialState.cvv.ifBlank { null },
                            pinHint = financialState.pin.ifBlank { null },
                            routingNumber = financialState.routing.ifBlank { null },
                            ifscCode = financialState.ifsc.ifBlank { null },
                            swiftCode = financialState.swift.ifBlank { null },
                            wireNumber = financialState.wireNumber.ifBlank { null },
                            accountSubType = financialState.accountSubType,
                            expiryDate = financialState.formattedExpiry.ifBlank { null },
                            cardNetwork = financialState.network.ifBlank { null },
                            notes = financialState.notes.ifBlank { null },
                            cardPin = financialState.pin.ifBlank { null },
                            lostCardContactNumber = financialState.contact.ifBlank { null },
                            frontImagePath = financialState.frontPath,
                            backImagePath = financialState.backPath,
                            logoImagePath = financialState.logoPath,
                            barcode = null,
                            barcodeFormat = null,
                            linkedPhoneNumber = null
                        )
                        viewModel.saveFinancialAccount(acc, organizationFolder, organizationTags)
                    }
                    3 -> {
                        val rc = RewardCard(
                            id = if (documentId != null && typeForLookup == "rewards") documentId else 0,
                            name = rewardsState.institution,
                            type = rewardsState.type,
                            barcode = rewardsState.barcode.ifBlank { null },
                            barcodeFormat = rewardsState.barcodeFormat,
                            linkedPhoneNumber = rewardsState.linkedPhone.ifBlank { null },
                            frontImagePath = rewardsState.frontPath,
                            backImagePath = rewardsState.backPath,
                            logoImagePath = rewardsState.logoPath,
                            notes = rewardsState.notes.ifBlank { null }
                        )
                        viewModel.saveRewardCard(rc, organizationFolder, organizationTags)
                    }
                    1 -> {
                        val doc = IdentityDocument(
                            id = if (documentId != null && typeForLookup == "identity") documentId else 0,
                            type = identityState.type,
                            country = identityState.country,
                            docNumber = identityState.number,
                            holderName = "${identityState.firstName} ${identityState.lastName}".trim(),
                            expiryDate = identityState.expiry,
                            frontImagePath = identityState.frontPath,
                            backImagePath = identityState.backPath,
                            state = identityState.region,
                            address = identityState.address,
                            dob = identityState.dob,
                            sex = identityState.sex,
                            eyeColor = identityState.eyeColor,
                            height = identityState.height,
                            licenseClass = identityState.licenseClass,
                            restrictions = identityState.restrictions,
                            endorsements = identityState.endorsements,
                            issuingAuthority = identityState.issuingAuthority
                        )
                        viewModel.saveIdentityDocument(doc, organizationFolder, organizationTags)
                    }
                    2 -> {
                        val p = Passport(
                            id = if (documentId != null && typeForLookup == "passport") documentId else 0,
                            passportNumber = passportState.passportNumber,
                            countryCode = passportState.countryCode,
                            surname = passportState.surname,
                            givenNames = passportState.givenNames,
                            dob = passportState.dob,
                            sex = passportState.sex,
                            dateOfExpiry = passportState.dateOfExpiry,
                            dateOfIssue = passportState.dateOfIssue,
                            placeOfIssue = passportState.placeOfIssue,
                            nationality = passportState.nationality,
                            frontImagePath = passportState.frontPath,
                            backImagePath = passportState.backPath,
                            extraImagePaths = passportState.extraImagePaths,
                            fatherName = passportState.fatherName,
                            motherName = passportState.motherName,
                            spouseName = passportState.spouseName,
                            address = passportState.address,
                            fileNumber = passportState.fileNumber,
                            authority = passportState.authority
                        )
                        viewModel.savePassport(p, organizationFolder, organizationTags)
                    }
                    4 -> {
                        val gc = GreenCard(
                            id = if (documentId != null && typeForLookup == "greencard") documentId else 0,
                            surname = greenCardState.surname,
                            givenName = greenCardState.givenName,
                            uscisNumber = greenCardState.uscisNumber,
                            category = greenCardState.category,
                            countryOfBirth = greenCardState.countryOfBirth,
                            dob = greenCardState.dob,
                            sex = greenCardState.sex,
                            expiryDate = greenCardState.expiryDate,
                            residentSince = greenCardState.residentSince,
                            frontImagePath = greenCardState.frontPath,
                            backImagePath = greenCardState.backPath
                        )
                        viewModel.saveGreenCard(gc, organizationFolder, organizationTags)
                    }
                    5 -> {
                        val ac = AadharCard(
                            id = if (documentId != null && typeForLookup == "aadhar") documentId else 0,
                            uid = aadharCardState.uid.ifBlank { null },
                            holderName = aadharCardState.holderName,
                            dob = aadharCardState.dob,
                            gender = aadharCardState.gender,
                            address = aadharCardState.address,
                            mobile = aadharCardState.mobile.ifBlank { null },
                            email = aadharCardState.email.ifBlank { null },
                            pincode = aadharCardState.pincode.ifBlank { null },
                            referenceId = aadharCardState.referenceId,
                            photoBase64 = aadharCardState.photoBase64,
                            maskedAadhaarNumber = aadharCardState.maskedAadhaarNumber,
                            enrollmentNumber = aadharCardState.enrollmentNumber.ifBlank { null },
                            vid = aadharCardState.vid.ifBlank { null },
                            frontImagePath = aadharCardState.frontPath,
                            backImagePath = aadharCardState.backPath,
                            qrData = aadharCardState.qrData,
                            timestamp = aadharCardState.timestamp,
                            certificateId = aadharCardState.certificateId,
                            digitalSignature = aadharCardState.digitalSignature
                        )
                        viewModel.saveAadharCard(ac, organizationFolder, organizationTags)
                    }
                    6 -> {
                        val gc = GiftCard(
                            id = if (documentId != null && typeForLookup == "giftcard") documentId else 0,
                            providerName = giftCardState.providerName,
                            cardNumber = giftCardState.cardNumber,
                            pin = giftCardState.pin,
                            notes = giftCardState.notes,
                            frontImagePath = giftCardState.frontPath,
                            backImagePath = giftCardState.backPath,
                            logoImagePath = giftCardState.logoPath,
                            barcode = giftCardState.barcode,
                            barcodeFormat = giftCardState.barcodeFormat,
                            qrCode = giftCardState.qrCode
                        )
                        viewModel.saveGiftCard(gc, organizationFolder, organizationTags)
                    }
                    7 -> {
                        val pc = PanCard(
                            id = if (documentId != null && typeForLookup == "pancard") documentId else 0,
                            panNumber = panCardState.panNumber,
                            holderName = panCardState.holderName,
                            fatherName = panCardState.fatherName,
                            dob = panCardState.dob,
                            frontImagePath = panCardState.frontPath,
                            backImagePath = panCardState.backPath
                        )
                        viewModel.savePanCard(pc, organizationFolder, organizationTags)
                    }
                    8 -> {
                        val ic = InsuranceCard(
                            id = if (documentId != null && typeForLookup == "insurance") documentId else 0,
                            providerName = insuranceState.providerName,
                            planName = insuranceState.planName,
                            type = insuranceState.type,
                            policyNumber = insuranceState.policyNumber,
                            groupNumber = insuranceState.groupNumber.ifBlank { null },
                            memberId = insuranceState.memberId.ifBlank { null },
                            policyHolderName = insuranceState.policyHolderName,
                            expiryDate = insuranceState.expiryDate.ifBlank { null },
                            website = insuranceState.website.ifBlank { null },
                            customerServiceNumber = insuranceState.customerServiceNumber.ifBlank { null },
                            frontImagePath = insuranceState.frontPath,
                            backImagePath = insuranceState.backPath,
                            notes = insuranceState.notes.ifBlank { null }
                        )
                        viewModel.saveInsuranceCard(ic, organizationFolder, organizationTags)
                    }
                    9 -> {
                        if (!customCardState.validate()) {
                            com.impactflowlabs.cardkeeper.ui.common.SnackbarManager.showMessage("Title is required")
                            return@launch
                        }
                        val cc = CustomCard(
                            id = if (documentId != null && typeForLookup == "customcard") documentId else 0,
                            title = customCardState.title.trim(),
                            category = customCardState.category,
                            cardNumber = customCardState.cardNumber,
                            contactNumber = customCardState.contactNumber.ifBlank { null },
                            expiryDate = customCardState.expiryDate.ifBlank { null },
                            frontImagePath = customCardState.frontPath,
                            backImagePath = customCardState.backPath,
                            barcode = customCardState.barcode,
                            barcodeFormat = customCardState.barcodeFormat,
                            qrCode = customCardState.qrCode,
                            notes = customCardState.notes.ifBlank { null },
                            extraImagePaths = customCardState.extraImagePaths,
                            name = customCardState.name.ifBlank { null }
                        )
                        viewModel.saveCustomCard(cc, organizationFolder, organizationTags)
                    }
                }
                navigateBack(categoryToReturn) // Land on the tab that owns the saved item
            } catch (e: Exception) {
                e.printStackTrace()
                com.impactflowlabs.cardkeeper.ui.common.SnackbarManager.showMessage("Save failed: ${e.message}")
                // Still navigate back even on failure to prevent stuck screen
                navigateBack(categoryToReturn)
            }
        }
    }

    val dynamicTitle = if (documentId != null) {
        when (selectedCategory) {
            0 -> "Edit Financial Account"
            1 -> "Edit Identity Document"
            2 -> "Edit Passport"
            3 -> "Edit Rewards Card"
            4 -> "Edit Green Card"
            5 -> "Edit Aadhaar Card"
            6 -> "Edit Gift Card"
            7 -> "Edit PAN Card"
            8 -> "Edit Insurance Card"
            9 -> "Edit Custom Card"
            else -> "Edit Item"
        }
    } else {
        when (selectedCategory) {
            0 -> "Add Financial Account"
            1 -> if (identityState.type == DocumentType.DRIVER_LICENSE) "Add Driver License" else "Add Identity Document"
            2 -> "Add Passport"
            3 -> "Add Rewards Card"
            4 -> "Add Green Card"
            5 -> "Add Aadhaar Card"
            6 -> "Add Gift Card"
            7 -> "Add PAN Card"
            8 -> "Add Insurance Card"
            9 -> "Add Custom Card"
            else -> "Add Item"
        }
    }

    Box {
        com.impactflowlabs.cardkeeper.ui.item.AddItemScreen(
            financialState = financialState,
            rewardsState = rewardsState,
            identityState = identityState,
            passportState = passportState,
            greenCardState = greenCardState,
            aadharCardState = aadharCardState,
            giftCardState = giftCardState,

            panCardState = panCardState,
            insuranceState = insuranceState,
            customCardState = customCardState,
            selectedCategory = selectedCategory,
            onCategorySelected = { selectedCategory = it },
            onScanRequest = onScanRequest,
            onSave = onSave,
            onNavigateBack = { navigateBack(selectedCategory) },
            isEditing = documentId != null,
            showCategoryTabs = documentId == null && documentType.isNullOrEmpty(),
            title = dynamicTitle,
            snackbarHostState = snackbarHostState,
            organizationFolder = organizationFolder,
            onOrganizationFolderChange = { organizationFolder = it },
            organizationTags = organizationTagsText,
            onOrganizationTagsChange = { organizationTagsText = it }
        )

        if (showBarcodeScanner) {
            BarcodeScannerScreen(
                mode = barcodeScanMode,
                onBarcodeScanned = { barcode, format, _ ->
                    showBarcodeScanner = false
                    when (selectedCategory) {
                        1 -> { // Identity (DL)
                            scope.launch {
                                val details = driverLicenseScanner.parseAAMVAData(barcode)
                                if (details.docNumber.isNotEmpty() || details.name.isNotEmpty()) {
                                    snackbarHostState.showSnackbar("Scanned DL: ${details.name.ifEmpty { "Data Found" }}")
                                } else {
                                    snackbarHostState.showSnackbar("Could not extract DL data. Try again.")
                                }

                                if (details.docNumber.isNotEmpty()) identityState.number = details.docNumber
                                if (details.name.isNotEmpty()) {
                                    identityState.firstName = details.name.substringBefore(" ")
                                    identityState.lastName = details.name.substringAfter(" ", "")
                                }
                                if (details.dob.isNotEmpty()) identityState.rawDob = details.dob.filter { it.isDigit() }
                                if (details.expiryDate.isNotEmpty()) identityState.rawExpiry = details.expiryDate.filter { it.isDigit() }
                                if (details.address.isNotEmpty()) identityState.address = details.address
                                if (details.sex.isNotEmpty()) identityState.sex = details.sex
                                if (details.eyeColor.isNotEmpty()) identityState.eyeColor = details.eyeColor
                                if (details.height.isNotEmpty()) identityState.height = details.height
                                if (details.licenseClass.isNotEmpty()) identityState.licenseClass = details.licenseClass
                                if (details.restrictions.isNotEmpty()) identityState.restrictions = details.restrictions
                                if (details.endorsements.isNotEmpty()) identityState.endorsements = details.endorsements
                                if (details.state.isNotEmpty()) identityState.region = details.state
                                if (details.issuingAuthority.isNotEmpty()) identityState.issuingAuthority = details.issuingAuthority
                            }
                        }
                        0 -> { // Financial
                             // Financial Form no longer supports barcode usage
                        }
                        3 -> { // Rewards
                             rewardsState.barcode = barcode
                             rewardsState.barcodeFormat = format
                        }
                        5 -> { // Aadhaar
                            val result = aadharQrScanner.parse(barcode)
                            if (result.name.isNotEmpty()) {
                                aadharCardState.holderName = result.name
                                aadharCardState.rawDob = result.dob.filter { it.isDigit() }
                                aadharCardState.gender = result.gender
                                aadharCardState.address = result.fullAddress
                                aadharCardState.pincode = result.pincode
                                aadharCardState.maskedAadhaarNumber = result.maskedAadhaar
                                aadharCardState.referenceId = result.referenceId
                                aadharCardState.photoBase64 = result.photoBase64
                                aadharCardState.qrData = barcode
                                aadharCardState.signatureValid = result.signatureValid
                                aadharCardState.email = result.email ?: ""
                                aadharCardState.mobile = result.mobile ?: ""
                                scope.launch {
                                    snackbarHostState.showSnackbar("Aadhar scanned: ${result.name}")
                                }
                            } else {
                                scope.launch {
                                    snackbarHostState.showSnackbar("Could not extract Aadhar data. Try better lighting or flatter surface.")
                                }
                            }
                        }
                        6 -> { // Gift Card
                            if (format == com.google.mlkit.vision.barcode.common.Barcode.FORMAT_QR_CODE) {
                                giftCardState.qrCode = barcode
                            } else {
                                giftCardState.barcode = barcode
                                giftCardState.barcodeFormat = format
                            }
                        }
                        9 -> { // Custom Card
                            if (format == com.google.mlkit.vision.barcode.common.Barcode.FORMAT_QR_CODE) {
                                customCardState.qrCode = barcode
                            } else {
                                customCardState.barcode = barcode
                                customCardState.barcodeFormat = format
                            }
                        }
                    }
                },
                onDismiss = { showBarcodeScanner = false }
            )
        }
    }
}


