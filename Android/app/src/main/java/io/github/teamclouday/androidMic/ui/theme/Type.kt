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
    // Exported Framer pixels are already calibrated for OPPO's 90% font setting.
    // These are the restored sp values, not a runtime font-scale override.
    val label = style(14.4444f, 600, 20.9444f)
    val boardTitle = style(35.5556f, 700, 48f)
    val boardNote = style(15.5556f, 500, 21f)
    val section = style(15.5556f, 600, 22.5556f)
    val caption = style(13.3333f, 500, 19.3333f)
    val compactLabel = style(14.4444f, 600, 19.5f)
    val body = style(14.4444f, 500, 20.9444f)
    val compactCaption = style(13.3333f, 600, 18.6667f)
    val smallLabel = style(13.3333f, 600, 19.3333f)

    // Component-local styles take precedence over the shared presets.
    val homeTitle = style(24f, 700, 33.3333f)
    val pageTitle = style(20f, 700, 28f)
    val statusTitle = style(27.7778f, 700, 38.8889f)
    val firstTitle = style(30f, 700, 43.5f)
    val firstBody = style(15.5556f, 500, 22.5556f)
    val cardTitle = style(17.7778f, 700, 24f)
    val addressTitle = style(18.8889f, 700, 27.3889f)
    val target = style(16f, 700, 22.4f)
    val option = style(16f, 400, 24.4444f)
    val setting = style(16f, 500, 22.2222f)
    val settingValue = style(14f, 500, 20f)
    val settingSection = style(14f, 600, 20f)
    val sheetTitle = style(18f, 700, 25.2f)
    val button = style(17.7778f, 600, 25.7778f)
    val homeButton = style(16.6667f, 600, 23.3333f)
    val logTitle = style(15.5556f, 700, 26.6667f)
}

val Typography = Typography(
    titleLarge = MicType.pageTitle, titleMedium = MicType.cardTitle,
    headlineSmall = MicType.statusTitle,
    bodyLarge = MicType.boardNote, bodyMedium = MicType.body, bodySmall = MicType.caption,
    labelLarge = MicType.button, labelMedium = MicType.label, labelSmall = MicType.smallLabel
)
