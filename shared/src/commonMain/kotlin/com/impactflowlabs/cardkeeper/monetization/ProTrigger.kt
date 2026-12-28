package com.impactflowlabs.cardkeeper.monetization

/**
 * Contextual reasons that open the Kards Pro paywall (KARDS-304), ordered by priority:
 * 2nd concurrent Region Pack, 11th saved card, selective PDF export, multi-region export.
 */
enum class ProTrigger(val headline: String, val body: String) {
    SECOND_REGION_PACK(
        headline = "Unlock more regions with Kards Pro",
        body = "Free includes global plus one active region pack. Pro unlocks every region pack."
    ),
    CARD_LIMIT(
        headline = "Save unlimited cards with Kards Pro",
        body = "Free stores up to 10 cards. Pro removes the card limit and keeps every card editable."
    ),
    SELECTIVE_PDF_EXPORT(
        headline = "Choose pages to export with Kards Pro",
        body = "Pro lets you select the exact pages and images to include in an exported PDF."
    ),
    MULTI_REGION_EXPORT(
        headline = "Export multiple regions with Kards Pro",
        body = "Free exports one region per backup. Pro exports all selected regions in one file."
    )
}
