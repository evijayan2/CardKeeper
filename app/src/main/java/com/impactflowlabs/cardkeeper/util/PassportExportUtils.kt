package com.impactflowlabs.cardkeeper.util

import com.impactflowlabs.cardkeeper.data.entity.Passport

internal fun passportExportImagePaths(passport: Passport): List<Pair<String, String>> = buildList {
    passport.frontImagePath?.takeIf(String::isNotBlank)?.let { add("Front" to it) }
    passport.backImagePath?.takeIf(String::isNotBlank)?.let { add("Back" to it) }
    passport.extraImagePaths.filter(String::isNotBlank).forEachIndexed { index, path ->
        add("Visa / Stamping Page ${index + 1}" to path)
    }
}
