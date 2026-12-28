package com.impactflowlabs.cardkeeper.data.backup

/**
 * Backup failure categories whose copy is safe to show in the UI. Unexpected exceptions
 * (I/O, JSON, SQLCipher, and similar) stay unwrapped so internals never reach the screen.
 */
enum class BackupUserFailure(val userMessage: String) {
    INCORRECT_PASSWORD_OR_CORRUPT("Incorrect backup password or corrupted backup file."),
    INPUT_STREAM_UNAVAILABLE("Cannot open file stream"),
    OUTPUT_STREAM_UNAVAILABLE("Cannot open output file stream"),
    EMPTY_PASSPHRASE("Backup passphrase must not be empty"),
    NOT_V2_ARCHIVE("Input is not a valid .kards v2 archive"),
    UNKNOWN_REGION_PACK("Backup contains an unknown region pack."),
    INVALID_DOCUMENT_FIELDS("Backup contains invalid document field data."),
    INVALID_SCHEMA_SNAPSHOT("Backup contains an invalid document schema snapshot."),
    ARCHIVE_TOO_LARGE("Backup archive exceeds the maximum allowed size."),
    METADATA_TOO_LARGE("Backup metadata entry exceeds the maximum allowed size."),
    IMAGE_ENTRY_TOO_LARGE("Backup image entry exceeds the maximum allowed size."),
    MISSING_DATA_JSON("Invalid Backup: Missing data.json"),
    FILE_TOO_SHORT("Invalid backup file (too short)"),
    IMAGE_RESOLVE_FAILED("Unable to resolve an image for backup"),
    IMAGE_MISSING("An image file is missing from backup"),
    IMAGE_DECRYPT_FAILED("Unable to decrypt an image for backup"),
    DUPLICATE_IMAGE_NAME("Duplicate image name in backup"),
    DOCUMENT_IMAGE_RESOLVE_FAILED("Unable to resolve a document image for backup"),
    DOCUMENT_IMAGE_MISSING("A document image file is missing from backup"),
    DUPLICATE_DOCUMENT_IMAGE_NAME("Duplicate document image name in backup"),
    DOCUMENT_IMAGE_DECRYPT_FAILED("Unable to decrypt a document image for backup")
}

/** A backup error with a user-safe [failure]; the UI maps it without reading message text. */
class BackupUserException(
    val failure: BackupUserFailure,
    cause: Throwable? = null
) : Exception(failure.userMessage, cause)
