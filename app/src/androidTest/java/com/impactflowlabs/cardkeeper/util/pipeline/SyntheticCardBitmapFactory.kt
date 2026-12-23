package com.impactflowlabs.cardkeeper.util.pipeline

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface

data class RenderedCardPair(
    val front: Bitmap,
    val back: Bitmap?
) {
    fun recycle() {
        front.recycle()
        back?.recycle()
    }
}

/**
 * Renders deterministic ISO/IEC 7810 ID-1 (1012x638) synthetic card Bitmaps covering all
 * Schema v2 fields: issuer header, upper-portion cardholder name, optional corporate name,
 * PAN, expiry, mixed-line "Valid Thru MM/YY Security Code NNN", lower-portion support phone,
 * and labeled/unlabeled Amex 4-digit CIDs.
 */
object SyntheticCardBitmapFactory {

    private const val WIDTH = 1012
    private const val HEIGHT = 638

    fun render(testCase: GoldenCardCase): RenderedCardPair {
        val front = renderFront(testCase)
        val back = if (testCase.singleSideLayout) null else renderBack(testCase)
        return RenderedCardPair(front = front, back = back)
    }

    private fun renderFront(testCase: GoldenCardCase): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val (bgColor, textColor, shadowColor) = when (testCase.style) {
            CardStyle.FLAT_PRINTED, CardStyle.LAST4_TRAP, CardStyle.MIXED_LINE_SECURITY_CODE ->
                Triple(Color.rgb(245, 247, 250), Color.rgb(20, 24, 31), null)
            CardStyle.CORPORATE ->
                Triple(Color.rgb(236, 240, 246), Color.rgb(18, 28, 45), null)
            CardStyle.EMBOSSED ->
                Triple(Color.rgb(210, 215, 222), Color.rgb(45, 48, 54), Color.rgb(245, 245, 245))
            CardStyle.DARK_BACKGROUND ->
                Triple(Color.rgb(22, 28, 42), Color.rgb(240, 244, 248), null)
            CardStyle.LOW_LIGHT ->
                Triple(Color.rgb(165, 168, 174), Color.rgb(75, 78, 84), null)
            CardStyle.AMEX_4_DIGIT, CardStyle.UNLABELED_AMEX_CID ->
                Triple(Color.rgb(0, 111, 207), Color.WHITE, null)
        }

        canvas.drawColor(bgColor)

        // 1. Issuer header (top-left, y = 80)
        val issuerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textSize = 40f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(testCase.printedIssuer, 72f, 84f, issuerPaint)

        // 2. Cardholder name in upper_portion (y = 185, ratio ~0.29 <= 0.65)
        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textSize = 36f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(testCase.expectedCardholderName, 72f, 185f, namePaint)

        // 3. Optional corporate name (y = 245)
        if (!testCase.expectedCorporateName.isNullOrBlank()) {
            val corpPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textColor
                textSize = 30f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            canvas.drawText(testCase.expectedCorporateName, 72f, 245f, corpPaint)
        }

        // 4. PAN (y = 355)
        val panPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textSize = 52f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            letterSpacing = 0.06f
        }
        val formattedPan = formatPan(testCase.expectedPan)
        if (shadowColor != null) {
            val shadowPaint = Paint(panPaint).apply { color = shadowColor }
            canvas.drawText(formattedPan, 74f, 358f, shadowPaint)
        }
        canvas.drawText(formattedPan, 72f, 355f, panPaint)

        // 5. Expiry + optional mixed-line Security Code (y = 435)
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textSize = 32f
            typeface = Typeface.SANS_SERIF
        }
        if (testCase.mixedLineLayout) {
            canvas.drawText(
                "Valid Thru ${testCase.expectedExpiry} ${testCase.cvvAnchorLabel} ${testCase.expectedCvv}",
                72f,
                435f,
                metaPaint
            )
        } else {
            canvas.drawText("VALID THRU ${testCase.expectedExpiry}", 72f, 435f, metaPaint)
        }

        // 6. Single-side Amex 4-digit CID (labeled or unlabeled)
        if (testCase.singleSideLayout && !testCase.mixedLineLayout) {
            val cidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textColor
                textSize = 36f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
            val cidText = if (testCase.unlabeledCvv) {
                testCase.expectedCvv
            } else {
                "${testCase.cvvAnchorLabel} ${testCase.expectedCvv}"
            }
            canvas.drawText(cidText, 700f, 265f, cidPaint)

            if (testCase.includeLast4Trap) {
                canvas.drawText(testCase.expectedPan.takeLast(4), 700f, 200f, cidPaint)
            }
        }

        // 7. Customer service phone on single-side cards in lower_portion (y = 565, ratio ~0.88 >= 0.45)
        if (testCase.singleSideLayout) {
            val phonePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textColor
                textSize = 28f
                typeface = Typeface.SANS_SERIF
            }
            canvas.drawText("US ${testCase.expectedCustomerServiceNumber}", 72f, 565f, phonePaint)
        }

        return bitmap
    }

    private fun renderBack(testCase: GoldenCardCase): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val (bgColor, stripColor, cvvColor, footerColor) = when (testCase.style) {
            CardStyle.LOW_LIGHT -> Quad(Color.rgb(140, 142, 148), Color.rgb(198, 200, 204), Color.rgb(70, 72, 76), Color.rgb(55, 57, 62))
            CardStyle.DARK_BACKGROUND -> Quad(Color.rgb(28, 34, 48), Color.rgb(245, 245, 245), Color.BLACK, Color.rgb(230, 234, 240))
            else -> Quad(Color.rgb(232, 236, 242), Color.WHITE, Color.BLACK, Color.rgb(25, 28, 34))
        }

        canvas.drawColor(bgColor)

        // Magnetic stripe
        val magStripePaint = Paint().apply { color = Color.rgb(30, 30, 30) }
        canvas.drawRect(0f, 55f, WIDTH.toFloat(), 165f, magStripePaint)

        // Signature + CVV strip
        val stripPaint = Paint().apply { color = stripColor }
        canvas.drawRect(60f, 230f, 920f, 330f, stripPaint)

        val cvvPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = cvvColor
            textSize = 42f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText("${testCase.cvvAnchorLabel} ${testCase.expectedCvv}", 480f, 296f, cvvPaint)

        if (testCase.includeLast4Trap) {
            val trapPaint = Paint(cvvPaint).apply { textSize = 38f }
            canvas.drawText(testCase.expectedPan.takeLast(4), 110f, 296f, trapPaint)
        }

        // Customer service phone in lower_portion (y = 510, ratio ~0.80 >= 0.45)
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = footerColor
            textSize = 30f
            typeface = Typeface.SANS_SERIF
        }
        canvas.drawText("Customer Service: ${testCase.expectedCustomerServiceNumber}", 68f, 510f, footerPaint)

        return bitmap
    }

    private data class Quad(val a: Int, val b: Int, val c: Int, val d: Int)

    private fun formatPan(pan: String): String {
        return if (pan.length == 15) {
            "${pan.substring(0, 4)} ${pan.substring(4, 10)} ${pan.substring(10, 15)}"
        } else {
            pan.chunked(4).joinToString(" ")
        }
    }
}
