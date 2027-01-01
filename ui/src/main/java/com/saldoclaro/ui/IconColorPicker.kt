package com.saldoclaro.ui

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.saldoclaro.domain.model.HexIconColor
import com.saldoclaro.domain.model.IconBackground

@Composable
internal fun IconColorPicker(color: IconBackground, onColorChange: (HexIconColor) -> Unit) {
    val text = uiStrings()
    val initial = remember {
        FloatArray(3).also { AndroidColor.colorToHSV(color.rgb or 0xFF000000.toInt(), it) }
    }
    var hue by rememberSaveable { mutableFloatStateOf(initial[0]) }
    var saturation by rememberSaveable { mutableFloatStateOf(initial[1]) }
    var brightness by rememberSaveable { mutableFloatStateOf(initial[2]) }
    fun updateColor() {
        val rgb = AndroidColor.HSVToColor(floatArrayOf(hue, saturation, brightness)) and 0xFFFFFF
        val hex = "#" + rgb.toString(16).padStart(6, '0')
        onColorChange(requireNotNull(HexIconColor.parse(hex)))
    }

    Column {
        ColorSlider(text(R.string.icon_color_hue), hue, 0f..360f, hueTrack) {
            hue = it
            updateColor()
        }
        ColorSlider(
            text(R.string.icon_color_saturation), saturation, 0f..1f,
            listOf(Color.hsv(hue, 0f, brightness), Color.hsv(hue, 1f, brightness)),
        ) {
            saturation = it
            updateColor()
        }
        ColorSlider(
            text(R.string.icon_color_brightness), brightness, 0f..1f,
            listOf(Color.Black, Color.hsv(hue, saturation, 1f)),
        ) {
            brightness = it
            updateColor()
        }
    }
}

private val hueTrack = (0..360 step 60).map { Color.hsv(it.toFloat(), 1f, 1f) }

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun ColorSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    colors: List<Color>,
    onValueChange: (Float) -> Unit,
) {
    Text(label, style = MaterialTheme.typography.labelMedium)
    Slider(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        valueRange = range,
        track = {
            Box(Modifier.fillMaxWidth().height(8.dp).background(Brush.horizontalGradient(colors), CircleShape))
        },
    )
}
