package com.invxder.cesium

import android.net.Uri
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AnimatedLiquidWallpaper(
    preset: WallpaperPreset,
    customImageUri: String?,
    ecoMode: Boolean = false
) {
    if (!customImageUri.isNullOrBlank()) {
        AsyncImage(
            model = Uri.parse(customImageUri),
            contentDescription = "Обои",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        return
    }

    if (ecoMode) {
        Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0D0F14)))
        return
    }

    val infiniteTransition = rememberInfiniteTransition(label = "wallpaper_anim")
    val shift by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wallpaper_shift"
    )

    val (bgColors, orb1, orb2, orb3) = when (preset) {
        WallpaperPreset.SAPPHIRE -> QuadColors(
            listOf(Color(0xFF0F172A), Color(0xFF1E1B4B), Color(0xFF090D16)),
            Color(0xFF3B82F6).copy(alpha = 0.65f),
            Color(0xFFEC4899).copy(alpha = 0.55f),
            Color(0xFF8B5CF6).copy(alpha = 0.60f)
        )
        WallpaperPreset.SUNSET -> QuadColors(
            listOf(Color(0xFF1F1124), Color(0xFF3B0D2C), Color(0xFF120918)),
            Color(0xFFF97316).copy(alpha = 0.60f),
            Color(0xFFE11D48).copy(alpha = 0.55f),
            Color(0xFFC026D3).copy(alpha = 0.50f)
        )
        WallpaperPreset.EMERALD -> QuadColors(
            listOf(Color(0xFF061A18), Color(0xFF0D2E2A), Color(0xFF051114)),
            Color(0xFF10B981).copy(alpha = 0.55f),
            Color(0xFF06B6D4).copy(alpha = 0.50f),
            Color(0xFF3B82F6).copy(alpha = 0.45f)
        )
        WallpaperPreset.OBSIDIAN -> QuadColors(
            listOf(Color(0xFF090A0F), Color(0xFF141824), Color(0xFF07080C)),
            Color(0xFF6366F1).copy(alpha = 0.40f),
            Color(0xFF38BDF8).copy(alpha = 0.32f),
            Color(0xFF94A3B8).copy(alpha = 0.25f)
        )
        WallpaperPreset.AURORA -> QuadColors(
            listOf(Color(0xFF0B132B), Color(0xFF1C2541), Color(0xFF0A0E1A)),
            Color(0xFF2DD4BF).copy(alpha = 0.55f),
            Color(0xFF818CF8).copy(alpha = 0.55f),
            Color(0xFFF472B6).copy(alpha = 0.45f)
        )
    }

    Box(modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(bgColors))) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawCircle(
                brush = Brush.radialGradient(listOf(orb1, Color.Transparent), Offset(w * 0.25f + 120f * cos(shift), h * 0.28f + 100f * sin(shift)), w * 0.55f),
                radius = w * 0.55f,
                center = Offset(w * 0.25f + 120f * cos(shift), h * 0.28f + 100f * sin(shift))
            )
            drawCircle(
                brush = Brush.radialGradient(listOf(orb2, Color.Transparent), Offset(w * 0.78f - 130f * sin(shift), h * 0.48f + 120f * cos(shift)), w * 0.50f),
                radius = w * 0.50f,
                center = Offset(w * 0.78f - 130f * sin(shift), h * 0.48f + 120f * cos(shift))
            )
            drawCircle(
                brush = Brush.radialGradient(listOf(orb3, Color.Transparent), Offset(w * 0.45f + 100f * sin(shift), h * 0.85f - 90f * cos(shift)), w * 0.60f),
                radius = w * 0.60f,
                center = Offset(w * 0.45f + 100f * sin(shift), h * 0.85f - 90f * cos(shift))
            )
        }
    }
}

private data class QuadColors(val bg: List<Color>, val c1: Color, val c2: Color, val c3: Color)
