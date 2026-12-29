package com.impactflowlabs.cardkeeper.data.model

data class SearchResult(
        val id: String,
        val title: String,
        val subtitle: String,
        val type: String, // "Finance", "Identity", "Passport", "Rewards"
        val originalType: String?, // e.g., "CREDIT_CARD", "DRIVER_LICENSE"
        val iconRes: Int? = null,
        val logoUrl: String? = null,
        val secondaryText: String? = null,
        val expiryDate: String? = null,
        val recordId: String? = null,
        val category: String? = null
)
