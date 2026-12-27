package com.impactflowlabs.cardkeeper.util

import kotlinx.serialization.json.Json

/** Shared permissive JSON configuration for stored records, backups and local caches. */
val KardsJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}
