package com.impactflowlabs.cardkeeper.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.impactflowlabs.cardkeeper.Passports
import com.impactflowlabs.cardkeeper.SqlDelightDatabase
import com.impactflowlabs.cardkeeper.data.entity.Passport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class PassportRepository(private val database: SqlDelightDatabase) {
    private val queries = database.passportQueries
    private val json = Json { ignoreUnknownKeys = true }

    val allPassports: Flow<List<Passport>> = queries.getAllPassports()
        .asFlow()
        .mapToList(Dispatchers.IO)
        .map { list -> list.map { it.toEntity() } }

    fun getPassport(id: Int): Flow<Passport?> = queries.getPassport(id.toLong())
        .asFlow()
        .mapToOneOrNull(Dispatchers.IO)
        .map { it?.toEntity() }

    suspend fun insert(passport: Passport) = kotlinx.coroutines.withContext(Dispatchers.IO) {
        queries.insert(
            id = if (passport.id == 0) null else passport.id.toLong(),
            passportNumber = passport.passportNumber,
            countryCode = passport.countryCode,
            surname = passport.surname,
            givenNames = passport.givenNames,
            nationality = passport.nationality,
            dob = passport.dob,
            placeOfBirth = passport.placeOfBirth,
            sex = passport.sex,
            dateOfIssue = passport.dateOfIssue,
            dateOfExpiry = passport.dateOfExpiry,
            authority = passport.authority,
            endorsements = passport.endorsements,
            frontImagePath = passport.frontImagePath,
            backImagePath = passport.backImagePath,
            extraImagePaths = if (passport.extraImagePaths.isEmpty()) null else json.encodeToString(passport.extraImagePaths),
            fatherName = passport.fatherName,
            motherName = passport.motherName,
            spouseName = passport.spouseName,
            address = passport.address,
            placeOfIssue = passport.placeOfIssue,
            fileNumber = passport.fileNumber
        )
        database.organizationMetadataQueries.lastInsertRowId().executeAsOne().toInt()
    }

    suspend fun update(passport: Passport) = kotlinx.coroutines.withContext(Dispatchers.IO) {
        queries.update(
            passportNumber = passport.passportNumber,
            countryCode = passport.countryCode,
            surname = passport.surname,
            givenNames = passport.givenNames,
            nationality = passport.nationality,
            dob = passport.dob,
            placeOfBirth = passport.placeOfBirth,
            sex = passport.sex,
            dateOfIssue = passport.dateOfIssue,
            dateOfExpiry = passport.dateOfExpiry,
            authority = passport.authority,
            endorsements = passport.endorsements,
            frontImagePath = passport.frontImagePath,
            backImagePath = passport.backImagePath,
            extraImagePaths = if (passport.extraImagePaths.isEmpty()) null else json.encodeToString(passport.extraImagePaths),
            fatherName = passport.fatherName,
            motherName = passport.motherName,
            spouseName = passport.spouseName,
            address = passport.address,
            placeOfIssue = passport.placeOfIssue,
            fileNumber = passport.fileNumber,
            id = passport.id.toLong()
        )
    }

    suspend fun delete(passport: Passport) = kotlinx.coroutines.withContext(Dispatchers.IO) {
        queries.delete(passport.id.toLong())
    }

    fun searchPassports(query: String): Flow<List<Passport>> {
        return queries.searchPassports(query)
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { list -> list.map { it.toEntity() } }
    }

    private fun Passports.toEntity(): Passport {
        return Passport(
            id = id.toInt(),
            passportNumber = passportNumber,
            countryCode = countryCode,
            surname = surname,
            givenNames = givenNames,
            nationality = nationality,
            dob = dob,
            placeOfBirth = placeOfBirth,
            sex = sex,
            dateOfIssue = dateOfIssue,
            dateOfExpiry = dateOfExpiry,
            authority = authority,
            endorsements = endorsements,
            frontImagePath = frontImagePath,
            backImagePath = backImagePath,
            extraImagePaths = if (extraImagePaths.isNullOrBlank()) emptyList() else try { json.decodeFromString(extraImagePaths) } catch (e: Exception) { emptyList() },
            fatherName = fatherName,
            motherName = motherName,
            spouseName = spouseName,
            address = address,
            placeOfIssue = placeOfIssue,
            fileNumber = fileNumber
        )
    }
}
