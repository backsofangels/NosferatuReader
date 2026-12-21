package com.nosferatu.launcher.ui.components.fontsettings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.nosferatu.launcher.R
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nosferatu.launcher.library.LibraryConfig
import com.nosferatu.launcher.ui.LocalAppColors
import com.nosferatu.launcher.ui.components.common.SingleChoiceOptionRow
// ...existing imports kept; removed unused ones to clean warnings

@Composable
fun ReaderTextSettings(
    libraryConfig: LibraryConfig,
    onPreferenceChanged: () -> Unit
) {
    val colors = LocalAppColors.current
    val resolver = LocalContext.current.contentResolver
    // Where the slider starts while the reader still follows the system.
    val systemBrightness = remember { (android.provider.Settings.System.getInt(resolver, android.provider.Settings.System.SCREEN_BRIGHTNESS, 128) / 255f).coerceIn(0.05f, 1f) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bg)
            .padding(top = 24.dp)
    ) {
      // The sliders are inset; the rows below run edge to edge like the theme rows the sheet adds after them.
      Column(modifier = Modifier.padding(horizontal = 24.dp)) {
        SliderRow(
            label = stringResource(id = R.string.dimension_label),
            currentValue = libraryConfig.fontSizeScale,
            minValue = 0.5f,
            maxValue = 2.5f,
            steps = 20,
            onValueChange = {
                libraryConfig.updateFontSize(it)
                onPreferenceChanged()
            }
        )
        SliderRow(
            label = stringResource(id = R.string.line_spacing_label),
            currentValue = libraryConfig.lineSpacing,
            minValue = 1.0f,
            maxValue = 2.0f,
            steps = 9,
            onValueChange = {
                libraryConfig.updateLineSpacing(it)
                onPreferenceChanged()
            }
        )
        SliderRow(
            label = stringResource(id = R.string.margins_label),
            currentValue = libraryConfig.sideMargin,
            minValue = 0.02f,
            maxValue = 0.18f,
            steps = 7,
            onValueChange = {
                libraryConfig.updateSideMargin(it)
                onPreferenceChanged()
            }
        )
        SliderRow(
            label = stringResource(id = R.string.brightness_label),
            currentValue = if (libraryConfig.brightness >= 0f) libraryConfig.brightness else systemBrightness,
            minValue = 0.05f,
            maxValue = 1.0f,
            steps = 18,
            onValueChange = {
                libraryConfig.updateBrightness(it)
                onPreferenceChanged()
            }
        )
      }
        // Quick switch for a book that looks off: the choice lives in Settings too, which lists everything.
        SingleChoiceOptionRow(
            label = stringResource(id = if (libraryConfig.publisherStyles) R.string.publisher_styles_on else R.string.publisher_styles_off),
            selected = libraryConfig.publisherStyles,
            onClick = {
                libraryConfig.updatePublisherStyles(!libraryConfig.publisherStyles)
                onPreferenceChanged()
            }
        )
        HorizontalDivider(modifier = Modifier.padding(top = 8.dp), color = colors.onBg.copy(alpha = 0.12f))
    }
}

/**
 * Componente con pulsanti + / - e Slider per controllo granulare.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SliderRow(
    label: String,
    currentValue: Float,
    minValue: Float,
    maxValue: Float,
    steps: Int = 0,
    onValueChange: (Float) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
    ) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            ),
            color = LocalAppColors.current.onBg.copy(alpha = 0.6f)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically, // Allinea i centri di pulsanti e slider
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // `steps` counts the stops between the ends, so the slider has steps + 1 intervals: the buttons move by one.
            ControlTextButton(stringResource(id = R.string.symbol_minus)) {
                if (currentValue > minValue) {
                    val stepSize = (maxValue - minValue) / (if (steps > 0) steps + 1 else 10)
                    onValueChange((currentValue - stepSize).coerceAtLeast(minValue))
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .background(LocalAppColors.current.bg), // evita che colori Material3 interni traspariscano
                contentAlignment = Alignment.Center
            ) {
                Slider(
                    value = currentValue,
                    onValueChange = onValueChange,
                    valueRange = minValue..maxValue,
                    steps = steps,
                    modifier = Modifier.fillMaxWidth(),
                    thumb = {
                        Box(
                            Modifier
                                .width(2.dp)
                                .height(20.dp)
                                .background(LocalAppColors.current.onBg)
                        )
                    },
                    track = { sliderState ->
                        // Disegno manuale della linea per il centramento assoluto
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(LocalAppColors.current.progressTrack.copy(alpha = 0.3f)),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            val fraction = (sliderState.value - minValue) / (maxValue - minValue)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(fraction)
                                    .fillMaxHeight()
                                    .background(LocalAppColors.current.onBg)
                            )
                        }
                    }
                )
            }

            ControlTextButton(stringResource(id = R.string.symbol_plus)) {
                if (currentValue < maxValue) {
                    val stepSize = (maxValue - minValue) / (if (steps > 0) steps + 1 else 10)
                    onValueChange((currentValue + stepSize).coerceAtMost(maxValue))
                }
            }
        }
    }
}

@Composable
fun ControlTextButton(
    symbol: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(48.dp) // Increased size from 36.dp to 48.dp
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = symbol,
            fontSize = 24.sp, // Increased font size from 20.sp to 24.sp
            fontWeight = FontWeight.Normal,
            color = LocalAppColors.current.onBg
        )
    }
}
