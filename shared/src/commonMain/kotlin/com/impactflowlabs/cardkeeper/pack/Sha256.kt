package com.impactflowlabs.cardkeeper.pack

/** Computes the lowercase hexadecimal SHA-256 digest of [bytes]. */
expect fun sha256Hex(bytes: ByteArray): String
