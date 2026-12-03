package com.example.faceflow.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// No font files are bundled (the app has no INTERNET permission), so the design
// families fall back to the closest built-in families while keeping exact metrics.
val HeadlineFontFamily = FontFamily.Default
val TextFontFamily = FontFamily.Default
val MonoFontFamily = FontFamily.Monospace

val HeadlineLarge = TextStyle(
    fontFamily = HeadlineFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 28.sp,
    lineHeight = 34.sp,
    letterSpacing = (-0.4).sp
)

val HeadlineMedium = TextStyle(
    fontFamily = HeadlineFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 24.sp,
    lineHeight = 30.sp,
    letterSpacing = (-0.25).sp
)

val TitleLarge = TextStyle(
    fontFamily = TextFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 18.sp,
    lineHeight = 24.sp,
    letterSpacing = (-0.1).sp
)

val TitleMedium = TextStyle(
    fontFamily = TextFontFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 16.sp,
    lineHeight = 22.sp,
    letterSpacing = 0.sp
)

val BodyMedium = TextStyle(
    fontFamily = TextFontFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 14.sp,
    lineHeight = 20.sp,
    letterSpacing = 0.sp
)

val BodySmall = TextStyle(
    fontFamily = TextFontFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 13.sp,
    lineHeight = 18.sp,
    letterSpacing = 0.1.sp
)

val LabelLarge = TextStyle(
    fontFamily = TextFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 14.sp,
    lineHeight = 18.sp,
    letterSpacing = 0.1.sp
)

val LabelMedium = TextStyle(
    fontFamily = TextFontFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 12.sp,
    lineHeight = 16.sp,
    letterSpacing = 0.2.sp
)

val MonoSmall = TextStyle(
    fontFamily = MonoFontFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 12.sp,
    lineHeight = 16.sp,
    letterSpacing = 0.sp
)

val Typography = Typography(
    headlineLarge = HeadlineLarge,
    headlineMedium = HeadlineMedium,
    titleLarge = TitleLarge,
    titleMedium = TitleMedium,
    bodyMedium = BodyMedium,
    bodySmall = BodySmall,
    labelLarge = LabelLarge,
    labelMedium = LabelMedium,
    labelSmall = MonoSmall
)
