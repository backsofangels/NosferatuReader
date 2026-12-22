package com.fruscio.reader.ui

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import com.fruscio.reader.R

/** Titles are always set in Literata; the rest of the text follows the user's font choice. */
val TitleFont = FontFamily(Font(R.font.literata_regular))

fun Typography.withTitleFont() = copy(
    headlineLarge = headlineLarge.copy(fontFamily = TitleFont),
    headlineMedium = headlineMedium.copy(fontFamily = TitleFont),
    headlineSmall = headlineSmall.copy(fontFamily = TitleFont),
    titleLarge = titleLarge.copy(fontFamily = TitleFont),
    titleMedium = titleMedium.copy(fontFamily = TitleFont),
    titleSmall = titleSmall.copy(fontFamily = TitleFont)
)
