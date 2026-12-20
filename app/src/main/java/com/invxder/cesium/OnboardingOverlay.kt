package com.invxder.cesium

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze

@Composable
fun OnboardingOverlay(
    visible: Boolean,
    hazeState: HazeState,
    currentLanguage: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
    onFinish: () -> Unit
) {
    val context = LocalContext.current
    val onboardingHazeState = remember { HazeState() }
    var step by remember { mutableIntStateOf(0) }
    val darkGlassTint = Color(0xFF0E1118).copy(alpha = 0.55f)

    val triggerHaptic = remember(context) {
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
                    vibrator.vibrate(VibrationEffect.createOneShot(30L, 230))
                }
            }
            Unit
        }
    }

    val continueLabel = when (currentLanguage) {
        AppLanguage.ENGLISH -> "Continue"
        AppLanguage.SPANISH -> "Continuar"
        AppLanguage.RUSSIAN -> "Продолжить"
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(400)),
        exit = slideOutVertically(
            targetOffsetY = { -it / 6 },
            animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing)
        ) + scaleOut(
            targetScale = 1.08f,
            animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing)
        ) + fadeOut(
            animationSpec = tween(durationMillis = 620, easing = FastOutSlowInEasing)
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0A0C12))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .haze(state = onboardingHazeState)
            ) {
                AnimatedLiquidWallpaper(
                    preset = WallpaperPreset.SAPPHIRE,
                    customImageUri = null,
                    ecoMode = false
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF080A10).copy(alpha = 0.76f))
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 20.dp)
            ) {
                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        (slideInHorizontally(tween(400, easing = FastOutSlowInEasing)) { it / 3 } + fadeIn(tween(360)))
                            .togetherWith(slideOutHorizontally(tween(320, easing = FastOutSlowInEasing)) { -it / 3 } + fadeOut(tween(280)))
                    },
                    modifier = Modifier.align(Alignment.Center),
                    label = "onboarding_step_anim"
                ) { currentStep ->
                    when (currentStep) {
                        0 -> BigArrowStep(
                            title = when (currentLanguage) {
                                AppLanguage.ENGLISH -> "Welcome"
                                AppLanguage.SPANISH -> "Bienvenido"
                                AppLanguage.RUSSIAN -> "Добро пожаловать"
                            },
                            subtitle = when (currentLanguage) {
                                AppLanguage.ENGLISH -> "Cesium — fast & fluid browser"
                                AppLanguage.SPANISH -> "Cesium — navegador rápido y fluido"
                                AppLanguage.RUSSIAN -> "Cesium — быстрый и плавный браузер"
                            },
                            hazeState = onboardingHazeState,
                            darkGlassTint = darkGlassTint,
                            onAction = {
                                triggerHaptic()
                                step = 1
                            }
                        )

                        1 -> LanguageStep(
                            currentLanguage = currentLanguage,
                            continueText = continueLabel,
                            hazeState = onboardingHazeState,
                            darkGlassTint = darkGlassTint,
                            onSelectLanguage = {
                                triggerHaptic()
                                onSelectLanguage(it)
                            },
                            onNext = {
                                triggerHaptic()
                                step = 2
                            }
                        )

                        2 -> DockDemoStep(
                            language = currentLanguage,
                            continueText = continueLabel,
                            hazeState = onboardingHazeState,
                            darkGlassTint = darkGlassTint,
                            onNext = {
                                triggerHaptic()
                                step = 3
                            }
                        )

                        3 -> MenuDemoStep(
                            language = currentLanguage,
                            continueText = continueLabel,
                            hazeState = onboardingHazeState,
                            darkGlassTint = darkGlassTint,
                            onNext = {
                                triggerHaptic()
                                step = 4
                            }
                        )

                        4 -> BigArrowStep(
                            title = when (currentLanguage) {
                                AppLanguage.ENGLISH -> "Your browser is\nready to use"
                                AppLanguage.SPANISH -> "Tu navegador está\nlisto para usar"
                                AppLanguage.RUSSIAN -> "Ваш браузер готов\nк использованию"
                            },
                            subtitle = when (currentLanguage) {
                                AppLanguage.ENGLISH -> "Tap below to start browsing"
                                AppLanguage.SPANISH -> "Toca abajo para empezar"
                                AppLanguage.RUSSIAN -> "Нажмите на кнопку ниже, чтобы начать"
                            },
                            hazeState = onboardingHazeState,
                            darkGlassTint = darkGlassTint,
                            onAction = {
                                triggerHaptic()
                                onFinish()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BigArrowStep(
    title: String,
    subtitle: String,
    hazeState: HazeState,
    darkGlassTint: Color,
    onAction: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "btn_pulse"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 40.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = subtitle,
            color = Color.White.copy(alpha = 0.78f),
            fontSize = 15.sp,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(56.dp))

        Box(
            modifier = Modifier
            .scale(pulseScale)
                .size(88.dp)
                .hyperBlur(hazeState = hazeState, shape = CircleShape)
                .background(darkGlassTint)
                .clickable { onAction() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = "Next",
                tint = Color.White,
                modifier = Modifier.size(36.dp)
            )
        }
    }
}
@Composable
private fun LanguageStep(
    currentLanguage: AppLanguage,
    continueText: String,
    hazeState: HazeState,
    darkGlassTint: Color,
    onSelectLanguage: (AppLanguage) -> Unit,
    onNext: () -> Unit
) {
    val title = when (currentLanguage) {
        AppLanguage.ENGLISH -> "Choose Language"
        AppLanguage.SPANISH -> "Elige tu idioma"
        AppLanguage.RUSSIAN -> "Выберите язык"
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        AppLanguage.entries.forEach { lang ->
            val selected = currentLanguage == lang
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .hyperBlur(hazeState = hazeState, shape = RoundedCornerShape(22.dp))
                    .background(if (selected) Color.White.copy(alpha = 0.16f) else darkGlassTint)
                    .then(
                        if (selected) Modifier.border(1.2.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
                        else Modifier
                    )
                    .clickable { onSelectLanguage(lang) }
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = lang.nativeName,
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (selected) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.4f),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(32.dp))
        ContinueGlassButton(
            text = continueText,
            hazeState = hazeState,
            onClick = onNext
        )
    }
}
@Composable
private fun DockDemoStep(
    language: AppLanguage,
    continueText: String,
    hazeState: HazeState,
    darkGlassTint: Color,
    onNext: () -> Unit
) {
    val title = when (language) {
        AppLanguage.ENGLISH -> "Hideable Dock Bar"
        AppLanguage.SPANISH -> "Barra ocultable"
        AppLanguage.RUSSIAN -> "Сворачиваемый док-бар"
    }
    val desc = when (language) {
        AppLanguage.ENGLISH -> "Swipe right on the dock to collapse it into a side strip. Swipe left to pull it back."
        AppLanguage.SPANISH -> "Desliza la barra a la derecha para ocultarla y a la izquierda para traerla de vuelta."
        AppLanguage.RUSSIAN -> "Свайпните вправо по док-бару, чтобы свернуть его в белую полоску. Свайпните влево, чтобы притянуть обратно."
    }
    val transition = rememberInfiniteTransition(label = "dock_demo")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "demo_timeline"
    )
    val collapseFraction = when {
        progress < 0.20f -> 0f
        progress < 0.45f -> FastOutSlowInEasing.transform((progress - 0.20f) / 0.25f)
        progress < 0.65f -> 1f
        progress < 0.90f -> 1f - FastOutSlowInEasing.transform((progress - 0.65f) / 0.25f)
        else -> 0f
    }
    val fingerAlpha = when {
        progress in 0.18f..0.46f -> 1f
        progress in 0.63f..0.91f -> 1f
        else -> 0f
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 25.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = desc,
            color = Color.White.copy(alpha = 0.78f),
            fontSize = 14.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(26.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(185.dp)
                .hyperBlur(hazeState = hazeState, shape = RoundedCornerShape(28.dp))
                .background(darkGlassTint)
                .clip(RoundedCornerShape(28.dp))
        ) {
            Text(
                text = "Cesium",
                color = Color.White.copy(alpha = 0.45f),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(18.dp)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(bottom = 18.dp)
                    .height(52.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .height(46.dp)
                        .graphicsLayer {
                            translationX = collapseFraction * 360f
                            alpha = (1f - collapseFraction * 1.1f).coerceIn(0f, 1f)
                        }
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                        .padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Color.White.copy(0.6f), modifier = Modifier.size(18.dp))
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = Color.White.copy(0.6f), modifier = Modifier.size(18.dp))
                    Icon(Icons.Rounded.Home, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Icon(Icons.Rounded.Tab, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Icon(Icons.Rounded.MoreVert, null, tint = Color.White, modifier = Modifier.size(18.dp))
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 6.dp)
                        .width(4.dp)
                        .height(38.dp)
                        .alpha(collapseFraction)
                        .clip(CircleShape)
                        .background(Color.White)
                )
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            translationX = -60f + collapseFraction * 190f
                            alpha = fingerAlpha
                        }
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.35f))
                        .border(1.5.dp, Color.White, CircleShape)
                )
            }
        }
        Spacer(modifier = Modifier.height(32.dp))
        ContinueGlassButton(
            text = continueText,
            hazeState = hazeState,
            onClick = onNext
        )
    }
}
@Composable
private fun MenuDemoStep(
    language: AppLanguage,
    continueText: String,
    hazeState: HazeState,
    darkGlassTint: Color,
    onNext: () -> Unit
) {
    val title = when (language) {
        AppLanguage.ENGLISH -> "Menu & Features"
        AppLanguage.SPANISH -> "Menú y funciones"
        AppLanguage.RUSSIAN -> "Меню и возможности"
    }
    val desc = when (language) {
        AppLanguage.ENGLISH -> "Open the menu via the three dots in the dock to customize everything:"
        AppLanguage.SPANISH -> "Abre el menú desde los tres puntos de la barra para personalizar todo:"
        AppLanguage.RUSSIAN -> "Нажмите на три точки в док-баре, чтобы настроить браузер под себя:"
    }
    val features = when (language) {
        AppLanguage.ENGLISH -> listOf(
            Icons.Rounded.Extension to "Desktop extensions (uBlock Origin, Dark Reader)",
            Icons.Rounded.Wallpaper to "Live gradient wallpapers & 5 app icons",
            Icons.Rounded.Download to "Fast built-in download manager",
            Icons.Rounded.Widgets to "Draggable search bar & home widgets",
            Icons.Rounded.Shield to "Anti-tracking, HTTPS-Only & Eco Mode"
        )
        AppLanguage.SPANISH -> listOf(
            Icons.Rounded.Extension to "Extensiones de escritorio (uBlock, Dark Reader)",
            Icons.Rounded.Wallpaper to "Fondos vivos y 5 iconos intercambiables",
            Icons.Rounded.Download to "Gestor de descargas rápido integrado",
            Icons.Rounded.Widgets to "Barra de búsqueda y widgets arrastrables",
            Icons.Rounded.Shield to "Antirrastreo, solo HTTPS y Modo Eco"
        )
        AppLanguage.RUSSIAN -> listOf(
            Icons.Rounded.Extension to "Расширения ПК (uBlock Origin, Dark Reader)",
            Icons.Rounded.Wallpaper to "Живые обои, фото и 5 сменных иконок",
            Icons.Rounded.Download to "Быстрый встроенный менеджер загрузок",
            Icons.Rounded.Widgets to "Перетаскиваемый поиск и виджеты",
            Icons.Rounded.Shield to "Анти-трекинг, только HTTPS и Eco Mode"
        )
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 25.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = desc,
            color = Color.White.copy(alpha = 0.78f),
            fontSize = 14.sp,
            lineHeight = 19.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .hyperBlur(hazeState = hazeState, shape = RoundedCornerShape(26.dp))
                .background(darkGlassTint)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            features.forEach { (icon, text) ->
                DemoMenuRow(icon = icon, text = text)
            }
        }
        Spacer(modifier = Modifier.height(28.dp))
        ContinueGlassButton(
            text = continueText,
            hazeState = hazeState,
            onClick = onNext
        )
    }
}
@Composable
private fun ContinueGlassButton(
    text: String,
    hazeState: HazeState,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .height(54.dp)
            .hyperBlur(hazeState = hazeState, shape = CircleShape)
            .background(Color.White.copy(alpha = 0.16f))
            .clickable { onClick() }
            .padding(horizontal = 30.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(20.dp)
        )
    }
}
@Composable
private fun DemoMenuRow(icon: ImageVector, text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(19.dp))
        Spacer(modifier = Modifier.width(10.dp))
        Text(text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}