package com.simohypers.limusic.expect.ui

import android.graphics.Paint
import android.graphics.text.TextRunShaper
import com.simohypers.limusic.composeapp.R
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.ui.theme.AppFont
import com.simohypers.limusic.ui.theme.Appearance
import com.simohypers.limusic.ui.theme.ThemePreset
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

/** The two fonts behind every text: the numbers' own, and MiSans, which its licence wants unchanged. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class XrnzicFontTest {
    /** One mark for each glyph [text] is drawn with: h for the numbers' font, m for MiSans, ? for any other. */
    private fun drawn(text: String): String {
        val context = RuntimeEnvironment.getApplication()
        val size = { id: Int -> context.resources.openRawResource(id).use { it.readBytes().size } }
        val marks = mapOf(size(R.font.xrn_hand) to 'h', size(R.font.misans_vf) to 'm')
        val paint = Paint().apply { typeface = handTypeface(context, 400, 330) }
        val glyphs = TextRunShaper.shapeTextRun(text, 0, text.length, 0, text.length, 0f, 0f, false, paint)
        return (0 until glyphs.glyphCount()).map { marks[glyphs.getFont(it).buffer.capacity()] ?: '?' }.joinToString("")
    }

    @Test
    fun numbersAreHandwrittenAndWordsAreMiSans() {
        assertEquals("hhhh", drawn("3:45"))
        assertEquals("hhhhhhhh", drawn("1,250.75"))
        assertEquals("mmmm", drawn("Song"))
        assertEquals("mmmmhh", drawn("At: 7."))
    }

    @Test
    fun aVietnameseTitleIsMiSansThroughout() {
        val title = "Đừng Làm Trái Tim Anh Đau"
        assertEquals("m".repeat(title.length), drawn(title))
    }

    @Test
    fun onlyTheDefaultsAreOurs() {
        val plain = Appearance()
        assertEquals("MISANS" to "MISANS", plain.bodyFont to plain.headingFont)
        assertEquals(AppFont.OUTFIT, ThemePreset.NEON.body)
        // A font picked before this one came stays picked.
        val picked = Appearance.parse("""{"fontBody":"OXANIUM"}""", DataStoreManager.THEME_COLOR_DEFAULT, "")
        assertEquals("OXANIUM" to "MISANS", picked.bodyFont to picked.headingFont)
    }
}
