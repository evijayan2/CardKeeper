package com.impactflowlabs.cardkeeper.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.impactflowlabs.cardkeeper.Reward_cards
import com.impactflowlabs.cardkeeper.SqlDelightDatabase
import com.impactflowlabs.cardkeeper.data.entity.AccountType
import com.impactflowlabs.cardkeeper.data.entity.RewardCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface RewardCardRepository {
    fun getAllRewardCards(): Flow<List<RewardCard>>
    suspend fun getRewardCardById(id: Int): RewardCard?
    suspend fun insertRewardCard(rewardCard: RewardCard): Int
    suspend fun updateRewardCard(rewardCard: RewardCard)
    suspend fun deleteRewardCard(rewardCard: RewardCard)
    fun searchRewardCards(query: String): Flow<List<RewardCard>>
}

class RewardCardRepositoryImpl(private val database: SqlDelightDatabase) : RewardCardRepository {
    private val queries = database.rewardCardQueries

    override fun getAllRewardCards(): Flow<List<RewardCard>> {
        return queries.getAllRewardCards()
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { list -> list.map { it.toEntity() } }
    }

    override suspend fun getRewardCardById(id: Int): RewardCard? {
        return queries.getRewardCardById(id.toLong()).executeAsOneOrNull()?.toEntity()
    }

    override suspend fun insertRewardCard(rewardCard: RewardCard) = kotlinx.coroutines.withContext(Dispatchers.IO) {
        queries.insertRewardCard(
            id = if (rewardCard.id == 0) null else rewardCard.id.toLong(),
            name = rewardCard.name,
            type = rewardCard.type.name,
            barcode = rewardCard.barcode,
            barcodeFormat = rewardCard.barcodeFormat?.toLong(),
            linkedPhoneNumber = rewardCard.linkedPhoneNumber,
            frontImagePath = rewardCard.frontImagePath,
            backImagePath = rewardCard.backImagePath,
            logoImagePath = rewardCard.logoImagePath,
            notes = rewardCard.notes
        )
        database.organizationMetadataQueries.lastInsertRowId().executeAsOne().toInt()
    }

    override suspend fun updateRewardCard(rewardCard: RewardCard) = kotlinx.coroutines.withContext(Dispatchers.IO) {
        queries.updateRewardCard(
            name = rewardCard.name,
            type = rewardCard.type.name,
            barcode = rewardCard.barcode,
            barcodeFormat = rewardCard.barcodeFormat?.toLong(),
            linkedPhoneNumber = rewardCard.linkedPhoneNumber,
            frontImagePath = rewardCard.frontImagePath,
            backImagePath = rewardCard.backImagePath,
            logoImagePath = rewardCard.logoImagePath,
            notes = rewardCard.notes,
            id = rewardCard.id.toLong()
        )
    }

    override suspend fun deleteRewardCard(rewardCard: RewardCard) = kotlinx.coroutines.withContext(Dispatchers.IO) {
        queries.deleteRewardCard(rewardCard.id.toLong())
    }

    override fun searchRewardCards(query: String): Flow<List<RewardCard>> {
        return queries.searchRewardCards(query)
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { list -> list.map { it.toEntity() } }
    }

    private fun Reward_cards.toEntity(): RewardCard {
        return RewardCard(
            id = id.toInt(),
            name = name,
            type = AccountType.valueOf(type),
            barcode = barcode,
            barcodeFormat = barcodeFormat?.toInt(),
            linkedPhoneNumber = linkedPhoneNumber,
            frontImagePath = frontImagePath,
            backImagePath = backImagePath,
            logoImagePath = logoImagePath,
            notes = notes
        )
    }
}
