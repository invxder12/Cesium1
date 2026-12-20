package com.invxder.cesium

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun DraggableHomeWidgets(
    hazeState: HazeState,
    ecoMode: Boolean,
    language: AppLanguage,
    minY: Float,
    maxY: Float,
    showClock: Boolean,
    clockY: Float,
    onClockYChange: (Float) -> Unit,
    showWeather: Boolean,
    weatherY: Float,
    onWeatherYChange: (Float) -> Unit,
    showPrivacy: Boolean,
    privacyY: Float,
    onPrivacyYChange: (Float) -> Unit,
    blockedCount: Int
) {
    val activeLocale = remember(language) {
        when (language) {
            AppLanguage.ENGLISH -> Locale.ENGLISH
            AppLanguage.SPANISH -> Locale("es")
            AppLanguage.RUSSIAN -> Locale("ru")
        }
    }

    if (showClock) {
        var timeStr by remember { mutableStateOf("") }
        var dateStr by remember { mutableStateOf("") }
        LaunchedEffect(activeLocale) {
            val timeFmt = SimpleDateFormat("HH:mm", activeLocale)
            val dateFmt = SimpleDateFormat("EEEE, d MMMM", activeLocale)
            while (true) {
                val now = Date()
                timeStr = timeFmt.format(now)
                dateStr = dateFmt.format(now).replaceFirstChar { it.titlecase(activeLocale) }
                delay(1000L)
            }
        }

        DraggableWidgetCard(clockY, minY, maxY, hazeState, ecoMode, onClockYChange) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Column {
                    Text(timeStr, color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                    Text(dateStr, color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                }
                Icon(Icons.Rounded.Schedule, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(28.dp))
            }
        }
    }

    if (showWeather) {
        var tempText by remember { mutableStateOf("...") }
        var cityName by remember { mutableStateOf("") }
        var windSpeed by remember { mutableIntStateOf(-1) }
        var isOffline by remember { mutableStateOf(false) }

        LaunchedEffect(Unit) {
            withContext(Dispatchers.IO) {
                runCatching {
                    var lat = 51.50
                    var lon = -0.12
                    var detectedCity = ""

                    runCatching {
                        val geoJson = JSONObject(URL("https://ipwho.is").readText())
                        if (geoJson.optBoolean("success", false)) {
                            lat = geoJson.optDouble("latitude", lat)
                            lon = geoJson.optDouble("longitude", lon)
                            detectedCity = geoJson.optString("city", "")
                        }
                    }

                    val host = listOf("api", "open-meteo", "com").joinToString(".")
                    val api = "https://$host/v1/forecast?latitude=$lat&longitude=$lon&current_weather=true"
                    val json = JSONObject(URL(api).readText())
                    val current = json.getJSONObject("current_weather")
                    val temp = current.getDouble("temperature").roundToInt()
                    val sign = if (temp > 0) "+" else ""
                    tempText = "$sign$temp°C"
                    cityName = detectedCity
                    windSpeed = current.getDouble("windspeed").roundToInt()
                    isOffline = false
                }.onFailure {
                    tempText = "--°C"
                    isOffline = true
                }
            }
        }

        val fallbackCity = when (language) {
            AppLanguage.ENGLISH -> "Local Weather"
            AppLanguage.SPANISH -> "Clima local"
            AppLanguage.RUSSIAN -> "Погода"
        }
        val displayCity = cityName.ifBlank { fallbackCity }
        val conditionText = when {
            isOffline -> when (language) {
                AppLanguage.ENGLISH -> "$displayCity • Offline"
                AppLanguage.SPANISH -> "$displayCity • Sin conexión"
                AppLanguage.RUSSIAN -> "$displayCity • Офлайн"
            }
            windSpeed >= 0 -> when (language) {
                AppLanguage.ENGLISH -> "$displayCity • Wind $windSpeed km/h"
                AppLanguage.SPANISH -> "$displayCity • Viento $windSpeed km/h"
                AppLanguage.RUSSIAN -> "$displayCity • Ветер $windSpeed км/ч"
            }
            else -> displayCity
        }

        DraggableWidgetCard(weatherY, minY, maxY, hazeState, ecoMode, onWeatherYChange) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Column {
                    Text(tempText, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Text(conditionText, color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                }
                Icon(Icons.Rounded.Cloud, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(30.dp))
            }
        }
    }

    if (showPrivacy) {
        val shieldHeader = when (language) {
            AppLanguage.ENGLISH -> "Tracker Protection"
            AppLanguage.SPANISH -> "Protección antirrastreo"
            AppLanguage.RUSSIAN -> "Защита трекеров"
        }
        val blockedLabel = when (language) {
            AppLanguage.ENGLISH -> "Blocked: $blockedCount"
            AppLanguage.SPANISH -> "Bloqueados: $blockedCount"
            AppLanguage.RUSSIAN -> "Заблокировано: $blockedCount"
        }

        DraggableWidgetCard(privacyY, minY, maxY, hazeState, ecoMode, onPrivacyYChange) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Column {
                    Text(shieldHeader, color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
                    Text(blockedLabel, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                Icon(Icons.Rounded.Shield, null, tint = Color(0xFF4ADE80), modifier = Modifier.size(28.dp))
            }
        }
    }
}

@Composable
private fun DraggableWidgetCard(
    offsetY: Float,
    minY: Float,
    maxY: Float,
    hazeState: HazeState,
    ecoMode: Boolean,
    onYChange: (Float) -> Unit,
    content: @Composable () -> Unit
) {
    var currentY by remember { mutableFloatStateOf(offsetY) }
    LaunchedEffect(offsetY) { currentY = offsetY }

    Box(
        modifier = Modifier
            .graphicsLayer { translationY = currentY }
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .pointerInput(minY, maxY) {
                detectDragGestures(
                    onDragEnd = { onYChange(currentY) },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        currentY = (currentY + dragAmount.y).coerceIn(minY, maxY)
                    }
                )
            }
            .hyperBlur(hazeState = hazeState, shape = RoundedCornerShape(24.dp), isOnWebPage = false, ecoMode = ecoMode)
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        content()
    }
}
