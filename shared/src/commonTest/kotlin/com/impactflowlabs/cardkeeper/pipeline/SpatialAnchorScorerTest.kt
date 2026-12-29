package com.impactflowlabs.cardkeeper.pipeline

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SpatialAnchorScorerTest {

    @Test
    fun `same-line keyword hit returns maximum score of 1_0`() {
        val line = OcrLineBox("ID: 2345 6789 0123", left = 20, top = 100, right = 300, bottom = 124)
        val score = SpatialAnchorScorer.scoreAnchor(
            candidateLine = line,
            allLines = listOf(line),
            keywords = listOf("id:")
        )
        assertEquals(1.0, score)
    }

    @Test
    fun `left same-row and above x-aligned anchors score higher than distant lines`() {
        val candidate = OcrLineBox("2345 6789 0123", left = 140, top = 100, right = 340, bottom = 120)
        val leftAnchor = OcrLineBox("Aadhaar", left = 20, top = 100, right = 130, bottom = 120)
        val aboveAnchor = OcrLineBox("Government of India", left = 135, top = 70, right = 340, bottom = 90)
        val distantAnchor = OcrLineBox("Aadhaar", left = 135, top = 0, right = 340, bottom = 20)

        val leftScore = SpatialAnchorScorer.scoreAnchor(
            candidateLine = candidate,
            allLines = listOf(leftAnchor, candidate),
            keywords = listOf("aadhaar"),
            preferredDirections = listOf("LEFT"),
            maxDistanceRatio = 2.5
        )
        val aboveScore = SpatialAnchorScorer.scoreAnchor(
            candidateLine = candidate,
            allLines = listOf(aboveAnchor, candidate),
            keywords = listOf("government of india"),
            preferredDirections = listOf("ABOVE"),
            maxDistanceRatio = 2.5
        )
        val distantScore = SpatialAnchorScorer.scoreAnchor(
            candidateLine = candidate,
            allLines = listOf(distantAnchor, candidate),
            keywords = listOf("aadhaar"),
            preferredDirections = listOf("ABOVE"),
            maxDistanceRatio = 2.5
        )

        assertTrue(leftScore > 0.7)
        assertTrue(aboveScore > 0.7)
        assertEquals(0.0, distantScore)
    }

    @Test
    fun `gracefully returns zero when lines, keywords, or maxDistanceRatio are empty or invalid`() {
        val candidate = OcrLineBox("2345 6789 0123", left = 10, top = 10, right = 100, bottom = 30)
        assertEquals(0.0, SpatialAnchorScorer.scoreAnchor(candidate, emptyList(), listOf("aadhaar")))
        assertEquals(0.0, SpatialAnchorScorer.scoreAnchor(candidate, listOf(candidate), emptyList()))
        assertEquals(0.0, SpatialAnchorScorer.scoreAnchor(candidate, listOf(candidate), listOf("aadhaar"), maxDistanceRatio = 0.0))
    }

    @Test
    fun `computeTotalScore combines weights accurately`() {
        val weights = AnchorScoringWeights(
            regexWeight = 0.30,
            checksumWeight = 0.45,
            anchorWeight = 0.25,
            minAutoFillScore = 0.75
        )
        assertEquals(1.0, SpatialAnchorScorer.computeTotalScore(true, true, 1.0, weights), 1e-9)
        assertEquals(0.75, SpatialAnchorScorer.computeTotalScore(true, true, 0.0, weights), 1e-9)
        assertEquals(0.55, SpatialAnchorScorer.computeTotalScore(true, false, 1.0, weights), 1e-9)
    }

    @Test
    fun `computeTotalScore renormalizes regex and anchor weights when checksum is not applicable`() {
        val weights = AnchorScoringWeights() // regex=0.30, checksum=0.45, anchor=0.25, minAutoFillScore=0.75
        assertEquals(1.0, SpatialAnchorScorer.computeTotalScore(true, false, 1.0, weights, checksumApplicable = false), 1e-9)
        assertTrue(SpatialAnchorScorer.computeTotalScore(true, false, 0.6, weights, checksumApplicable = false) >= weights.minAutoFillScore)
        assertTrue(SpatialAnchorScorer.computeTotalScore(true, false, 0.0, weights, checksumApplicable = false) < weights.minAutoFillScore)
        assertEquals(0.0, SpatialAnchorScorer.computeTotalScore(true, false, 1.0, AnchorScoringWeights(0.0, 0.45, 0.0, 0.75), checksumApplicable = false))
    }
}
