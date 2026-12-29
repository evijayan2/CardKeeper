package com.impactflowlabs.cardkeeper.util

import com.impactflowlabs.cardkeeper.data.entity.Passport
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PassportExportUtilsTest {
    @Test
    fun `export image paths include front back and every visa page in order`() {
        val passport = Passport(
            passportNumber = "P123",
            countryCode = "US",
            frontImagePath = "/passport/front.enc",
            backImagePath = "/passport/back.enc",
            extraImagePaths = listOf("/passport/visa-1.enc", "/passport/visa-2.enc")
        )

        assertEquals(
            listOf(
                "Front" to "/passport/front.enc",
                "Back" to "/passport/back.enc",
                "Visa / Stamping Page 1" to "/passport/visa-1.enc",
                "Visa / Stamping Page 2" to "/passport/visa-2.enc"
            ),
            passportExportImagePaths(passport)
        )
    }

    @Test
    fun `export image paths omit empty image paths`() {
        val passport = Passport(
            passportNumber = "P123",
            countryCode = "US",
            frontImagePath = " ",
            extraImagePaths = listOf("", "/passport/visa-1.enc")
        )

        assertEquals(
            listOf("Visa / Stamping Page 1" to "/passport/visa-1.enc"),
            passportExportImagePaths(passport)
        )
    }

    @Test
    fun `extra export image paths omit blank paths and number remaining pages`() {
        val passport = Passport(
            passportNumber = "P123",
            countryCode = "US",
            frontImagePath = "/passport/front.enc",
            backImagePath = "/passport/back.enc",
            extraImagePaths = listOf(" ", "/passport/visa-1.enc", "", "/passport/visa-2.enc")
        )

        assertEquals(
            listOf(
                "Visa / Stamping Page 1" to "/passport/visa-1.enc",
                "Visa / Stamping Page 2" to "/passport/visa-2.enc"
            ),
            passportExtraExportImagePaths(passport)
        )
    }
}
