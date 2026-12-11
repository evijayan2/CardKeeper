package com.impactflowlabs.cardkeeper.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.impactflowlabs.cardkeeper.Identity_documents
import com.impactflowlabs.cardkeeper.SqlDelightDatabase
import com.impactflowlabs.cardkeeper.data.entity.DocumentType
import com.impactflowlabs.cardkeeper.data.entity.IdentityDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class IdentityRepository(private val database: SqlDelightDatabase) {
    private val queries = database.identityDocumentQueries

    val allDocuments: Flow<List<IdentityDocument>> = queries.getAllDocuments()
        .asFlow()
        .mapToList(Dispatchers.IO)
        .map { list -> list.map { it.toEntity() } }

    fun getExpiringDocuments(now: Long, futureDate: Long): Flow<List<IdentityDocument>> {
        return queries.getExpiringDocuments(now.toString(), futureDate.toString())
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { list -> list.map { it.toEntity() } }
    }

    suspend fun getDocumentById(id: Int): IdentityDocument? {
        return queries.getDocumentById(id.toLong()).executeAsOneOrNull()?.toEntity()
    }

    suspend fun insertDocument(doc: IdentityDocument) = kotlinx.coroutines.withContext(Dispatchers.IO) {
        queries.insertDocument(
            id = if (doc.id == 0) null else doc.id.toLong(),
            type = doc.type.name,
            country = doc.country,
            docNumber = doc.docNumber,
            holderName = doc.holderName,
            issueDate = doc.issueDate,
            expiryDate = doc.expiryDate,
            issuingAuthority = doc.issuingAuthority,
            metadata = doc.metadata,
            frontImagePath = doc.frontImagePath,
            backImagePath = doc.backImagePath,
            state = doc.state,
            address = doc.address,
            dob = doc.dob,
            sex = doc.sex,
            eyeColor = doc.eyeColor,
            height = doc.height,
            licenseClass = doc.licenseClass,
            restrictions = doc.restrictions,
            endorsements = doc.endorsements
        )
        database.organizationMetadataQueries.lastInsertRowId().executeAsOne().toInt()
    }

    suspend fun updateDocument(doc: IdentityDocument) = kotlinx.coroutines.withContext(Dispatchers.IO) {
        queries.updateDocument(
            type = doc.type.name,
            country = doc.country,
            docNumber = doc.docNumber,
            holderName = doc.holderName,
            issueDate = doc.issueDate,
            expiryDate = doc.expiryDate,
            issuingAuthority = doc.issuingAuthority,
            metadata = doc.metadata,
            frontImagePath = doc.frontImagePath,
            backImagePath = doc.backImagePath,
            state = doc.state,
            address = doc.address,
            dob = doc.dob,
            sex = doc.sex,
            eyeColor = doc.eyeColor,
            height = doc.height,
            licenseClass = doc.licenseClass,
            restrictions = doc.restrictions,
            endorsements = doc.endorsements,
            id = doc.id.toLong()
        )
    }

    suspend fun deleteDocument(doc: IdentityDocument) = kotlinx.coroutines.withContext(Dispatchers.IO) {
        queries.deleteDocument(doc.id.toLong())
    }

    fun searchDocuments(query: String): Flow<List<IdentityDocument>> {
        return queries.searchDocuments(query)
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { list -> list.map { it.toEntity() } }
    }

    private fun Identity_documents.toEntity(): IdentityDocument {
        return IdentityDocument(
            id = id.toInt(),
            type = DocumentType.valueOf(type),
            country = country,
            docNumber = docNumber,
            holderName = holderName,
            issueDate = issueDate,
            expiryDate = expiryDate,
            issuingAuthority = issuingAuthority,
            metadata = metadata,
            frontImagePath = frontImagePath,
            backImagePath = backImagePath,
            state = state,
            address = address,
            dob = dob,
            sex = sex,
            eyeColor = eyeColor,
            height = height,
            licenseClass = licenseClass,
            restrictions = restrictions,
            endorsements = endorsements
        )
    }
}
