package com.impactflowlabs.cardkeeper.ui.item.logic

import android.graphics.Bitmap
import android.util.Log
import com.google.common.truth.Truth.assertThat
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
import io.mockk.mockk
import io.mockk.mockkStatic
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class ScanResultProcessorTest {

    private lateinit var paymentScanner: PaymentCardScanner
    private lateinit var processor: ScanResultProcessor

    @BeforeEach
    fun setUp() {
        mockkStatic(Log::class)
        every { Log.d(any(), any()) } returns 0
        paymentScanner = mockk()
        processor = ScanResultProcessor(
            paymentScanner = paymentScanner,
            rewardsScanner = mockk(),
            identityScanner = mockk(),
            driverLicenseScanner = mockk(),
            chequeScanner = mockk(),
            passportScanner = mockk(),
            greenCardScanner = mockk(),
            aadharScanner = mockk(),
            panCardScanner = mockk(),
            insuranceCardScanner = mockk()
        )
    }

    private fun runFrontScan(
        details: CardDetails,
        state: FinancialFormState = FinancialFormState()
    ): FinancialFormState {
        val bitmap = mockk<Bitmap>()
        coEvery { paymentScanner.scan(bitmap) } returns details
        runBlocking {
            processor.process(
                bitmap = bitmap,
                path = "front.jpg",
                category = 0,
                isBack = false,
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
        val state = runFrontScan(
            CardDetails(bankName = "CHASE", corporateName = "IMPACTFLOW LABS LLC")
        )
        assertThat(state.accName).isEqualTo("IMPACTFLOW LABS LLC")
        assertThat(state.institution).isEqualTo("CHASE")
    }

    @Test
    fun `personal card leaves account name blank and uses issuer for institution`() {
        val state = runFrontScan(
            CardDetails(bankName = "CHASE", corporateName = "")
        )
        assertThat(state.accName).isEmpty()
        assertThat(state.institution).isEqualTo("CHASE")
    }

    @Test
    fun `existing holder is never overwritten by scan`() {
        val state = FinancialFormState().apply { holder = "USER ENTERED NAME" }
        runFrontScan(CardDetails(ownerName = "JANE DOE", bankName = "CHASE"), state)
        assertThat(state.holder).isEqualTo("USER ENTERED NAME")
    }
}
