package com.impactflowlabs.cardkeeper.security

/**
 * Security tier governing password/passphrase validation rules across the app.
 */
enum class PasswordTier {
    /** App Fallback Master Password protecting the vault's 32-byte VMK. */
    FALLBACK_MASTER,

    /** Encrypted backup export passphrase (`.zip` v1 / `.kards` v2). */
    BACKUP,

    /** Shared PDF user password (softer floor with non-blocking strength tips). */
    PDF_EXPORT
}

/**
 * Qualitative strength bucket displayed in password strength indicators.
 */
enum class PasswordStrength(val label: String, val progress: Float) {
    WEAK("Weak", 0.25f),
    FAIR("Fair", 0.50f),
    GOOD("Good", 0.75f),
    STRONG("Strong", 1.0f)
}

/**
 * Outcome of validating a password against a [PasswordTier].
 *
 * @property isValid Whether the password satisfies mandatory requirements for the tier.
 * @property errorMessage Blocking validation error when [isValid] is `false`.
 * @property warningMessage Optional non-blocking guidance (e.g., weak PDF password tip).
 * @property strength Qualitative strength estimate for UI feedback.
 */
data class PasswordValidationResult(
    val isValid: Boolean,
    val errorMessage: String? = null,
    val warningMessage: String? = null,
    val strength: PasswordStrength = PasswordStrength.WEAK
)

/**
 * Single source of truth for password/passphrase validation and strength scoring.
 *
 * Strict tiers ([PasswordTier.FALLBACK_MASTER], [PasswordTier.BACKUP]) accept either:
 * - A passphrase of at least 12 characters with varied characters (NIST SP 800-63B friendly), OR
 * - A complex password of at least 8 characters with a letter, digit, and symbol.
 *
 * [PasswordTier.PDF_EXPORT] enforces a softer 6-character minimum and warns when weak/fair.
 */
object PasswordPolicy {
    const val STRICT_MIN_LENGTH: Int = 8
    const val PASSPHRASE_MIN_LENGTH: Int = 12
    const val PDF_MIN_LENGTH: Int = 6
    const val MAX_LENGTH: Int = 256
    private const val MIN_UNIQUE_CHARS_FOR_PASSPHRASE: Int = 3

    const val ZERO_SERVER_WARNING: String =
        "Kards has no servers or cloud accounts. If you forget this fallback password and lose device keystore access, your encrypted vault cannot be recovered."

    private val COMMON_WEAK_PASSWORDS: Set<String> = setOf(
        "password", "password1", "password1!", "password12", "password123",
        "password123!", "p@ssword", "p@ssw0rd", "passw0rd!", "qwerty",
        "qwerty123", "qwerty123!", "123456", "12345678", "123456789",
        "1234567890", "123456789012", "letmein", "letmein1!", "admin123",
        "admin123!", "welcome1!", "iloveyou", "abc12345!", "changeme",
        "changeme1!", "kards123", "kards123!", "cardkeeper", "cardkeeper1!"
    )

    private const val STRICT_REQUIREMENT_ERROR =
        "Use at least $PASSPHRASE_MIN_LENGTH characters, or $STRICT_MIN_LENGTH+ with a letter, number, and symbol."

    private const val PDF_WEAK_WARNING =
        "Tip: Use $PASSPHRASE_MIN_LENGTH+ characters or mix letters, numbers, and symbols for stronger PDF protection."

    /** Validates [password] against the requirements of [tier]. */
    fun validate(password: String, tier: PasswordTier): PasswordValidationResult {
        val strength = assessStrength(password)
        if (password.isBlank()) {
            return PasswordValidationResult(false, "Password cannot be empty.", strength = PasswordStrength.WEAK)
        }
        if (password.length > MAX_LENGTH) {
            return PasswordValidationResult(false, "Password must be at most $MAX_LENGTH characters.", strength = strength)
        }
        return when (tier) {
            PasswordTier.FALLBACK_MASTER, PasswordTier.BACKUP -> validateStrict(password, strength)
            PasswordTier.PDF_EXPORT -> validatePdfExport(password, strength)
        }
    }

    /** Validates both [password] and its [confirmation] entry for creation/update flows. */
    fun validateConfirmation(
        password: String,
        confirmation: String,
        tier: PasswordTier
    ): PasswordValidationResult {
        val result = validate(password, tier)
        if (!result.isValid) return result
        return if (password != confirmation) {
            result.copy(isValid = false, errorMessage = "Passwords do not match.")
        } else {
            result
        }
    }

    /** Computes a deterministic [PasswordStrength] score without storing or logging the input. */
    fun assessStrength(password: String): PasswordStrength {
        if (password.isBlank()) return PasswordStrength.WEAK
        val normalized = password.trim().lowercase()
        if (normalized in COMMON_WEAK_PASSWORDS || isLowEntropy(password)) {
            return PasswordStrength.WEAK
        }
        val variety = countCharacterClasses(password)
        val score = lengthScore(password.length) + varietyBonus(variety, password.length)
        return when {
            score >= 4 -> PasswordStrength.STRONG
            score == 3 -> PasswordStrength.GOOD
            score == 2 -> PasswordStrength.FAIR
            else -> PasswordStrength.WEAK
        }
    }

    private fun validateStrict(password: String, strength: PasswordStrength): PasswordValidationResult {
        val normalized = password.trim().lowercase()
        if (normalized in COMMON_WEAK_PASSWORDS || isLowEntropy(password)) {
            return PasswordValidationResult(
                isValid = false,
                errorMessage = "Choose a less common password with more variety.",
                strength = PasswordStrength.WEAK
            )
        }
        val meetsPassphrase = password.length >= PASSPHRASE_MIN_LENGTH &&
            password.trim().toSet().size >= MIN_UNIQUE_CHARS_FOR_PASSPHRASE
        val meetsComplex = password.length >= STRICT_MIN_LENGTH && hasCoreComplexity(password)
        return if (meetsPassphrase || meetsComplex) {
            PasswordValidationResult(isValid = true, strength = strength)
        } else {
            PasswordValidationResult(
                isValid = false,
                errorMessage = STRICT_REQUIREMENT_ERROR,
                strength = strength
            )
        }
    }

    private fun validatePdfExport(password: String, strength: PasswordStrength): PasswordValidationResult {
        if (password.length < PDF_MIN_LENGTH) {
            return PasswordValidationResult(
                isValid = false,
                errorMessage = "PDF password must be at least $PDF_MIN_LENGTH characters.",
                strength = strength
            )
        }
        val warning = if (strength == PasswordStrength.WEAK || strength == PasswordStrength.FAIR) {
            PDF_WEAK_WARNING
        } else {
            null
        }
        return PasswordValidationResult(
            isValid = true,
            warningMessage = warning,
            strength = strength
        )
    }

    private fun hasCoreComplexity(password: String): Boolean =
        password.any { it.isLetter() } &&
            password.any { it.isDigit() } &&
            password.any { isSymbol(it) }

    private fun isSymbol(ch: Char): Boolean = !ch.isLetterOrDigit() && !ch.isWhitespace()

    private fun countCharacterClasses(password: String): Int {
        var classes = 0
        if (password.any { it.isLowerCase() }) classes++
        if (password.any { it.isUpperCase() }) classes++
        if (password.any { it.isDigit() }) classes++
        if (password.any { isSymbol(it) }) classes++
        if (password.any { it.isWhitespace() } && password.trim().contains(' ')) classes++
        return classes
    }

    private fun lengthScore(length: Int): Int = when {
        length >= 16 -> 3
        length >= PASSPHRASE_MIN_LENGTH -> 2
        length >= STRICT_MIN_LENGTH -> 1
        else -> 0
    }

    private fun varietyBonus(classes: Int, length: Int): Int = when {
        classes >= 4 -> 2
        classes >= 3 && length >= STRICT_MIN_LENGTH -> 1
        classes >= 2 && length >= PASSPHRASE_MIN_LENGTH -> 1
        else -> 0
    }

    private fun isLowEntropy(password: String): Boolean {
        val trimmed = password.trim()
        return trimmed.length >= 4 && trimmed.toSet().size < 3
    }
}
