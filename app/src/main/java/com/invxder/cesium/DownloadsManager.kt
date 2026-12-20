package com.invxder.cesium

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.os.Environment
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.WebResponse
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class DownloadStatus {
    DOWNLOADING, COMPLETED, FAILED
}

data class DownloadedFileItem(
    val id: String = UUID.randomUUID().toString(),
    val fileName: String,
    val url: String,
    val mimeType: String,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val status: DownloadStatus = DownloadStatus.COMPLETED,
    val timestamp: Long = System.currentTimeMillis()
)

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return ""
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
        mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
        kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
        else -> "$bytes B"
    }
}

class CesiumDownloadsStore(context: Context) {
    private val prefs = context.getSharedPreferences("cesium_downloads", Context.MODE_PRIVATE)

    @Synchronized
    fun loadAll(): List<DownloadedFileItem> {
        val raw = prefs.getString("items_json", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<DownloadedFileItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val statusStr = obj.optString("status", DownloadStatus.COMPLETED.name)
                val status = runCatching { DownloadStatus.valueOf(statusStr) }.getOrDefault(DownloadStatus.COMPLETED)
                list.add(
                    DownloadedFileItem(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        fileName = obj.getString("fileName"),
                        url = obj.getString("url"),
                        mimeType = obj.optString("mimeType", "*/*"),
                        downloadedBytes = obj.optLong("downloadedBytes", 0L),
                        totalBytes = obj.optLong("totalBytes", -1L),
                        status = status,
                        timestamp = obj.optLong("timestamp", System.currentTimeMillis())
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun saveAll(items: List<DownloadedFileItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("fileName", item.fileName)
                put("url", item.url)
                put("mimeType", item.mimeType)
                put("downloadedBytes", item.downloadedBytes)
                put("totalBytes", item.totalBytes)
                put("status", item.status.name)
                put("timestamp", item.timestamp)
            })
        }
        prefs.edit().putString("items_json", arr.toString()).apply()
    }
}

object CesiumDownloadEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val cancelledIds = ConcurrentHashMap.newKeySet<String>()

    fun cancelDownload(itemId: String, fileName: String? = null) {
        cancelledIds.add(itemId)
        activeJobs.remove(itemId)?.cancel()
        if (!fileName.isNullOrBlank()) {
            runCatching {
                val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val file = File(downloadsDir, fileName)
                if (file.exists()) file.delete()
            }
        }
    }

    fun cancelAll() {
        activeJobs.keys.forEach { cancelledIds.add(it) }
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
    }

    fun startDownload(
        context: Context,
        response: WebResponse,
        store: CesiumDownloadsStore,
        strings: CesiumStrings,
        onListUpdated: (List<DownloadedFileItem>) -> Unit
    ) {
        val url = response.uri
        if (url.isBlank() || url.startsWith("blob:") || url.startsWith("data:")) {
            Toast.makeText(context, strings.downloadErrorToast, Toast.LENGTH_SHORT).show()
            return
        }

        val contentDisposition = response.headers["Content-Disposition"] ?: response.headers["content-disposition"]
        val mimeType = response.headers["Content-Type"] ?: response.headers["content-type"] ?: "application/octet-stream"
        val cleanMime = mimeType.substringBefore(";").trim()
        val headerSize = (response.headers["Content-Length"] ?: response.headers["content-length"])?.toLongOrNull() ?: -1L
        val cookieHeader = response.headers["Cookie"] ?: response.headers["cookie"]
        val refererHeader = response.headers["Referer"] ?: response.headers["referer"]
        val fallbackBody: InputStream? = response.body

        var fileName = URLUtil.guessFileName(url, contentDisposition, cleanMime)
        if (fileName.isBlank()) fileName = "download_${System.currentTimeMillis()}"

        val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (!downloadsDir.exists()) downloadsDir.mkdirs()

        var targetFile = File(downloadsDir, fileName)
        var counter = 1
        val baseName = fileName.substringBeforeLast('.')
        val ext = fileName.substringAfterLast('.', "")
        while (targetFile.exists()) {
            val nextName = if (ext.isNotEmpty()) "$baseName ($counter).$ext" else "$fileName ($counter)"
            targetFile = File(downloadsDir, nextName)
            counter++
        }
        val finalFileName = targetFile.name

        val itemId = UUID.randomUUID().toString()
        val initialItem = DownloadedFileItem(
            id = itemId,
            fileName = finalFileName,
            url = url,
            mimeType = cleanMime,
            downloadedBytes = 0L,
            totalBytes = headerSize,
            status = DownloadStatus.DOWNLOADING
        )

        val initialList = listOf(initialItem) + store.loadAll()
        store.saveAll(initialList)
        onListUpdated(initialList)
        Toast.makeText(context, "${strings.downloadStartedToast}: $finalFileName", Toast.LENGTH_SHORT).show()

        val job = scope.launch {
            var connection: HttpURLConnection? = null
            try {
                var inputStream: InputStream? = null
                var totalLength = headerSize

                runCatching {
                    var currentUrl = url
                    var redirects = 0
                    while (redirects < 6 && isActive && !cancelledIds.contains(itemId)) {
                        val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                            instanceFollowRedirects = false
                            connectTimeout = 15000
                            readTimeout = 30000
                            setRequestProperty(
                                "User-Agent",
                                "Mozilla/5.0 (Linux; Android 14; Mobile; rv:130.0) Gecko/130.0 Firefox/130.0"
                            )
                            if (!cookieHeader.isNullOrBlank()) setRequestProperty("Cookie", cookieHeader)
                            if (!refererHeader.isNullOrBlank()) setRequestProperty("Referer", refererHeader)
                        }
                        val code = conn.responseCode
                        if (code in 300..399) {
                            val location = conn.getHeaderField("Location") ?: break
                            currentUrl = URL(URL(currentUrl), location).toString()
                            conn.disconnect()
                            redirects++
                        } else if (code in 200..299) {
                            connection = conn
                            inputStream = conn.inputStream
                            totalLength = conn.contentLengthLong.takeIf { it > 0 } ?: headerSize
                            break
                        } else {
                            conn.disconnect()
                            break
                        }
                    }
                }
                val activeStream = inputStream ?: fallbackBody ?: throw IllegalStateException("No stream")
                activeStream.use { input ->
                    BufferedOutputStream(FileOutputStream(targetFile), 256 * 1024).use { output ->
                        val buffer = ByteArray(256 * 1024)
                        var downloaded = 0L
                        var lastUiUpdate = 0L
                        var bytesRead: Int
                        while (input.read(buffer).also { bytesRead = it } != -1) {
                            if (!isActive || cancelledIds.contains(itemId)) {
                                throw CancellationException("Cancelled by user")
                            }
                            output.write(buffer, 0, bytesRead)
                            downloaded += bytesRead
                            val now = System.currentTimeMillis()
                            if (now - lastUiUpdate >= 350L) {
                                lastUiUpdate = now
                                if (!cancelledIds.contains(itemId)) {
                                    val updated = store.loadAll().map { row ->
                                        if (row.id == itemId) row.copy(
                                            downloadedBytes = downloaded,
                                            totalBytes = totalLength,
                                            status = DownloadStatus.DOWNLOADING
                                        ) else row
                                    }
                                    withContext(Dispatchers.Main) {
                                        if (!cancelledIds.contains(itemId)) {
                                            onListUpdated(updated)
                                        }
                                    }
                                }
                            }
                        }
                        output.flush()
                        if (cancelledIds.contains(itemId)) {
                            throw CancellationException("Cancelled by user")
                        }
                        MediaScannerConnection.scanFile(
                            context,
                            arrayOf(targetFile.absolutePath),
                            arrayOf(cleanMime),
                            null
                        )
                        val finalList = store.loadAll().map { row ->
                            if (row.id == itemId) row.copy(
                                downloadedBytes = downloaded,
                                totalBytes = downloaded,
                                status = DownloadStatus.COMPLETED
                            ) else row
                        }
                        store.saveAll(finalList)
                        withContext(Dispatchers.Main) {
                            onListUpdated(finalList)
                        }
                    }
                }
            } catch (e: CancellationException) {
                if (targetFile.exists()) targetFile.delete()
            } catch (e: Exception) {
                if (targetFile.exists()) targetFile.delete()
                if (!cancelledIds.contains(itemId)) {
                    val failedList = store.loadAll().map { row ->
                        if (row.id == itemId) row.copy(status = DownloadStatus.FAILED) else row
                    }
                    store.saveAll(failedList)
                    withContext(Dispatchers.Main) {
                        onListUpdated(failedList)
                        Toast.makeText(context, strings.downloadErrorToast, Toast.LENGTH_SHORT).show()
                    }
                }
            } finally {
                activeJobs.remove(itemId)
                cancelledIds.remove(itemId)
                connection?.disconnect()
            }
        }
        activeJobs[itemId] = job
    }
}
fun enqueueGeckoDownload(
    context: Context,
    response: WebResponse,
    store: CesiumDownloadsStore,
    strings: CesiumStrings,
    onAdded: (List<DownloadedFileItem>) -> Unit
) {
    CesiumDownloadEngine.startDownload(
        context = context,
        response = response,
        store = store,
        strings = strings,
        onListUpdated = onAdded
    )
}
@Composable
fun DownloadsWindowOverlay(
    visible: Boolean,
    isHomeScreen: Boolean,
    strings: CesiumStrings,
    downloads: List<DownloadedFileItem>,
    wallpaperPreset: WallpaperPreset,
    customWallpaperUri: String?,
    ecoMode: Boolean,
    onDeleteItem: (DownloadedFileItem) -> Unit,
    onClearAll: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val windowHazeState = remember { HazeState() }
    val dateFormat = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }
    val disableBlur = !isHomeScreen || ecoMode
// Притемнённая подложка для карточек и шапки с сохранением блюра и бликов
    val darkGlassOverlay = Color(0xFF0E1118).copy(alpha = 0.56f)
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            initialOffsetY = { fullHeight -> (fullHeight * 0.18f).toInt() },
            animationSpec = spring(
                dampingRatio = 0.88f,
                stiffness = Spring.StiffnessMediumLow
            )
        ) + scaleIn(
            initialScale = 0.95f,
            animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
        ) + fadeIn(
            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
        ),
        exit = slideOutVertically(
            targetOffsetY = { fullHeight -> (fullHeight * 0.14f).toInt() },
            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
        ) + scaleOut(
            targetScale = 0.95f,
            animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing)
        ) + fadeOut(
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
        )
    ) {
        Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0A0C10))) {
            Box(modifier = Modifier.fillMaxSize().haze(state = windowHazeState)) {
                if (isHomeScreen) {
                    AnimatedLiquidWallpaper(
                        preset = wallpaperPreset,
                        customImageUri = customWallpaperUri,
                        ecoMode = ecoMode
                    )
                }
            }
// Лёгкое притемнение общего фона, чтобы окно загрузок не слепило и было глубже
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.34f))
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .hyperBlur(
                            hazeState = windowHazeState,
                            shape = RoundedCornerShape(24.dp),
                            isOnWebPage = !isHomeScreen,
                            ecoMode = disableBlur
                        )
                        .background(if (!disableBlur) darkGlassOverlay else Color.Transparent)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onClose, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowBackIosNew,
                            contentDescription = "Back",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.downloadsTitle,
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = context.packageName,
                            color = Color(0xFF38BDF8),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    if (downloads.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                CesiumDownloadEngine.cancelAll()
                                onClearAll()
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = "Clear",
                                tint = Color(0xFFF87171),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                if (downloads.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .hyperBlur(
                                hazeState = windowHazeState,
                                shape = RoundedCornerShape(28.dp),
                                isOnWebPage = !isHomeScreen,
                                ecoMode = disableBlur
                            )
                            .background(if (!disableBlur) darkGlassOverlay else Color.Transparent),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Rounded.DownloadDone,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.55f),
                                modifier = Modifier.size(46.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = strings.noDownloadsText,
                                color = Color.White.copy(alpha = 0.75f),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(downloads, key = { it.id }) { item ->
                            val isDownloading = item.status == DownloadStatus.DOWNLOADING
                            val isFailed = item.status == DownloadStatus.FAILED
                            val progress = if (item.totalBytes > 0L) {
                                (item.downloadedBytes.toFloat() / item.totalBytes.toFloat()).coerceIn(0f, 1f)
                            } else -1f
                            val subtitle = when {
                                isDownloading -> {
                                    val doneStr = formatFileSize(item.downloadedBytes).ifEmpty { "0 KB" }
                                    val totalStr = formatFileSize(item.totalBytes)
                                    val pct = if (progress >= 0f) " (${(progress * 100).toInt()}%)" else ""
                                    if (totalStr.isNotEmpty()) "$doneStr / $totalStr$pct" else doneStr
                                }
                                isFailed -> strings.downloadErrorToast
                                else -> {
                                    val sizeStr = formatFileSize(item.totalBytes)
                                    val dateStr = dateFormat.format(Date(item.timestamp))
                                    if (sizeStr.isNotEmpty()) "$sizeStr • $dateStr" else dateStr
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .hyperBlur(
                                        hazeState = windowHazeState,
                                        shape = RoundedCornerShape(22.dp),
                                        isOnWebPage = !isHomeScreen,
                                        ecoMode = disableBlur
                                    )
                                    .background(if (!disableBlur) darkGlassOverlay else Color.Transparent)
                                    .clickable(enabled = item.status == DownloadStatus.COMPLETED) {
                                        openDownloadedFile(context, item, strings)
                                    }
                                    .padding(14.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(RoundedCornerShape(13.dp))
                                            .background(
                                                when {
                                                    isFailed -> Color(0xFFEF4444).copy(alpha = 0.25f)
                                                    isDownloading -> Color(0xFF38BDF8).copy(alpha = 0.25f)
                                                    else -> Color(0xFF22C55E).copy(alpha = 0.22f)
                                                }
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isFailed) Icons.Rounded.ErrorOutline else fileIconForName(item.fileName),
                                            contentDescription = null,
                                            tint = when {
                                                isFailed -> Color(0xFFF87171)
                                                isDownloading -> Color(0xFF38BDF8)
                                                else -> Color(0xFF4ADE80)
                                            },
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.fileName,
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 14.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = subtitle,
                                            color = if (isFailed) Color(0xFFFCA5A5) else Color.White.copy(alpha = 0.65f),
                                            fontSize = 11.sp
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            CesiumDownloadEngine.cancelDownload(item.id, item.fileName)
                                            onDeleteItem(item)
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove",
                                            tint = Color.White.copy(alpha = 0.6f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                if (isDownloading) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    if (progress >= 0f) {
                                        LinearProgressIndicator(
                                            progress = { progress },
                                            color = Color(0xFF38BDF8),
                                            trackColor = Color.White.copy(alpha = 0.14f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(5.dp)
                                                .clip(CircleShape)
                                        )
                                    } else {
                                        LinearProgressIndicator(
                                            color = Color(0xFF38BDF8),
                                            trackColor = Color.White.copy(alpha = 0.14f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(5.dp)
                                                .clip(CircleShape)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
private fun fileIconForName(name: String) = when (name.substringAfterLast('.', "").lowercase()) {
    "apk" -> Icons.Rounded.Android
    "jpg", "jpeg", "png", "webp", "gif" -> Icons.Rounded.Image
    "mp4", "mkv", "webm", "mov" -> Icons.Rounded.Movie
    "mp3", "wav", "ogg", "flac" -> Icons.Rounded.AudioFile
    "pdf", "doc", "docx", "txt" -> Icons.Rounded.Description
    "zip", "rar", "7z" -> Icons.Rounded.FolderZip
    else -> Icons.Rounded.InsertDriveFile
}
private fun openDownloadedFile(context: Context, item: DownloadedFileItem, strings: CesiumStrings) {
    runCatching {
        val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val file = File(downloadsDir, item.fileName)
        if (file.exists()) {
            val ext = file.extension.lowercase()
            val resolvedMime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: item.mimeType
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, resolvedMime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } else {
            val intent = Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }.onFailure {
        Toast.makeText(context, strings.cannotOpenFileToast, Toast.LENGTH_SHORT).show()
    }
}