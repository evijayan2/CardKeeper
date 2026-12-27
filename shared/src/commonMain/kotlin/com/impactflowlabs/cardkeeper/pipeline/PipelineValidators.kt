package com.impactflowlabs.cardkeeper.pipeline

import kotlin.concurrent.Volatile

private const val MAX_REGEX_CACHE_SIZE = 64

private data class RegexKey(val pattern: String, val ignoreCase: Boolean)

/**
 * Pure-Kotlin bounded LRU cache for compiled regexes using copy-on-write immutable map swaps.
 * Cache hits only update a per-entry access stamp (no map allocation); misses copy the small
 * snapshot and evict the single least-recently-used entry (never flush the whole cache).
 * Concurrent misses can race and drop one newly compiled entry (benign: it is simply recompiled),
 * but never corrupt the map, observe a partially built map, or throw
 * `ConcurrentModificationException` without JVM-only APIs in `commonMain`.
 */
internal class BoundedRegexLruCache(private val maxSize: Int = MAX_REGEX_CACHE_SIZE) {
    init {
        require(maxSize > 0) { "maxSize must be positive" }
    }

    private class Entry(val regex: Regex) {
        @Volatile
        var lastUsed: Long = 0L
    }

    private val stampCounter = AtomicStampCounter()

    @Volatile
    private var cache: Map<RegexKey, Entry> = emptyMap()

    private fun nextStamp(): Long = stampCounter.next()

    fun get(pattern: String, ignoreCase: Boolean = false): Regex {
        val key = RegexKey(pattern, ignoreCase)
        val current = cache
        current[key]?.let { hit ->
            // Monotonic atomic stamps guarantee hit recency updates never duplicate/regress
            // across concurrent readers, while the volatile map swap remains benign on miss.
            hit.lastUsed = nextStamp()
            return hit.regex
        }

        val compiled = if (ignoreCase) Regex(pattern, RegexOption.IGNORE_CASE) else Regex(pattern)
        val next = LinkedHashMap<RegexKey, Entry>(minOf(current.size + 1, maxSize))
        if (current.size + 1 > maxSize && current.isNotEmpty()) {
            var oldestKey: RegexKey? = null
            var oldestStamp = Long.MAX_VALUE
            current.forEach { (k, entry) ->
                if (entry.lastUsed < oldestStamp) {
                    oldestStamp = entry.lastUsed
                    oldestKey = k
                }
            }
            current.forEach { (k, entry) ->
                if (k != oldestKey) next[k] = entry
            }
        } else {
            current.forEach { (k, entry) -> if (k != key) next[k] = entry }
        }
        next[key] = Entry(compiled).also { it.lastUsed = nextStamp() }
        cache = next
        return compiled
    }

    internal fun size(): Int = cache.size
    internal fun containsPattern(pattern: String, ignoreCase: Boolean = false): Boolean =
        RegexKey(pattern, ignoreCase) in cache
}

private object CompiledRegexCache {
    private val lru = BoundedRegexLruCache(MAX_REGEX_CACHE_SIZE)
    fun get(pattern: String, ignoreCase: Boolean = false): Regex = lru.get(pattern, ignoreCase)
}

object LuhnValidator {
    fun isValid(rawDigits: String): Boolean {
        if (rawDigits.length !in 13..19 || !rawDigits.all { it.isDigit() }) {
            return false
        }
        var sum = 0
        var shouldDouble = false
        for (i in rawDigits.length - 1 downTo 0) {
            var digit = rawDigits[i] - '0'
            if (shouldDouble) {
                digit *= 2
                if (digit > 9) digit -= 9
            }
            sum += digit
            shouldDouble = !shouldDouble
        }
        return sum % 10 == 0
    }
}

/**
 * Validates 9-digit US ABA routing transit numbers using the standard
 * 3*(d0+d3+d6) + 7*(d1+d4+d7) + (d2+d5+d8) mod 10 == 0 checksum.
 */
object AbaRoutingValidator {
    fun isValid(rawDigits: String): Boolean {
        if (rawDigits.length != 9 || !rawDigits.all { it.isDigit() }) {
            return false
        }
        val d = IntArray(9) { rawDigits[it] - '0' }
        val checksum = 3 * (d[0] + d[3] + d[6]) +
            7 * (d[1] + d[4] + d[7]) +
            (d[2] + d[5] + d[8])
        return checksum % 10 == 0
    }
}

/**
 * Resolves card scheme from PAN using longest-prefix-first matching so specific BIN ranges
 * (e.g., Discover 6011 / 622126-622925) win deterministically over shorter overlapping prefixes
 * (e.g., RuPay 60 / UnionPay 62).
 */
object BinLookupEvaluator {

    private data class BinRule(
        val scheme: String,
        val start: Long,
        val end: Long,
        val prefixLength: Int,
        val declarationOrder: Int
    )

    private data class CompiledRanges(
        val source: Map<String, List<String>>,
        val rules: List<BinRule>
    )

    @Volatile
    private var lastCompiled: CompiledRanges? = null

    fun resolve(cardNumber: String, ranges: Map<String, List<String>>): String? {
        val digits = cardNumber.filter { it.isDigit() }
        if (digits.isEmpty()) return null

        val sortedRules = getCompiledRules(ranges)
        for (rule in sortedRules) {
            if (digits.length < rule.prefixLength) continue
            val prefixNum = digits.substring(0, rule.prefixLength).toLongOrNull() ?: continue
            if (prefixNum in rule.start..rule.end) {
                return rule.scheme
            }
        }
        return null
    }

    private fun getCompiledRules(ranges: Map<String, List<String>>): List<BinRule> {
        val cached = lastCompiled
        if (cached != null && cached.source == ranges) {
            return cached.rules
        }

        val compiled = mutableListOf<BinRule>()
        var order = 0
        for ((scheme, specs) in ranges) {
            for (rawSpec in specs) {
                val trimmed = rawSpec.trim()
                if (trimmed.isEmpty()) continue
                if ("-" in trimmed) {
                    val parts = trimmed.split("-", limit = 2)
                    val startStr = parts[0].trim()
                    val endStr = parts[1].trim()
                    val startVal = startStr.toLongOrNull() ?: continue
                    val endVal = endStr.toLongOrNull() ?: continue
                    if (startStr.length == endStr.length && startVal <= endVal) {
                        compiled.add(BinRule(scheme, startVal, endVal, startStr.length, order++))
                    }
                } else {
                    val exactVal = trimmed.toLongOrNull() ?: continue
                    compiled.add(BinRule(scheme, exactVal, exactVal, trimmed.length, order++))
                }
            }
        }

        // Longest prefix wins; ties preserve JSON declaration order
        val sortedRules = compiled.sortedWith(
            compareByDescending<BinRule> { it.prefixLength }.thenBy { it.declarationOrder }
        )
        lastCompiled = CompiledRanges(ranges, sortedRules)
        return sortedRules
    }
}

object RegexExtractor {
    fun extractAll(text: String, step: PipelineStep.RegexMatch): List<String> {
        val patterns = step.resolvedPatterns()
        if (patterns.isEmpty()) return emptyList()

        val stripRegex = step.strip?.let { CompiledRegexCache.get(it) }
        val normalizedLookup = step.normalizeMap.entries.associate { (k, v) -> k.uppercase() to v }

        val results = linkedSetOf<String>()
        for (pat in patterns) {
            val regex = CompiledRegexCache.get(pat, step.caseInsensitive)
            for (match in regex.findAll(text)) {
                val raw = if (step.captureGroup in 1 until match.groupValues.size) {
                    match.groupValues[step.captureGroup]
                } else {
                    match.value
                }
                var candidate = if (stripRegex != null) raw.replace(stripRegex, "") else raw
                candidate = candidate.trim()
                if (candidate.isEmpty()) continue

                if (step.minDigits != null || step.maxDigits != null) {
                    val digitCount = candidate.count { it.isDigit() }
                    if (step.minDigits != null && digitCount < step.minDigits) continue
                    if (step.maxDigits != null && digitCount > step.maxDigits) continue
                }

                val mapped = normalizedLookup[candidate.uppercase()] ?: candidate
                results.add(mapped)
            }
        }
        return results.toList()
    }
}

object ValidateEvaluator {
    private val WHITESPACE_REGEX = Regex("\\s+")
    private val CHECKSUM_RULES = setOf("luhn", "aba_routing", "verhoeff")

    fun isChecksumRule(rule: String): Boolean = rule.lowercase() in CHECKSUM_RULES

    /**
     * Validates [candidate] against [step], optionally applying bounded checksum-gated
     * OCR character repair when [PipelineStep.Validate.ocrRepair] is enabled.
     * Returns the accepted (possibly repaired) value or `null` when validation fails.
     */
    fun evaluateWithRepair(
        candidate: String,
        step: PipelineStep.Validate,
        extractedFields: Map<String, String> = emptyMap()
    ): String? {
        val validator: (String) -> Boolean = when (step.rule.lowercase()) {
            "luhn" -> { value -> LuhnValidator.isValid(value) }
            "aba_routing" -> { value -> AbaRoutingValidator.isValid(value) }
            "verhoeff" -> { value -> VerhoeffValidator.isValid(value, step.minLength ?: VerhoeffValidator.DEFAULT_MIN_LENGTH, step.maxLength) }
            "regex" -> {
                val pattern = step.pattern
                    ?: throw UnsupportedPipelineException("Validate rule 'regex' requires a pattern.")
                val compiled = CompiledRegexCache.get(pattern)
                val matcher: (String) -> Boolean = { value -> compiled.matches(value) }
                matcher
            }
            "length_by_type" -> { value -> matchesLengthByType(value, step, extractedFields) }
            "text_constraints" -> { value -> matchesTextConstraints(value, step) }
            else -> throw UnsupportedPipelineException("Unsupported validate rule: '${step.rule}'.")
        }

        val repair = step.ocrRepair
        return if (repair != null && repair.enabled) {
            if (!isChecksumRule(step.rule)) {
                throw UnsupportedPipelineException("ocrRepair requires a checksum rule, not '${step.rule}'.")
            }
            OcrRepairEngine.repairAndValidate(candidate, repair, validator)
        } else if (validator(candidate)) candidate else null
    }

    fun isValid(
        candidate: String,
        step: PipelineStep.Validate,
        extractedFields: Map<String, String> = emptyMap()
    ): Boolean = evaluateWithRepair(candidate, step, extractedFields) != null

    private fun matchesLengthByType(
        candidate: String,
        step: PipelineStep.Validate,
        extractedFields: Map<String, String>
    ): Boolean {
        val scheme = step.refField?.let { extractedFields[it] }
        val expectedLen = if (scheme != null) {
            step.lengths.entries.firstOrNull { it.key.equals(scheme, ignoreCase = true) }?.value
                ?: step.defaultLength
        } else {
            step.defaultLength
        }
        return if (expectedLen != null) candidate.length == expectedLen else candidate.length in 3..4
    }

    private fun matchesTextConstraints(candidate: String, step: PipelineStep.Validate): Boolean {
        val trimmed = candidate.trim()
        if (step.minLength != null && trimmed.length < step.minLength) return false
        if (step.maxLength != null && trimmed.length > step.maxLength) return false
        if (step.noDigits && trimmed.any { it.isDigit() }) return false
        val words = trimmed.split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
        if (step.minWords != null && words.size < step.minWords) return false
        if (step.maxWords != null && words.size > step.maxWords) return false
        return true
    }
}

object RejectIfEvaluator {
    fun shouldReject(
        candidate: String,
        step: PipelineStep.RejectIf,
        extractedFields: Map<String, String>
    ): Boolean {
        return when (step.rule.lowercase()) {
            "equals_suffix" -> {
                val refField = step.refField ?: return false
                val refValue = extractedFields[refField] ?: return false
                if (refValue.length < step.length || step.length <= 0) return false
                candidate == refValue.takeLast(step.length)
            }

            "equals_field" -> {
                val refField = step.refField ?: return false
                val refValue = extractedFields[refField] ?: return false
                val candDigits = candidate.filter { it.isDigit() }
                val refDigits = refValue.filter { it.isDigit() }
                if (candDigits.isNotEmpty() && refDigits.isNotEmpty()) {
                    candDigits == refDigits || (refDigits.contains(candDigits) && candDigits.length >= 12)
                } else {
                    candidate.equals(refValue, ignoreCase = true)
                }
            }

            "matches_any" -> {
                step.patterns.any { pat -> CompiledRegexCache.get(pat, step.caseInsensitive).containsMatchIn(candidate) }
            }

            "substring_of", "contained_in" -> {
                val refField = step.refField ?: return false
                val refValue = extractedFields[refField] ?: return false
                val candDigits = candidate.filter { it.isDigit() }
                val refDigits = refValue.filter { it.isDigit() }
                if (candDigits.isNotEmpty() && refDigits.isNotEmpty()) {
                    refDigits.contains(candDigits)
                } else {
                    refValue.contains(candidate, ignoreCase = step.caseInsensitive)
                }
            }

            else -> throw UnsupportedPipelineException("Unsupported reject_if rule: '${step.rule}'.")
        }
    }
}
