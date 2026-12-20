package io.github.teamclouday.androidMic.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Framer HFVMKD683Q4PHTbVnzAw, 45 named Color Tokens (2026-12-20).
object MicColors {
    val DarkScreen = Color(0xFF131C2A)
    val DarkSurface = Color(0xFF1B2839)
    val DarkBorder = Color(0xFF34445A)
    val DarkHomeText = Color(0xFFF6F9FC)
    val DarkHomeSecondary = Color(0xFFA6B7CA)
    val DarkHomeAction = Color(0xFF99EFCA)
    val LightSettingsSurface = Color(0xFFF1F5F8)
    val LightCard = Color(0xFFF1F6F7)
    val LightScreen = Color(0xFFFFFFFF)
    val LightDivider = Color(0xFFE3EAF0)
    val LightBorder = Color(0xFFCBD9E2)
    val LightText = Color(0xFF142336)
    val LightSecondary = Color(0xFF52667D)
    val LightAccent = Color(0xFF08785F)
    val LightSelected = Color(0xFFDCEFE9)
    val LightAction = Color(0xFFB2E8D5)
    val LightDisabled = Color(0xFFE6EDF0)
    val LightScrim = Color(0xFF142336).copy(alpha = .32f)
    val DarkSettingsSurface = Color(0xFF101821)
    val DarkDivider = Color(0xFF35465A)
    val DarkText = Color(0xFFF3F7FA)
    val DarkSecondary = Color(0xFFB7C6D5)
    val DarkAccent = Color(0xFF9BE4C9)
    val DarkSelected = Color(0xFF253B40)
    val DarkDisabled = Color(0xFF253447)
    val DarkScrim = Color(0xFF03080F).copy(alpha = .5f)
    val Radio = Color(0xFF8294A5)
    val LightHomeSurface = Color(0xFFF0F5F7)
    val LightHomeBorder = Color(0xFFCAD6E0)
    val LightHomeAction = Color(0xFFB6EBD7)
    val DarkBoard = Color(0xFF0B1019)
    val LightBoard = Color(0xFFEDF2F7)
    val Canvas = Color(0xFFD5DFE8)
    val DarkOnAction = Color(0xFF142C24)
    val DarkHomeOnAction = Color(0xFF0F231C)
    val LightOnAction = Color(0xFF143027)
    val LightHomeSecondary = Color(0xFF43566B)
    val LightHomeAccent = Color(0xFF006448)
    val DarkMeter = Color(0xFF59B993)
    val LightMeter = Color(0xFF389877)
    val DarkWarning = Color(0xFFFFBC89)
    val LightWarning = Color(0xFF924414)
    val DarkError = Color(0xFFFF9090)
    val LightError = Color(0xFFA6263E)
    val DarkCaption = Color(0xFFD7E3EE)
}

class MicPalette(val dark: Boolean) {
    val screen = if (dark) MicColors.DarkScreen else MicColors.LightScreen
    val settings = if (dark) MicColors.DarkSettingsSurface else MicColors.LightSettingsSurface
    val surface = if (dark) MicColors.DarkSurface else MicColors.LightCard
    val sheet = if (dark) MicColors.DarkSurface else MicColors.LightScreen
    val border = if (dark) MicColors.DarkBorder else MicColors.LightBorder
    val divider = if (dark) MicColors.DarkDivider else MicColors.LightDivider
    val text = if (dark) MicColors.DarkText else MicColors.LightText
    val secondary = if (dark) MicColors.DarkSecondary else MicColors.LightSecondary
    val accent = if (dark) MicColors.DarkAccent else MicColors.LightAccent
    val selected = if (dark) MicColors.DarkSelected else MicColors.LightSelected
    val action = if (dark) MicColors.DarkAccent else MicColors.LightAction
    val onAction = if (dark) MicColors.DarkOnAction else MicColors.LightOnAction
    val disabled = if (dark) MicColors.DarkDisabled else MicColors.LightDisabled
    val scrim = if (dark) MicColors.DarkScrim else MicColors.LightScrim
    val warning = if (dark) MicColors.DarkWarning else MicColors.LightWarning
    val error = if (dark) MicColors.DarkError else MicColors.LightError
    val homeText = if (dark) MicColors.DarkHomeText else MicColors.LightText
    val homeSecondary = if (dark) MicColors.DarkHomeSecondary else MicColors.LightHomeSecondary
    val homeSurface = if (dark) MicColors.DarkSurface else MicColors.LightHomeSurface
    val homeBorder = if (dark) MicColors.DarkBorder else MicColors.LightHomeBorder
    val homeAction = if (dark) MicColors.DarkHomeAction else MicColors.LightHomeAction
    val homeOnAction = if (dark) MicColors.DarkHomeOnAction else MicColors.LightOnAction
    val homeAccent = if (dark) MicColors.DarkHomeAction else MicColors.LightHomeAccent
    val meter = if (dark) MicColors.DarkMeter else MicColors.LightMeter
}

val LocalMicPalette = staticCompositionLocalOf { MicPalette(true) }
