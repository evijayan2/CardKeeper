package com.impactflowlabs.cardkeeper.util

/**
 * Installs [passphrase] in memory without touching Keystore or preferences so instrumentation
 * tests can bypass authentication. Debug builds only; release builds exclude this file.
 */
internal fun KeyManager.installTestPassphrase(passphrase: String) {
    synchronized(this) {
        cachedPassphrase?.fill(0)
        cachedPassphrase = passphrase.toByteArray()
    }
}
