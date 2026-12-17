package com.impactflowlabs.cardkeeper.data.entity

import kotlinx.serialization.Serializable

@Serializable
data class CustomCard(
    val id: Int = 0,
    val title: String, // e.g., India Ration Card, Voter ID
    val category: String, // e.g., Government, Personal, etc.
    val cardNumber: String, // Card or Document Number
    val expiryDate: String? = null,
    val frontImagePath: String? = null,
    val backImagePath: String? = null,
    val barcode: String? = null,
    val barcodeFormat: Int? = null,
    val qrCode: String? = null,
    val logoImagePath: String? = null,
    val notes: String? = null,
    val contactNumber: String? = null,
    val extraImagePaths: List<String> = emptyList(),
    val name: String? = null
)

/**
 * The four high-level categories a custom card can belong to. These map 1:1 to the Home tabs,
 * so a custom card is displayed under the tab matching its selected category.
 */
object CustomCardCategories {
    const val FINANCE = "Finance"
    const val IDENTITY = "Identity"
    const val TRAVEL = "Travel"
    const val REWARDS = "Rewards"

    val all = listOf(FINANCE, IDENTITY, TRAVEL, REWARDS)

    /** Maps legacy/free-text category values onto the four supported categories. */
    fun normalize(value: String?): String =
        when (value?.trim()?.lowercase()) {
            "identity", "government", "personal" -> IDENTITY
            "travel", "passport", "passports", "pio", "oci", "visa", "visas" -> TRAVEL
            "rewards", "reward", "membership" -> REWARDS
            else -> FINANCE
        }

    /** Home tab index: 0=Finance, 1=Identity, 2=Travel, 3=Rewards. */
    fun tabIndex(value: String?): Int =
        when (normalize(value)) {
            IDENTITY -> 1
            TRAVEL -> 2
            REWARDS -> 3
            else -> 0
        }
}
