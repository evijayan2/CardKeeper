package com.impactflowlabs.cardkeeper.data.model

import kotlinx.serialization.Serializable

@Serializable
data class OrganizationAssignment(
    val itemType: String,
    val itemId: Int,
    val folderName: String? = null,
    val tags: List<String> = emptyList()
)
