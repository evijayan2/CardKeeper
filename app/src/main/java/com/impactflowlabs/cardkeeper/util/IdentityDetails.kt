package com.impactflowlabs.cardkeeper.util

import android.graphics.Bitmap

data class IdentityDetails(
        val docNumber: String = "",
        val name: String = "",
        val firstName: String = "",
        val lastName: String = "",
        val dob: String = "",
        val expiryDate: String = "",
        val rawText: String = "",
        val capturedImage: Bitmap? = null,
        val state: String = "",
        val address: String = "",
        val sex: String = "",
        val eyeColor: String = "",
        val height: String = "",
        val licenseClass: String = "",
        val restrictions: String = "",
        val endorsements: String = "",
        val issueDate: String = "",
        val issuingAuthority: String = "",
        val country: String = "",
        val countryOfBirth: String = "",
        val residentSince: String = "",
        val category: String = "",
        val uscisNumber: String = "",
        val isMrzData: Boolean = false // True if data was parsed from MRZ (highest precedence)
)
