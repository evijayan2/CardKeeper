package com.impactflowlabs.cardkeeper.ui.item.logic

import android.graphics.Bitmap
import android.util.Log
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.data.entity.AccountType
import com.impactflowlabs.cardkeeper.scanning.PaymentCardScanner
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
import com.impactflowlabs.cardkeeper.util.CardDetails
import io.mockk.coEvery
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.runs
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ScanResultProcessorTest {

    private lateinit var paymentScanner: PaymentCardScanner
    private lateinit var processor: ScanResultProcessor

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        mockkStatic(Log::class)
        every { Log.d(any(), any()) } returns 0
        paymentScanner = mockk()
        every { paymentScanner.resetSession() } just runs
        processor = ScanResultProcessor(
            paymentScanner = paymentScanner,
            rewardsScanner = mockk(),
            identityScanner = mockk(),
            driverLicenseScanner = mockk(),
            passportScanner = mockk(),
            greenCardScanner = mockk(),
            dynamicScanner = mockk(),
        )
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun runScan(
        details: CardDetails,
        isBack: Boolean = false,
        state: FinancialFormState = FinancialFormState()
    ): FinancialFormState {
        val bitmap = mockk<Bitmap>()
        coEvery { paymentScanner.scan(bitmap) } returns details
        runBlocking {
            processor.process(
                bitmap = bitmap,
                path = if (isBack) "back.jpg" else "front.jpg",
                category = 0,
                isBack = isBack,
                financialState = state,
                rewardsState = RewardsFormState(),
                identityState = IdentityFormState(null),
                passportState = PassportFormState(null),
                greenCardState = GreenCardFormState(null),
                aadharCardState = AadharCardFormState(null),
                giftCardState = GiftCardFormState(null),
                panCardState = PanCardFormState(null),
                insuranceState = InsuranceCardFormState(),
                customCardState = CustomCardFormState(null)
            )
        }
        return state
    }

    @Test
    fun `corporate name fills account name while issuer fills institution`() {
        val state = runScan(
            CardDetails(bankName = "CHASE", corporateName = "IMPACTFLOW LABS LLC")
        )
        assertThat(state.accName).isEqualTo("IMPACTFLOW LABS LLC")
        assertThat(state.institution).isEqualTo("CHASE")
        verify(exactly = 1) { paymentScanner.resetSession() }
    }

    @Test
    fun `personal card leaves account name blank and uses issuer for institution`() {
        val state = runScan(
            CardDetails(bankName = "CHASE", corporateName = "")
        )
        assertThat(state.accName).isEmpty()
        assertThat(state.institution).isEqualTo("CHASE")
    }

    @Test
    fun `existing holder is never overwritten by scan`() {
        val state = FinancialFormState().apply { holder = "USER ENTERED NAME" }
        runScan(CardDetails(ownerName = "JANE DOE", bankName = "CHASE"), state = state)
        assertThat(state.holder).isEqualTo("USER ENTERED NAME")
    }

    @Test
    fun `back scan preserves session and ignores Unknown scheme`() {
        val state = FinancialFormState()
        runScan(CardDetails(securityCode = "712", scheme = "Unknown"), isBack = true, state = state)
        assertThat(state.cvv).isEqualTo("712")
        assertThat(state.network).isEmpty()
        verify(exactly = 0) { paymentScanner.resetSession() }
    }

    @Test
    fun `empty cardType does not overwrite existing account type`() {
        val state = FinancialFormState().apply { type = AccountType.DEBIT_CARD }
        runScan(CardDetails(cardType = ""), state = state)
        assertThat(state.type).isEqualTo(AccountType.DEBIT_CARD)
    }

    @Test
    fun `pan card scan populates panNumber, holderName, fatherName, and rawDob`() {
        val bitmap = mockk<Bitmap>()
        val dynamicScanner = mockk<com.impactflowlabs.cardkeeper.scanning.DynamicDocumentScanner>()
        coEvery {
            dynamicScanner.scan(
                com.impactflowlabs.cardkeeper.scanning.DynamicDocumentScanner.TYPE_PAN,
                bitmap
            )
        } returns mapOf(
            "pan_number" to "ABCDE1234F",
            "holder_name" to "JANE MARIE DOE",
            "father_name" to "JOHN DOE",
            "dob" to "15/08/1992"
        )

        val proc = ScanResultProcessor(
            paymentScanner = mockk(),
            rewardsScanner = mockk(),
            identityScanner = mockk(),
            driverLicenseScanner = mockk(),
            passportScanner = mockk(),
            greenCardScanner = mockk(),
            dynamicScanner = dynamicScanner
        )

        val panState = PanCardFormState(null)
        runBlocking {
            proc.process(
                bitmap = bitmap,
                path = "pan_front.jpg",
                category = 7,
                isBack = false,
                financialState = FinancialFormState(),
                rewardsState = RewardsFormState(),
                identityState = IdentityFormState(null),
                passportState = PassportFormState(null),
                greenCardState = GreenCardFormState(null),
                aadharCardState = AadharCardFormState(null),
                giftCardState = GiftCardFormState(null),
                panCardState = panState,
                insuranceState = InsuranceCardFormState(),
                customCardState = CustomCardFormState(null)
            )
        }

        assertThat(panState.frontPath).isEqualTo("pan_front.jpg")
        assertThat(panState.hasFrontImage).isTrue()
        assertThat(panState.panNumber).isEqualTo("ABCDE1234F")
        assertThat(panState.holderName).isEqualTo("JANE MARIE DOE")
        assertThat(panState.fatherName).isEqualTo("JOHN DOE")
        assertThat(panState.rawDob).isEqualTo("15081992")
        assertThat(panState.dob).isEqualTo("15/08/1992")
    }

    @Test
    fun `aadhaar back and front scans populate address without overwriting existing address`() {
        val backBitmap = mockk<Bitmap>()
        val frontBitmap = mockk<Bitmap>()
        val dynamicScanner = mockk<com.impactflowlabs.cardkeeper.scanning.DynamicDocumentScanner>()
        coEvery {
            dynamicScanner.scan(
                com.impactflowlabs.cardkeeper.scanning.DynamicDocumentScanner.TYPE_AADHAAR,
                backBitmap
            )
        } returns mapOf(
            "uid" to "234567890123",
            "address" to "S/O: Ramesh Kumar,\n12 MG Road, Bengaluru - 560038",
            "pincode" to "560038"
        )
        coEvery {
            dynamicScanner.scan(
                com.impactflowlabs.cardkeeper.scanning.DynamicDocumentScanner.TYPE_AADHAAR,
                frontBitmap
            )
        } returns mapOf(
            "holder_name" to "AARAV KUMAR",
            "address" to "Should not overwrite back address",
            "pincode" to "999999"
        )

        val proc = ScanResultProcessor(
            paymentScanner = mockk(),
            rewardsScanner = mockk(),
            identityScanner = mockk(),
            driverLicenseScanner = mockk(),
            passportScanner = mockk(),
            greenCardScanner = mockk(),
            dynamicScanner = dynamicScanner
        )

        val aadharState = AadharCardFormState(null)
        runBlocking {
            proc.process(
                bitmap = backBitmap,
                path = "aadhaar_back.jpg",
                category = 5,
                isBack = true,
                financialState = FinancialFormState(),
                rewardsState = RewardsFormState(),
                identityState = IdentityFormState(null),
                passportState = PassportFormState(null),
                greenCardState = GreenCardFormState(null),
                aadharCardState = aadharState,
                giftCardState = GiftCardFormState(null),
                panCardState = PanCardFormState(null),
                insuranceState = InsuranceCardFormState(),
                customCardState = CustomCardFormState(null)
            )
            proc.process(
                bitmap = frontBitmap,
                path = "aadhaar_front.jpg",
                category = 5,
                isBack = false,
                financialState = FinancialFormState(),
                rewardsState = RewardsFormState(),
                identityState = IdentityFormState(null),
                passportState = PassportFormState(null),
                greenCardState = GreenCardFormState(null),
                aadharCardState = aadharState,
                giftCardState = GiftCardFormState(null),
                panCardState = PanCardFormState(null),
                insuranceState = InsuranceCardFormState(),
                customCardState = CustomCardFormState(null)
            )
        }

        assertThat(aadharState.uid).isEqualTo("234567890123")
        assertThat(aadharState.holderName).isEqualTo("AARAV KUMAR")
        assertThat(aadharState.address).isEqualTo("S/O: Ramesh Kumar,\n12 MG Road, Bengaluru - 560038")
        assertThat(aadharState.pincode).isEqualTo("560038")
    }
}
