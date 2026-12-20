package io.github.teamclouday.androidMic.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.unit.sp
import io.github.teamclouday.androidMic.R

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private val Inter = FontFamily(listOf(400, 500, 600, 700).map { weight ->
    Font(R.font.inter_variable, FontWeight(weight),
        variationSettings = FontVariation.Settings(FontVariation.weight(weight)))
})

private fun style(size: Float, weight: Int, lineHeight: Float) = TextStyle(
    fontFamily = Inter, fontSize = size.sp,
    fontWeight = FontWeight(weight), lineHeight = lineHeight.sp,
    letterSpacing = 0.sp, platformStyle = PlatformTextStyle(includeFontPadding = false)
)

object MicType {
    // MicDemo uses a 360px artboard calibrated at 90% text scale.
    // Convert design pixels once; Android still applies the user's font scale.
    private fun design(px: Float, weight: Int, line: Float = px * 1.4f) =
        style(px / .9f, weight, line / .9f)

    val homeTitle = design(21.6f, 700, 30f)
    val pageTitle = design(18f, 700, 25f)
    val statusTitle = design(18f, 700)
    val firstTitle = design(27f, 700)
    val body = design(12.6f, 400)
    val label = design(12.6f, 500)
    val compactCaption = design(12.6f, 500)
    val caption = design(10.8f, 400)
    val smallLabel = design(12.6f, 500)
    val cardTitle = design(14.4f, 600)
    val addressTitle = cardTitle
    val target = cardTitle
    val boardNote = design(14.4f, 400)
    val option = design(14.4f, 500, 22f)
    val setting = design(14.4f, 500, 20f)
    val settingValue = design(12.6f, 400, 18f)
    val settingSection = design(12.6f, 600, 18f)
    val sheetTitle = design(16.2f, 600)
    val button = design(14.4f, 600)
    val logTitle = design(14.4f, 600, 24f)
}

val Typography = Typography(
    titleLarge = MicType.pageTitle, titleMedium = MicType.cardTitle,
    headlineSmall = MicType.statusTitle,
    bodyLarge = MicType.boardNote, bodyMedium = MicType.body, bodySmall = MicType.caption,
    labelLarge = MicType.button, labelMedium = MicType.label, labelSmall = MicType.smallLabel
)
