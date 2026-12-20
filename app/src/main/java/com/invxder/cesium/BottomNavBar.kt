package com.invxder.cesium

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState

@Composable
fun BottomNavBar(
    hazeState: HazeState,
    isHomeScreen: Boolean,
    ecoMode: Boolean,
    canGoBack: Boolean,
    canGoForward: Boolean,
    loadingProgress: Int,
    tabsCount: Int,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onHome: () -> Unit,
    onTabs: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    val iconColor = Color.White
    val context = LocalContext.current
    var isCollapsed by remember { mutableStateOf(false) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var barWidthPx by remember { mutableFloatStateOf(1000f) }

    val triggerClickHaptic = remember(context) {
        {
            runCatching {
                val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                    manager?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                if (vibrator?.hasVibrator() == true) {
                    vibrator.vibrate(VibrationEffect.createOneShot(32L, 240))
                }
            }
            Unit
        }
    }

    val animatedOffsetX by animateFloatAsState(
        targetValue = if (isCollapsed) barWidthPx + 80f else dragOffset,
        animationSpec = spring(
            dampingRatio = 0.94f,
            stiffness = 180f
        ),
        label = "dock_swipe_offset"
    )

    val barAlpha by animateFloatAsState(
        targetValue = if (isCollapsed) 0f else (1f - (dragOffset / (barWidthPx * 0.9f))).coerceIn(0.3f, 1f),
        animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
        label = "dock_alpha"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(vertical = 4.dp)
            .height(84.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .onSizeChanged { size ->
                    if (size.width > 0) barWidthPx = size.width.toFloat()
                }
                .graphicsLayer {
                    translationX = animatedOffsetX
                }
                .alpha(barAlpha)
                .pointerInput(isCollapsed) {
                    if (!isCollapsed) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                if (dragOffset > barWidthPx * 0.22f) {
                                    isCollapsed = true
                                    triggerClickHaptic()
                                }
                                dragOffset = 0f
                            },
                            onDragCancel = {
                                dragOffset = 0f
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                dragOffset = (dragOffset + dragAmount).coerceAtLeast(0f)
                            }
                        )
                    }
                }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .hyperBlur(
                        hazeState = hazeState,
                        shape = CircleShape,
                        isOnWebPage = !isHomeScreen,
                        ecoMode = ecoMode
                    )
                    .padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { triggerClickHaptic(); onBack() }, enabled = !isHomeScreen && !isCollapsed) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Назад", tint = if (!isHomeScreen) iconColor else iconColor.copy(alpha = 0.35f))
                }
                IconButton(onClick = { triggerClickHaptic(); onForward() }, enabled = !isHomeScreen && canGoForward && !isCollapsed) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Вперёд", tint = if (!isHomeScreen && canGoForward) iconColor else iconColor.copy(alpha = 0.35f))
                }
                IconButton(onClick = { triggerClickHaptic(); onHome() }, enabled = !isCollapsed) {
                    Icon(Icons.Rounded.Home, "Домой", tint = iconColor)
                }
                IconButton(onClick = { triggerClickHaptic(); onTabs() }, enabled = !isCollapsed) {
                    Box(
                        modifier = Modifier
                            .size(23.dp)
                            .border(1.6.dp, Color.White, RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (tabsCount > 99) "99+" else tabsCount.toString(),
                            color = Color.White,
                            fontSize = if (tabsCount > 9) 9.sp else 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                IconButton(onClick = { triggerClickHaptic(); onMenu() }, enabled = !isCollapsed) {
                    Icon(Icons.Rounded.MoreVert, "Меню", tint = iconColor)
                }
            }
            if (!isHomeScreen && loadingProgress in 1..99 && !isCollapsed) {
                LinearProgressIndicator(
                    progress = { loadingProgress / 100f },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(2.dp)
                        .padding(horizontal = 28.dp)
                        .clip(CircleShape),
                    color = Color(0xFF60A5FA),
                    trackColor = Color.Transparent
                )
            }
        }
        AnimatedVisibility(
            visible = isCollapsed,
            enter = fadeIn(tween(durationMillis = 420, delayMillis = 120, easing = FastOutSlowInEasing)) +
                    scaleIn(initialScale = 0.75f, animationSpec = tween(durationMillis = 420, delayMillis = 120, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(durationMillis = 240, easing = FastOutSlowInEasing)) +
                    scaleOut(targetScale = 0.75f, animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            Box(
                modifier = Modifier
                    .width(40.dp)
                    .height(76.dp)
                    .pointerInput(Unit) {
                        var pullBackDrag = 0f
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                if (pullBackDrag < -20f) {
                                    isCollapsed = false
                                    triggerClickHaptic()
                                }
                                pullBackDrag = 0f
                            },
                            onDragCancel = { pullBackDrag = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                pullBackDrag += dragAmount
                                if (pullBackDrag < -24f) {
                                    change.consume()
                                    isCollapsed = false
                                    triggerClickHaptic()
                                }
                            }
                        )
                    }
                    .padding(end = 6.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Box(
                            modifier = Modifier
                            .width(4.5.dp)
                        .height(52.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.88f))
                        .border(0.5.dp, Color.Black.copy(alpha = 0.25f), CircleShape)
                )
            }
        }
    }
}