package com.impactflowlabs.cardkeeper.util

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.impactflowlabs.cardkeeper.data.repository.AadharCardRepository
import com.impactflowlabs.cardkeeper.data.repository.CustomCardRepository
import com.impactflowlabs.cardkeeper.data.repository.FinancialRepository
import com.impactflowlabs.cardkeeper.data.repository.GiftCardRepository
import com.impactflowlabs.cardkeeper.data.repository.GreenCardRepository
import com.impactflowlabs.cardkeeper.data.repository.IdentityRepository
import com.impactflowlabs.cardkeeper.data.repository.InsuranceCardRepository
import com.impactflowlabs.cardkeeper.data.repository.PanCardRepository
import com.impactflowlabs.cardkeeper.data.repository.PassportRepository
import com.impactflowlabs.cardkeeper.data.repository.RewardCardRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class ImageMigrationManagerTest {

    @Test
    fun `performMigrationLocked propagates repository failures and does not mark completion`() {
        val context = mockk<Context>(relaxed = true)
        val prefs = mockk<SharedPreferences>(relaxed = true)
        val editor = mockk<SharedPreferences.Editor>(relaxed = true)
        every { context.getSharedPreferences("app_meta", Context.MODE_PRIVATE) } returns prefs
        every { prefs.edit() } returns editor
        val failingFinancialRepository = mockk<FinancialRepository>()
        every { failingFinancialRepository.allAccounts } returns flow {
            throw IllegalStateException("database unavailable")
        }
        val manager = ImageMigrationManager(
            context = context,
            financialRepository = failingFinancialRepository,
            identityRepository = mockk<IdentityRepository>(relaxed = true),
            passportRepository = mockk<PassportRepository>(relaxed = true),
            greenCardRepository = mockk<GreenCardRepository>(relaxed = true),
            aadharCardRepository = mockk<AadharCardRepository>(relaxed = true),
            insuranceCardRepository = mockk<InsuranceCardRepository>(relaxed = true),
            giftCardRepository = mockk<GiftCardRepository>(relaxed = true),
            panCardRepository = mockk<PanCardRepository>(relaxed = true),
            rewardCardRepository = mockk<RewardCardRepository>(relaxed = true),
            customCardRepository = mockk<CustomCardRepository>(relaxed = true)
        )

        mockkStatic(Log::class)
        try {
            every { Log.i(any(), any()) } returns 0
            every { Log.w(any(), any<String>()) } returns 0
            assertThrows<IllegalStateException> {
                runBlocking { manager.performMigrationLocked() }
            }
        } finally {
            unmockkStatic(Log::class)
        }
        verify(exactly = 0) { editor.putBoolean("image_migration_complete", true) }
    }
}
