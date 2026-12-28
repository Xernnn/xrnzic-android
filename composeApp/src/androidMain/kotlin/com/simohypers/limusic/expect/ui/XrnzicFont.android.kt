package com.simohypers.limusic.expect.ui

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.FontFamily as DeviceFamily
import android.graphics.fonts.FontStyle as DeviceStyle
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.AndroidFont
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontLoadingStrategy
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.simohypers.limusic.composeapp.R
import android.graphics.fonts.Font as DeviceFont

/*
 * The numbers' font (xrn_hand.ttf: figures and the marks that go with them) is asked first; MiSans, as
 * Xiaomi made it, stands behind it for everything else, and the phone's own fonts behind both, for
 * Japanese and the rest. MiSans' licence allows no changed copy, so never merge the two files.
 * Android keeps a comma, full stop or colon in the font of the character before it: handwritten after a
 * figure, MiSans after a word.
 */

/** Each weight and where MiSans has it on its own axis. */
private val Weights =
    listOf(FontWeight.Normal to 330, FontWeight.Medium to 380, FontWeight.SemiBold to 520, FontWeight.Bold to 630, FontWeight.ExtraBold to 700)

/** Before Android 10 a font can't be put in front of another, so the numbers are MiSans too. */
@OptIn(ExperimentalTextApi::class)
actual val XrnzicFont: FontFamily =
    FontFamily(
        Weights.map { (weight, wght) ->
            if (Build.VERSION.SDK_INT >= 29) {
                HandFont(weight, wght)
            } else {
                Font(R.font.misans_vf, weight, variationSettings = FontVariation.Settings(FontVariation.weight(wght)))
            }
        },
    )

@OptIn(ExperimentalTextApi::class)
private class HandFont(
    override val weight: FontWeight,
    val wght: Int,
) : AndroidFont(FontLoadingStrategy.Blocking, Loader, FontVariation.Settings()) {
    override val style = FontStyle.Normal

    private object Loader : TypefaceLoader {
        override fun loadBlocking(
            context: Context,
            font: AndroidFont,
        ): Typeface? = (font as HandFont).let { if (Build.VERSION.SDK_INT >= 29) handTypeface(context, it.weight.weight, it.wght) else null }

        override suspend fun awaitLoad(
            context: Context,
            font: AndroidFont,
        ): Typeface? = loadBlocking(context, font)
    }
}

@RequiresApi(29)
internal fun handTypeface(
    context: Context,
    weight: Int,
    wght: Int,
): Typeface {
    fun family(id: Int) =
        DeviceFamily
            .Builder(
                DeviceFont
                    .Builder(context.resources, id)
                    .setFontVariationSettings("'wght' $wght")
                    .setWeight(weight)
                    .build(),
            ).build()
    return Typeface
        .CustomFallbackBuilder(family(R.font.xrn_hand))
        .addCustomFallback(family(R.font.misans_vf))
        .setStyle(DeviceStyle(weight, DeviceStyle.FONT_SLANT_UPRIGHT))
        .setSystemFallback("sans-serif")
        .build()
}
