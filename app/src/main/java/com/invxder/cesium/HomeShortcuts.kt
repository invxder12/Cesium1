package com.invxder.cesium

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import dev.chrisbanes.haze.HazeState
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.UUID

data class HomeShortcut(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val url: String,
    val accentHex: Long = 0xFF3B82F6
) {
    fun getDomain(): String = runCatching {
        URI(url).host?.removePrefix("www.") ?: url
    }.getOrDefault(url)

    fun getFaviconUrl(): String {
        val domain = getDomain()
        return "https://google.com"
    }
}

val PRESET_SHORTCUTS = listOf(
    HomeShortcut("preset_yt", "YouTube", "https://youtube.com", 0xFFEF4444),
    HomeShortcut("preset_google", "Google", "https://google.com", 0xFF3B82F6),
    HomeShortcut("preset_github", "GitHub", "https://github.com", 0xFF6366F1),
    HomeShortcut("preset_gpt", "ChatGPT", "https://chatgpt.com", 0xFF10B981),
    HomeShortcut("preset_tg", "Telegram", "https://telegram.org", 0xFF0EA5E9),
    HomeShortcut("preset_wiki", "Wikipedia", "https://wikipedia.org", 0xFF64748B),
    HomeShortcut("preset_reddit", "Reddit", "https://reddit.com", 0xFFF97316),
    HomeShortcut("preset_twitch", "Twitch", "https://twitch.tv", 0xFF8B5CF6)
)

val DEFAULT_HOME_SHORTCUTS = PRESET_SHORTCUTS.take(6)

fun serializeShortcuts(list: List<HomeShortcut>): String {
    val arr = JSONArray()
    list.forEach { item ->
        arr.put(JSONObject().apply {
            put("id", item.id)
            put("title", item.title)
            put("url", item.url)
            put("color", item.accentHex)
        })
    }
    return arr.toString()
}

fun deserializeShortcuts(raw: String?): List<HomeShortcut> {
    if (raw == null) return DEFAULT_HOME_SHORTCUTS
    return runCatching {
        val arr = JSONArray(raw)
        val result = mutableListOf<HomeShortcut>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            result.add(
                HomeShortcut(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    title = obj.getString("title"),
                    url = obj.getString("url"),
                    accentHex = obj.optLong("color", 0xFF3B82F6)
                )
            )
        }
        result
    }.getOrDefault(DEFAULT_HOME_SHORTCUTS)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeShortcutsGrid(
    shortcuts: List<HomeShortcut>,
    hazeState: HazeState,
    ecoMode: Boolean,
    strings: CesiumStrings,
    onOpenShortcut: (HomeShortcut) -> Unit,
    onRemoveShortcut: (HomeShortcut) -> Unit,
    onOpenAddDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Максимум 8 элементов в сетке 4x2 (включая кнопку "+")
    val showAddButton = shortcuts.size < 8
    val totalSlots = shortcuts.size + if (showAddButton) 1 else 0
    val rows = (totalSlots + 3) / 4

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        for (rowIndex in 0 until rows) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                for (colIndex in 0 until 4) {
                    val slotIndex = rowIndex * 4 + colIndex
                    when {
                        slotIndex < shortcuts.size -> {
                            val item = shortcuts[slotIndex]
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(20.dp))
                                    .combinedClickable(
                                        onClick = { onOpenShortcut(item) },
                                        onLongClick = { onRemoveShortcut(item) }
                                    )
                                    .padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .hyperBlur(
                                            hazeState = hazeState,
                                            shape = RoundedCornerShape(18.dp),
                                            isOnWebPage = false,
                                            ecoMode = ecoMode
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    // Цветной градиент-подложка и первая буква (видно сразу даже без интернета)
                                    val accent = Color(item.accentHex)
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(accent, accent.copy(alpha = 0.65f))
                                                )
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = item.title.take(1).uppercase(),
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp
                                        )
                                    }
                                    // Реальная иконка сайта поверх, когда загрузится
                                    AsyncImage(
                                        model = item.getFaviconUrl(),
                                        contentDescription = item.title,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = item.title,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        slotIndex == shortcuts.size && showAddButton -> {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(20.dp))
                                    .clickable { onOpenAddDialog() }
                                    .padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .hyperBlur(
                                            hazeState = hazeState,
                                            shape = RoundedCornerShape(18.dp),
                                            isOnWebPage = false,
                                            ecoMode = ecoMode
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = strings.addShortcutTitle,
                                        tint = Color.White.copy(alpha = 0.85f),
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = strings.addBtn,
                                    color = Color.White.copy(alpha = 0.8f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                        else -> {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}
@Composable
fun AddShortcutDialog(
    strings: CesiumStrings,
    existingShortcuts: List<HomeShortcut>,
    onAddShortcut: (HomeShortcut) -> Unit,
    onDismiss: () -> Unit
) {
    var titleInput by remember { mutableStateOf("") }
    var urlInput by remember { mutableStateOf("") }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xFF151821))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(20.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.addShortcutTitle,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Rounded.Close, "Close", tint = Color.White.copy(alpha = 0.75f))
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = titleInput,
                onValueChange = { titleInput = it },
                label = { Text(strings.shortcutNameLabel, fontSize = 12.sp) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                label = { Text("URL (https://...)", fontSize = 12.sp) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = {
                    val cleanUrl = urlInput.trim().let {
                        if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it"
                    }
                    val cleanTitle = titleInput.trim().ifEmpty {
                        cleanUrl.removePrefix("https://").removePrefix("http://").removePrefix("www.").substringBefore("/")
                    }
                    if (urlInput.trim().isNotEmpty()) {
                        onAddShortcut(HomeShortcut(title = cleanTitle, url = cleanUrl, accentHex = 0xFF38BDF8))
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3B82F6)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(44.dp)
            ) {
                Text(strings.addBtn, color = Color.White, fontWeight = FontWeight.SemiBold)
            }
            val availablePresets = PRESET_SHORTCUTS.filter { preset ->
                existingShortcuts.none { it.url.equals(preset.url, ignoreCase = true) }
            }
            if (availablePresets.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = strings.popularSitesTitle,
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(8.dp))
                availablePresets.forEach { preset ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.07f))
                            .clickable {
                                onAddShortcut(preset.copy(id = UUID.randomUUID().toString()))
                                onDismiss()
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Public, null, tint = Color(preset.accentHex), modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(preset.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text(preset.getDomain(), color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp)
                        }
                        Icon(Icons.Rounded.Add, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

