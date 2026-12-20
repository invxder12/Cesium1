package com.invxder.cesium

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild

fun Modifier.hyperBlur(
    hazeState: HazeState,
    shape: Shape = RoundedCornerShape(50),
    isOnWebPage: Boolean = false,
    ecoMode: Boolean = false
): Modifier = composed {
    val glassBorderBrush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.44f),
            Color.White.copy(alpha = 0.12f),
            Color.White.copy(alpha = 0.04f),
            Color.White.copy(alpha = 0.22f)
        ),
        start = Offset(0f, 0f),
        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
    )

    val supportsHardwareBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    when {
        isOnWebPage || ecoMode -> {
            this
                .clip(shape)
                .background(Color(0xFF1A1D24))
                .border(
                    width = 1.dp,
                    color = Color.White.copy(alpha = 0.10f),
                    shape = shape
                )
        }
        !supportsHardwareBlur -> {
            // Оптимизированное стекло для Android 8.0–11 без CPU-блюра
            this
                .clip(shape)
                .background(Color(0xFF131722).copy(alpha = 0.84f))
                .border(
                    width = 1.dp,
                    brush = glassBorderBrush,
                    shape = shape
                )
        }
        else -> {
            // Аппаратный блюр для Android 12+ со сниженной нагрузкой на GPU
            this
                .clip(shape)
                .hazeChild(
                    state = hazeState,
                    style = HazeStyle(
                        backgroundColor = Color.Transparent,
                        tint = HazeTint(Color(0xFF11141D).copy(alpha = 0.40f)),
                        blurRadius = 32.dp,
                        noiseFactor = 0f
                    )
                )
                .border(
                    width = 1.dp,
                    brush = glassBorderBrush,
                    shape = shape
                )
        }
    }
}
