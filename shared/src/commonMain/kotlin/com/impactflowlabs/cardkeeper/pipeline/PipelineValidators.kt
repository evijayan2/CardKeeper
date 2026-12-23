package com.impactflowlabs.cardkeeper.pipeline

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

object RegexExtractor {
    fun extractAll(text: String, step: PipelineStep.RegexMatch): List<String> {
        val regex = Regex(step.pattern)
        val stripRegex = step.strip?.let { Regex(it) }
        return regex.findAll(text)
            .map { match ->
                val value = match.value
                if (stripRegex != null) value.replace(stripRegex, "") else value
            }
            .filter { it.isNotEmpty() }
            .toList()
    }
}

object ValidateEvaluator {
    fun isValid(candidate: String, step: PipelineStep.Validate): Boolean {
        return when (step.rule.lowercase()) {
            "luhn" -> LuhnValidator.isValid(candidate)
            "regex" -> {
                val pattern = step.pattern
                    ?: throw UnsupportedPipelineException("Validate rule 'regex' requires a pattern.")
                Regex(pattern).matches(candidate)
            }
            else -> throw UnsupportedPipelineException("Unsupported validate rule: '${step.rule}'.")
        }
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
                val refValue = extractedFields[step.refField] ?: return false
                if (refValue.length < step.length || step.length <= 0) return false
                candidate == refValue.takeLast(step.length)
            }
            else -> throw UnsupportedPipelineException("Unsupported reject_if rule: '${step.rule}'.")
        }
    }
}
