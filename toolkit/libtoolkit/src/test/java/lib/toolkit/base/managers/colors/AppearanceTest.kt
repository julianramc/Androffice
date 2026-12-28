package lib.toolkit.base.managers.colors

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppearanceTest {

    @Test
    fun `it comes back as it was kept`() {
        val chosen = Appearance(Appearance.Mode.DARK, Appearance.Accent.VIOLET, Appearance.Dark.GRAPHITE)
        assertEquals(chosen, Appearance.decode(chosen.encode()))
    }

    @Test
    fun `what isn't known is as at first`() {
        assertEquals(Appearance(), Appearance.decode(""))
        assertEquals(Appearance(accent = Appearance.Accent.GREEN), Appearance.decode("mode=NEW\naccent=GREEN\nnonsense"))
    }

    @Test
    fun `as at first nothing is changed`() = assertTrue(AppPalette.of(Appearance(), system = null).isEmpty())

    @Test
    fun `words can be read on every colour and every colour on its background`() {
        for (accent in Appearance.Accent.entries - Appearance.Accent.BLUE) for (dark in Appearance.Dark.entries) {
            val palette = AppPalette.of(Appearance(accent = accent, dark = dark), SYSTEM)
            val primary = palette.getValue(Role.PRIMARY)
            val onPrimary = palette.getValue(Role.ON_PRIMARY)
            assertTrue("$accent light", contrast(primary.light!!, onPrimary.light!!) >= 4.5)
            assertTrue("$accent dark", contrast(primary.dark!!, onPrimary.dark!!) >= 4.5)
            assertTrue("$accent on white", contrast(primary.light!!, palette[Role.BACKGROUND]?.light ?: WHITE) >= 4.5)
            assertTrue("$accent on $dark", contrast(primary.dark!!, palette[Role.SURFACE]?.dark ?: 0xFF161616.toInt()) >= 4.5)
            assertTrue("$accent bar", contrast(palette.getValue(Role.BOTTOM_BAR).light!!, WHITE) >= 4.5)
        }
    }

    @Test
    fun `graphite changes only the dark screen`() {
        val palette = AppPalette.of(Appearance(dark = Appearance.Dark.GRAPHITE), system = null)
        assertTrue(palette.values.all { it.light == null })
        assertTrue(palette.getValue(Role.BACKGROUND).dark!! != BLACK)
        // The bars stand out from what is behind them
        assertTrue(luminance(palette.getValue(Role.SURFACE).dark!!) > luminance(palette.getValue(Role.BACKGROUND).dark!!))
    }

    @Test
    fun `the phone's colours are used where it has them`() {
        val chosen = Appearance(accent = Appearance.Accent.SYSTEM)
        assertEquals(SYSTEM.primaryLight, AppPalette.of(chosen, SYSTEM).getValue(Role.PRIMARY).light)
        assertTrue(AppPalette.of(chosen, system = null).isEmpty())
        // Pure black stays black
        assertNull(AppPalette.of(chosen, SYSTEM)[Role.BACKGROUND]?.dark)
        assertEquals(SYSTEM.darkBackground, AppPalette.of(chosen.copy(dark = Appearance.Dark.GRAPHITE), SYSTEM).getValue(Role.BACKGROUND).dark)
    }

    private companion object {
        const val WHITE = -1
        const val BLACK = 0xFF shl 24
        val SYSTEM = SystemColors(
            primaryLight = 0xFF465D91.toInt(), primaryDark = 0xFFAFC6FF.toInt(), onPrimaryDark = 0xFF152E60.toInt(), barLight = 0xFF2D4678.toInt(),
            tintLight = 0xFFEEF0FF.toInt(), lightBackground = 0xFFFDFBFF.toInt(), backdropLight = 0xFFF1F0F7.toInt(),
            darkBackground = 0xFF1A1B20.toInt(), darkSurface = 0xFF2F3036.toInt()
        )
    }
}
