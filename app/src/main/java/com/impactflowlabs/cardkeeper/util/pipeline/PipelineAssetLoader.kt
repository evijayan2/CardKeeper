package com.impactflowlabs.cardkeeper.util.pipeline

import android.content.Context
import com.impactflowlabs.cardkeeper.pack.RegionPackParser
import com.impactflowlabs.cardkeeper.pipeline.ExtractionSpec
import com.impactflowlabs.cardkeeper.pipeline.PipelineJsonParser
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import java.io.FileNotFoundException

/**
 * Loads and validates a bundled declarative extraction pipeline from either a standalone
 * pack document type JSON (`packs/<packId>/<typeId>.json`) or a legacy pipeline JSON.
 */
internal fun loadAssetPipelineSpec(context: Context, assetPath: String): ExtractionSpec {
    val rawJson = try {
        context.assets.open(assetPath).bufferedReader().use { it.readText() }
    } catch (e: FileNotFoundException) {
        throw IllegalStateException("Missing required asset: assets/$assetPath", e)
    }
    return parsePipelineSpecFromAssetJson(rawJson)
}

/**
 * Parses an [ExtractionSpec] from either a standalone Region Pack document type JSON
 * (declaring `typeId` + `extractions`) or a raw pipeline envelope (`schemaVersion` + `extractions`).
 */
internal fun parsePipelineSpecFromAssetJson(rawJson: String): ExtractionSpec {
    val root: JsonObject = Json.parseToJsonElement(rawJson).jsonObject
    if ("typeId" in root) {
        val doc = RegionPackParser.parseDocumentType("pack", rawJson)
        val extractions = doc.extractions
            ?: throw IllegalStateException("Document type '${doc.typeId}' has no extractions block.")
        val envelope = buildJsonObject {
            put("schemaVersion", JsonPrimitive(doc.extractionSchemaVersion))
            put("extractions", extractions)
        }
        return PipelineJsonParser.parse(envelope.toString())
    }
    return PipelineJsonParser.parse(rawJson)
}
