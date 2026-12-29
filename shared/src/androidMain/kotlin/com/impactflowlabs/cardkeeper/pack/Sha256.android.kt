package com.impactflowlabs.cardkeeper.pack

import java.security.MessageDigest

/** Android JVM implementation of SHA-256 hex digest using [MessageDigest]. */
actual fun sha256Hex(bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    val hexChars = CharArray(digest.size * 2)
    val alphabet = "0123456789abcdef"
    for (i in digest.indices) {
        val v = digest[i].toInt() and 0xFF
        hexChars[i * 2] = alphabet[v ushr 4]
        hexChars[i * 2 + 1] = alphabet[v and 0x0F]
    }
    return String(hexChars)
}
