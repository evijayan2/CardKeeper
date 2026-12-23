package com.impactflowlabs.cardkeeper.util.pipeline

import android.content.Context
import com.impactflowlabs.cardkeeper.pipeline.ExtractionSpec
import com.impactflowlabs.cardkeeper.pipeline.PipelineJsonParser
import java.io.FileNotFoundException

/**
 * Loads and validates a bundled declarative extraction pipeline JSON asset from `assets/`.
 */
internal fun loadAssetPipelineSpec(context: Context, assetPath: String): ExtractionSpec {
    val rawJson = try {
        context.assets.open(assetPath).bufferedReader().use { it.readText() }
    } catch (e: FileNotFoundException) {
        throw IllegalStateException("Missing required asset: assets/$assetPath", e)
    }
    return PipelineJsonParser.parse(rawJson)
}
