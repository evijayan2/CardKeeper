package com.impactflowlabs.cardkeeper.pipeline

class CircularPipelineDependencyException(message: String) : Exception(message)

/**
 * Topologically orders field pipelines so any field referenced via [PipelineStep.RejectIf.refField],
 * [PipelineStep.BinLookup.refField], or [PipelineStep.Validate.refField] executes before dependent
 * fields, regardless of JSON key ordering.
 */
object PipelineDependencySorter {

    fun sort(extractions: Map<String, FieldPipeline>): List<String> {
        val fields = extractions.keys.toList()
        val inDegree = mutableMapOf<String, Int>().apply {
            fields.forEach { put(it, 0) }
        }
        val dependents = mutableMapOf<String, MutableList<String>>().apply {
            fields.forEach { put(it, mutableListOf()) }
        }

        for ((fieldId, pipeline) in extractions) {
            val allSteps = pipeline.steps + (pipeline.fallback?.fallbackSteps.orEmpty())
            val refs = allSteps.mapNotNull { step ->
                when (step) {
                    is PipelineStep.RejectIf -> step.refField
                    is PipelineStep.BinLookup -> step.refField
                    is PipelineStep.Validate -> step.refField
                    else -> null
                }
            }.distinct()

            for (ref in refs) {
                if (ref == fieldId) {
                    throw CircularPipelineDependencyException(
                        "Field '$fieldId' cannot reference itself."
                    )
                }
                if (ref in extractions) {
                    dependents.getValue(ref).add(fieldId)
                    inDegree[fieldId] = inDegree.getValue(fieldId) + 1
                }
            }
        }

        val queue = ArrayDeque<String>()
        fields.filter { inDegree.getValue(it) == 0 }.forEach { queue.addLast(it) }

        val ordered = mutableListOf<String>()
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            ordered.add(current)
            for (next in dependents.getValue(current)) {
                val remaining = inDegree.getValue(next) - 1
                inDegree[next] = remaining
                if (remaining == 0) {
                    queue.addLast(next)
                }
            }
        }

        if (ordered.size != fields.size) {
            throw CircularPipelineDependencyException(
                "Circular refField dependency detected among extraction pipelines."
            )
        }

        return ordered
    }
}
