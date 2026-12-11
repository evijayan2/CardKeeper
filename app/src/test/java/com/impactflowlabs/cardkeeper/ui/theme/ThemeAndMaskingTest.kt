package com.impactflowlabs.cardkeeper.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.ui.common.formatMaskedValue
import com.impactflowlabs.cardkeeper.ui.common.selectContrastInk
import org.junit.jupiter.api.Test

class ThemeAndMaskingTest {

    @Test
    fun `light color scheme applies Deep Slate and Emerald Trust palette`() {
        assertThat(LightColorScheme.background).isEqualTo(Color(0xFFF6F8FA))
        assertThat(LightColorScheme.surface).isEqualTo(Color(0xFFFFFFFF))
        assertThat(LightColorScheme.surfaceVariant).isEqualTo(Color(0xFFEBEEF2))
        assertThat(LightColorScheme.primary).isEqualTo(Color(0xFF1E3A5F))
        assertThat(LightColorScheme.onPrimary).isEqualTo(Color(0xFFFFFFFF))
        assertThat(LightColorScheme.secondary).isEqualTo(Color(0xFF0D7A5F))
        assertThat(LightColorScheme.tertiary).isEqualTo(Color(0xFF0D7A5F))
        assertThat(LightColorScheme.onBackground).isEqualTo(Color(0xFF0F172A))
        assertThat(LightColorScheme.onSurface).isEqualTo(Color(0xFF0F172A))
        assertThat(LightColorScheme.onSurfaceVariant).isEqualTo(Color(0xFF475569))
        assertThat(LightColorScheme.error).isEqualTo(Color(0xFFB91C1C))
        assertThat(LightColorScheme.outline).isEqualTo(Color(0xFFE2E8F0))
    }

    @Test
    fun `dark color scheme applies Deep Slate and Emerald Trust palette`() {
        assertThat(DarkColorScheme.background).isEqualTo(Color(0xFF0B0F17))
        assertThat(DarkColorScheme.surface).isEqualTo(Color(0xFF151C28))
        assertThat(DarkColorScheme.surfaceVariant).isEqualTo(Color(0xFF1E2736))
        assertThat(DarkColorScheme.primary).isEqualTo(Color(0xFF7DD3FC))
        assertThat(DarkColorScheme.onPrimary).isEqualTo(Color(0xFF082F49))
        assertThat(DarkColorScheme.secondary).isEqualTo(Color(0xFF34D399))
        assertThat(DarkColorScheme.tertiary).isEqualTo(Color(0xFF34D399))
        assertThat(DarkColorScheme.onBackground).isEqualTo(Color(0xFFF1F5F9))
        assertThat(DarkColorScheme.onSurface).isEqualTo(Color(0xFFF1F5F9))
        assertThat(DarkColorScheme.onSurfaceVariant).isEqualTo(Color(0xFF94A3B8))
        assertThat(DarkColorScheme.error).isEqualTo(Color(0xFFF87171))
        assertThat(DarkColorScheme.outline).isEqualTo(Color(0xFF263244))
    }

    @Test
    fun `typography defines all 6 Material 3 roles and CardNumberTextStyle`() {
        assertThat(Typography.headlineMedium.fontSize).isEqualTo(28.sp)
        assertThat(Typography.headlineMedium.lineHeight).isEqualTo(36.sp)

        assertThat(Typography.titleLarge.fontSize).isEqualTo(22.sp)
        assertThat(Typography.titleLarge.lineHeight).isEqualTo(28.sp)
        assertThat(Typography.titleLarge.fontWeight).isEqualTo(FontWeight.SemiBold)

        assertThat(Typography.titleSmall.fontSize).isEqualTo(14.sp)
        assertThat(Typography.titleSmall.lineHeight).isEqualTo(20.sp)
        assertThat(Typography.titleSmall.fontWeight).isEqualTo(FontWeight.SemiBold)
        assertThat(Typography.titleSmall.letterSpacing).isEqualTo(0.1.sp)

        assertThat(Typography.bodyLarge.fontSize).isEqualTo(16.sp)
        assertThat(Typography.bodyLarge.lineHeight).isEqualTo(24.sp)

        assertThat(Typography.bodySmall.fontSize).isEqualTo(12.sp)
        assertThat(Typography.bodySmall.lineHeight).isEqualTo(16.sp)

        assertThat(Typography.labelMedium.fontSize).isEqualTo(12.sp)
        assertThat(Typography.labelMedium.lineHeight).isEqualTo(16.sp)
        assertThat(Typography.labelMedium.fontWeight).isEqualTo(FontWeight.Medium)

        assertThat(CardNumberTextStyle.fontFamily).isEqualTo(FontFamily.Monospace)
        assertThat(CardNumberTextStyle.fontSize).isEqualTo(20.sp)
        assertThat(CardNumberTextStyle.fontWeight).isEqualTo(FontWeight.SemiBold)
        assertThat(CardNumberTextStyle.lineHeight).isEqualTo(28.sp)
        assertThat(CardNumberTextStyle.letterSpacing).isEqualTo(1.5.sp)
    }

    @Test
    fun `selectContrastInk chooses high-contrast ink based on luminance`() {
        assertThat(selectContrastInk(Color(0xFF1E3A5F))).isEqualTo(Color.White)
        assertThat(selectContrastInk(Color(0xFFF8F9FA))).isEqualTo(Color(0xFF0F172A))
        assertThat(selectContrastInk(Color.Transparent)).isEqualTo(Color(0xFF0F172A))
        assertThat(selectContrastInk(Color.Unspecified)).isEqualTo(Color(0xFF0F172A))
    }

    @Test
    fun `formatMaskedValue masks long numbers, short secrets, and blank strings safely`() {
        assertThat(formatMaskedValue("4111222233334444")).isEqualTo("•••• •••• •••• 4444")
        assertThat(formatMaskedValue("4111 2222 3333 4444")).isEqualTo("•••• •••• •••• 4444")
        assertThat(formatMaskedValue("12345")).isEqualTo("• 2345")
        assertThat(formatMaskedValue("1234")).isEqualTo("••••")
        assertThat(formatMaskedValue("123")).isEqualTo("•••")
        assertThat(formatMaskedValue("")).isEqualTo("")
        assertThat(formatMaskedValue("   ")).isEqualTo("")
    }
}
