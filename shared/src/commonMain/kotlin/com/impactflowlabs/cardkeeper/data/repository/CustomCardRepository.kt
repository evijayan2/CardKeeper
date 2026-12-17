package com.impactflowlabs.cardkeeper.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.impactflowlabs.cardkeeper.Custom_cards
import com.impactflowlabs.cardkeeper.SqlDelightDatabase
import com.impactflowlabs.cardkeeper.data.entity.CustomCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

interface CustomCardRepository {
    fun getAllCustomCards(): Flow<List<CustomCard>>
    suspend fun getCustomCardById(id: Int): CustomCard?
    suspend fun insertCustomCard(customCard: CustomCard): Int
    suspend fun updateCustomCard(customCard: CustomCard)
    suspend fun deleteCustomCard(customCard: CustomCard)
    fun searchCustomCards(query: String): Flow<List<CustomCard>>
}

class CustomCardRepositoryImpl(private val database: SqlDelightDatabase) : CustomCardRepository {
    private val queries = database.customCardQueries
    private val json = Json { ignoreUnknownKeys = true }

    override fun getAllCustomCards(): Flow<List<CustomCard>> {
        return queries.getAllCustomCards()
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { list -> list.map { it.toEntity() } }
    }

    override suspend fun getCustomCardById(id: Int): CustomCard? {
        return queries.getCustomCardById(id.toLong()).executeAsOneOrNull()?.toEntity()
    }

    override suspend fun insertCustomCard(customCard: CustomCard) = kotlinx.coroutines.withContext(Dispatchers.IO) {
        queries.insertCustomCard(
            id = if (customCard.id == 0) null else customCard.id.toLong(),
            title = customCard.title,
            category = customCard.category,
            cardNumber = customCard.cardNumber,
            expiryDate = customCard.expiryDate,
            frontImagePath = customCard.frontImagePath,
            backImagePath = customCard.backImagePath,
            barcode = customCard.barcode,
            barcodeFormat = customCard.barcodeFormat?.toLong(),
            qrCode = customCard.qrCode,
            logoImagePath = customCard.logoImagePath,
            notes = customCard.notes,
            contactNumber = customCard.contactNumber,
            extraImagePaths = customCard.extraImagePaths.takeIf { it.isNotEmpty() }?.let { json.encodeToString(it) },
            name = customCard.name
        )
        database.organizationMetadataQueries.lastInsertRowId().executeAsOne().toInt()
    }

    override suspend fun updateCustomCard(customCard: CustomCard) = kotlinx.coroutines.withContext(Dispatchers.IO) {
        queries.updateCustomCard(
            title = customCard.title,
            category = customCard.category,
            cardNumber = customCard.cardNumber,
            expiryDate = customCard.expiryDate,
            frontImagePath = customCard.frontImagePath,
            backImagePath = customCard.backImagePath,
            barcode = customCard.barcode,
            barcodeFormat = customCard.barcodeFormat?.toLong(),
            qrCode = customCard.qrCode,
            logoImagePath = customCard.logoImagePath,
            notes = customCard.notes,
            contactNumber = customCard.contactNumber,
            extraImagePaths = customCard.extraImagePaths.takeIf { it.isNotEmpty() }?.let { json.encodeToString(it) },
            name = customCard.name,
            id = customCard.id.toLong()
        )
    }

    override suspend fun deleteCustomCard(customCard: CustomCard) = kotlinx.coroutines.withContext(Dispatchers.IO) {
        queries.deleteCustomCard(customCard.id.toLong())
    }

    override fun searchCustomCards(query: String): Flow<List<CustomCard>> {
        return queries.searchCustomCards(query)
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { list -> list.map { it.toEntity() } }
    }

    private fun Custom_cards.toEntity(): CustomCard {
        return CustomCard(
            id = id.toInt(),
            title = title,
            category = category,
            cardNumber = cardNumber,
            expiryDate = expiryDate,
            frontImagePath = frontImagePath,
            backImagePath = backImagePath,
            barcode = barcode,
            barcodeFormat = barcodeFormat?.toInt(),
            qrCode = qrCode,
            logoImagePath = logoImagePath,
            notes = notes,
            contactNumber = contactNumber,
            extraImagePaths = if (extraImagePaths.isNullOrBlank()) emptyList() else try { json.decodeFromString(extraImagePaths) } catch (_: Exception) { emptyList() },
            name = name
        )
    }
}
