package com.impactflowlabs.cardkeeper.billing

import com.android.billingclient.api.BillingClient
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class BillingFailureReasonTest {

    @Test
    fun `Play response codes map to normalized failure reasons`() {
        assertThat(billingFailureReasonFor(BillingClient.BillingResponseCode.BILLING_UNAVAILABLE))
            .isEqualTo(BillingFailureReason.STORE_UNAVAILABLE)
        assertThat(billingFailureReasonFor(BillingClient.BillingResponseCode.FEATURE_NOT_SUPPORTED))
            .isEqualTo(BillingFailureReason.STORE_UNAVAILABLE)
        assertThat(billingFailureReasonFor(BillingClient.BillingResponseCode.NETWORK_ERROR))
            .isEqualTo(BillingFailureReason.NETWORK_ERROR)
        assertThat(billingFailureReasonFor(BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE))
            .isEqualTo(BillingFailureReason.SERVICE_ERROR)
        assertThat(billingFailureReasonFor(BillingClient.BillingResponseCode.SERVICE_DISCONNECTED))
            .isEqualTo(BillingFailureReason.SERVICE_ERROR)
        assertThat(billingFailureReasonFor(BillingClient.BillingResponseCode.ITEM_UNAVAILABLE))
            .isEqualTo(BillingFailureReason.ITEM_UNAVAILABLE)
        assertThat(billingFailureReasonFor(BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED))
            .isEqualTo(BillingFailureReason.ITEM_ALREADY_OWNED)
        assertThat(billingFailureReasonFor(BillingClient.BillingResponseCode.USER_CANCELED))
            .isEqualTo(BillingFailureReason.USER_CANCELED)
        assertThat(billingFailureReasonFor(BillingClient.BillingResponseCode.DEVELOPER_ERROR))
            .isEqualTo(BillingFailureReason.BILLING_ERROR)
        assertThat(billingFailureReasonFor(BillingClient.BillingResponseCode.OK))
            .isEqualTo(BillingFailureReason.BILLING_ERROR)
    }
}
