package com.invxder.cesium

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.util.Base64
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mozilla.geckoview.*
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlin.math.cos
import kotlin.math.sin

sealed interface WebJsDialog {
    val message: String
    val result: GeckoResult<GeckoSession.PromptDelegate.PromptResponse>

    data class Alert(
        override val message: String,
        val prompt: GeckoSession.PromptDelegate.AlertPrompt,
        override val result: GeckoResult<GeckoSession.PromptDelegate.PromptResponse>
    ) : WebJsDialog

    data class Confirm(
        override val message: String,
        val prompt: GeckoSession.PromptDelegate.ButtonPrompt,
        override val result: GeckoResult<GeckoSession.PromptDelegate.PromptResponse>
    ) : WebJsDialog

    data class TextInput(
        override val message: String,
        val defaultValue: String,
        val prompt: GeckoSession.PromptDelegate.TextPrompt,
        override val result: GeckoResult<GeckoSession.PromptDelegate.PromptResponse>
    ) : WebJsDialog
}

data class WebContextMenuTarget(
    val imageUrl: String?,
    val linkUrl: String?,
    val pageUrl: String?
)

private object CesiumContextImageDownloader {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun saveImage(
        context: Context,
        rawUrl: String,
        refererUrl: String?,
        store: CesiumDownloadsStore,
        strings: CesiumStrings,
        onListUpdated: (List<DownloadedFileItem>) -> Unit
    ) {
        val url = rawUrl.trim()
        if (url.isBlank() || url.startsWith("blob:")) {
            Toast.makeText(context, strings.downloadErrorToast, Toast.LENGTH_SHORT).show()
            return
        }

        if (url.startsWith("data:", ignoreCase = true)) {
            runCatching {
                val header = url.substringAfter("data:").substringBefore(",")
                val base64Part = url.substringAfter(",")
                val mime = header.substringBefore(";").ifBlank { "image/png" }
                val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "png"
                val bytes = Base64.decode(base64Part, Base64.DEFAULT)

                val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (!downloadsDir.exists()) downloadsDir.mkdirs()
                val fileName = "cesium_img_${System.currentTimeMillis()}.$ext"
                val targetFile = File(downloadsDir, fileName)
                targetFile.writeBytes(bytes)

                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(targetFile.absolutePath),
                    arrayOf(mime),
                    null
                )

                val completedItem = DownloadedFileItem(
                    fileName = fileName,
                    url = "data:image",
                    mimeType = mime,
                    downloadedBytes = bytes.size.toLong(),
                    totalBytes = bytes.size.toLong(),
                    status = DownloadStatus.COMPLETED
                )
                val updated = listOf(completedItem) + store.loadAll()
                store.saveAll(updated)
                onListUpdated(updated)
                Toast.makeText(context, "${strings.downloadStartedToast}: $fileName", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, strings.downloadErrorToast, Toast.LENGTH_SHORT).show()
            }
            return
        }

        var guessedName = URLUtil.guessFileName(url, null, "image/jpeg")
        if (guessedName.isBlank() || guessedName == "downloadfile.bin") {
            guessedName = "image_${System.currentTimeMillis()}.jpg"
        }

        val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (!downloadsDir.exists()) downloadsDir.mkdirs()

        var targetFile = File(downloadsDir, guessedName)
        var counter = 1
        val baseName = guessedName.substringBeforeLast('.')
        val ext = guessedName.substringAfterLast('.', "")
        while (targetFile.exists()) {
            val nextName = if (ext.isNotEmpty()) "$baseName ($counter).$ext" else "$guessedName ($counter)"
            targetFile = File(downloadsDir, nextName)
            counter++
        }
        val finalFileName = targetFile.name
        val itemId = UUID.randomUUID().toString()

        val initialItem = DownloadedFileItem(
            id = itemId,
            fileName = finalFileName,
            url = url,
            mimeType = "image/jpeg",
            downloadedBytes = 0L,
            totalBytes = -1L,
            status = DownloadStatus.DOWNLOADING
        )
        val initialList = listOf(initialItem) + store.loadAll()
        store.saveAll(initialList)
        onListUpdated(initialList)
        Toast.makeText(context, "${strings.downloadStartedToast}: $finalFileName", Toast.LENGTH_SHORT).show()

        scope.launch {
            var connection: HttpURLConnection? = null
            try {
                var currentUrl = url
                var redirects = 0
                while (redirects < 6) {
                    val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = false
                        connectTimeout = 15000
                        readTimeout = 30000
                        setRequestProperty(
                            "User-Agent",
                            "Mozilla/5.0 (Linux; Android 14; Mobile; rv:130.0) Gecko/130.0 Firefox/130.0"
                        )
                        if (!refererUrl.isNullOrBlank()) setRequestProperty("Referer", refererUrl)
                    }
                    val code = conn.responseCode
                    if (code in 300..399) {
                        val location = conn.getHeaderField("Location") ?: break
                        currentUrl = URL(URL(currentUrl), location).toString()
                        conn.disconnect()
                        redirects++
                    } else if (code in 200..299) {
                        connection = conn
                        break
                    } else {
                        conn.disconnect()
                        break
                    }
                }
                val activeConn = connection ?: throw IllegalStateException("HTTP error")
                val resolvedMime = activeConn.contentType?.substringBefore(";")?.trim().orEmpty().ifBlank { "image/jpeg" }
                var downloaded = 0L
                activeConn.inputStream.use { input ->
                    BufferedOutputStream(FileOutputStream(targetFile), 128 * 1024).use { output ->
                        val buffer = ByteArray(128 * 1024)
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            output.write(buffer, 0, read)
                            downloaded += read
                        }
                        output.flush()
                    }
                }
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(targetFile.absolutePath),
                    arrayOf(resolvedMime),
                    null
                )
                val finalList = store.loadAll().map { row ->
                    if (row.id == itemId) row.copy(
                        mimeType = resolvedMime,
                        downloadedBytes = downloaded,
                        totalBytes = downloaded,
                        status = DownloadStatus.COMPLETED
                    ) else row
                }
                store.saveAll(finalList)
                withContext(Dispatchers.Main) { onListUpdated(finalList) }
            } catch (_: Exception) {
                if (targetFile.exists()) targetFile.delete()
                val failedList = store.loadAll().map { row ->
                    if (row.id == itemId) row.copy(status = DownloadStatus.FAILED) else row
                }
                store.saveAll(failedList)
                withContext(Dispatchers.Main) {
                    onListUpdated(failedList)
                    Toast.makeText(context, strings.downloadErrorToast, Toast.LENGTH_SHORT).show()
                }
            } finally {
                connection?.disconnect()
            }
        }
    }
}
@Composable
private fun PrivateIndexLiquidWallpaper(ecoMode: Boolean) {
    if (ecoMode) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF0A0514),
                            Color(0xFF1D0B3B),
                            Color(0xFF090412)
                        )
                    )
                )
        )
        return
    }
    val transition = rememberInfiniteTransition(label = "index_purple_liquid")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "index_phase"
    )
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF07040F),
                    Color(0xFF130729),
                    Color(0xFF080412)
                )
            )
        )
        val orb1 = Offset(
            x = w * (0.28f + 0.16f * cos(phase)),
            y = h * (0.30f + 0.12f * sin(phase))
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF9333EA).copy(alpha = 0.52f),
                    Color(0xFF6B21A8).copy(alpha = 0.18f),
                    Color.Transparent
                ),
                center = orb1,
                radius = w * 0.85f
            ),
            radius = w * 0.85f,
            center = orb1
        )
        val orb2 = Offset(
            x = w * (0.74f + 0.15f * sin(phase * 0.9f)),
            y = h * (0.66f + 0.14f * cos(phase * 0.9f))
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFC026D3).copy(alpha = 0.42f),
                    Color(0xFF4C1D95).copy(alpha = 0.16f),
                    Color.Transparent
                ),
                center = orb2,
                radius = w * 0.80f
            ),
            radius = w * 0.80f,
            center = orb2
        )
    }
}
@Composable
private fun MinimalistFoxHeadIcon(
    modifier: Modifier = Modifier,
    strokeColor: Color = Color(0xFFD8B4FE),
    accentColor: Color = Color(0xFFA855F7)
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val headContour = Path().apply {
            moveTo(w * 0.22f, h * 0.42f)
            lineTo(w * 0.16f, h * 0.10f)
            lineTo(w * 0.40f, h * 0.28f)
            lineTo(w * 0.60f, h * 0.28f)
            lineTo(w * 0.84f, h * 0.10f)
            lineTo(w * 0.78f, h * 0.42f)
            lineTo(w * 0.90f, h * 0.56f)
            lineTo(w * 0.50f, h * 0.90f)
            lineTo(w * 0.10f, h * 0.56f)
            close()
        }
        drawPath(
            path = headContour,
            color = accentColor.copy(alpha = 0.20f)
        )
        drawPath(
            path = headContour,
            color = strokeColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        val muzzleLines = Path().apply {
            moveTo(w * 0.22f, h * 0.42f)
            lineTo(w * 0.50f, h * 0.68f)
            lineTo(w * 0.78f, h * 0.42f)
            moveTo(w * 0.50f, h * 0.68f)
            lineTo(w * 0.50f, h * 0.90f)
        }
        drawPath(
            path = muzzleLines,
            color = strokeColor.copy(alpha = 0.65f),
            style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawLine(
            color = Color(0xFFF3E8FF),
            start = Offset(w * 0.30f, h * 0.50f),
            end = Offset(w * 0.41f, h * 0.55f),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color(0xFFF3E8FF),
            start = Offset(w * 0.70f, h * 0.50f),
            end = Offset(w * 0.59f, h * 0.55f),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}
@Composable
fun CesiumBrowserApp(
    runtime: GeckoRuntime,
    incomingUrlEvent: Pair<Long, String>? = null,
    onIncomingUrlConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val view = LocalView.current
    val prefs = remember { CesiumPrefs(context) }
    val downloadsStore = remember { CesiumDownloadsStore(context) }
    val hazeState = remember { HazeState() }
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val appVersionName = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0.3"
        }.getOrDefault("1.0.3")
    }
    val tabs = remember { mutableStateListOf<BrowserTab>() }
    var activeTabIndex by remember { mutableIntStateOf(0) }
    var showTabsOverlay by remember { mutableStateOf(false) }
    val onboardingPrefs = remember { context.getSharedPreferences("cesium_onboarding", Context.MODE_PRIVATE) }
    var showOnboarding by remember { mutableStateOf(!onboardingPrefs.getBoolean("done", false)) }
    var isHomeScreen by remember { mutableStateOf(true) }
    var urlInput by remember { mutableStateOf("") }
    val canGoBackMap = remember { mutableStateMapOf<String, Boolean>() }
    val canGoForwardMap = remember { mutableStateMapOf<String, Boolean>() }
    val progressMap = remember { mutableStateMapOf<String, Int>() }
    var isFullScreen by remember { mutableStateOf(false) }
    var showDownloadsWindow by remember { mutableStateOf(false) }
    var downloadsList by remember { mutableStateOf(downloadsStore.loadAll()) }
    var historyList by remember { mutableStateOf(prefs.loadHistory()) }
    var activeJsDialog by remember { mutableStateOf<WebJsDialog?>(null) }
    var contextMenuTarget by remember { mutableStateOf<WebContextMenuTarget?>(null) }
    var pendingFilePrompt by remember { mutableStateOf<GeckoSession.PromptDelegate.FilePrompt?>(null) }
    var pendingFileResult by remember { mutableStateOf<GeckoResult<GeckoSession.PromptDelegate.PromptResponse>?>(null) }
    val fileUploadLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        val prompt = pendingFilePrompt
        val res = pendingFileResult
        if (prompt != null && res != null) {
            if (uris.isNotEmpty()) {
                res.complete(prompt.confirm(context, uris.toTypedArray()))
            } else {
                res.complete(prompt.dismiss())
            }
        }
        pendingFilePrompt = null
        pendingFileResult = null
    }
    var appLanguage by remember { mutableStateOf(prefs.appLanguage) }
    var appIcon by remember { mutableStateOf(prefs.appIcon) }
    val strings = remember(appLanguage) { stringsFor(appLanguage) }
    val latestStrings by rememberUpdatedState(strings)
    var showHomeShortcuts by remember { mutableStateOf(prefs.showHomeShortcuts) }
    var homeShortcuts by remember { mutableStateOf(prefs.homeShortcuts) }
    var showAddShortcutDialog by remember { mutableStateOf(false) }
    var ecoMode by remember { mutableStateOf(prefs.ecoMode) }
    var activeSheet by remember { mutableStateOf(ActiveSheet.NONE) }
    var wallpaperPreset by remember { mutableStateOf(prefs.wallpaperPreset) }
    var customWallpaperUri by remember { mutableStateOf(prefs.customWallpaperUri) }
    var searchEngine by remember { mutableStateOf(prefs.searchEngine) }
    var customSearchUrl by remember { mutableStateOf(prefs.customSearchUrl) }
    var blockAds by remember { mutableStateOf(prefs.blockTrackersAndAds) }
    var blockMiners by remember { mutableStateOf(prefs.blockCryptominers) }
    var blockFingerprinting by remember { mutableStateOf(prefs.blockFingerprinting) }
    var httpsOnly by remember { mutableStateOf(prefs.httpsOnlyMode) }
    var installedExtensions by remember { mutableStateOf(prefs.installedExtensions) }
    var installingExtensionId by remember { mutableStateOf<String?>(null) }
    var blockedTrackers by remember { mutableIntStateOf(prefs.blockedTrackersCount) }
    fun attachSessionDelegates(targetSession: GeckoSession, tabId: String, isPrivateTab: Boolean) {
        targetSession.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                if (!url.isNullOrBlank() && url != "about:blank") {
                    val idx = tabs.indexOfFirst { it.id == tabId }
                    if (idx >= 0) {
                        val currentTitle = tabs[idx].title
                        tabs[idx] = tabs[idx].copy(url = url, isHome = false)
                        if (!isPrivateTab) {
                            historyList = prefs.recordHistoryVisit(url, currentTitle)
                        }
                        if (idx == activeTabIndex.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))) {
                            urlInput = url
                            isHomeScreen = false
                        }
                    }
                }
            }
            override fun onCanGoBack(session: GeckoSession, value: Boolean) {
                canGoBackMap[tabId] = value
            }
            override fun onCanGoForward(session: GeckoSession, value: Boolean) {
                canGoForwardMap[tabId] = value
            }
            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest
            ): GeckoResult<AllowOrDeny> {
                val uri = request.uri
                val lower = uri.lowercase()
                val isInternal = lower.startsWith("http://") ||
                        lower.startsWith("https://") ||
                        lower.startsWith("about:") ||
                        lower.startsWith("moz-extension://") ||
                        lower.startsWith("data:") ||
                        lower.startsWith("blob:")
                if (!isInternal) {
                    runCatching {
                        val intent = if (lower.startsWith("intent://")) {
                            Intent.parseUri(uri, Intent.URI_INTENT_SCHEME)
                        } else {
                            Intent(Intent.ACTION_VIEW, Uri.parse(uri))
                        }
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(intent)
                    }
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                return GeckoResult.fromValue(AllowOrDeny.ALLOW)
            }
            override fun onNewSession(
                session: GeckoSession,
                uri: String
            ): GeckoResult<GeckoSession> {
                val settings = GeckoSessionSettings.Builder()
                    .usePrivateMode(isPrivateTab)
                    .build()
                val newSession = GeckoSession(settings)
                if (tabs.size < 100) {
                    val newTab = BrowserTab(
                        session = newSession,
                        url = uri,
                        isHome = false,
                        isPrivate = isPrivateTab
                    )
                    attachSessionDelegates(newSession, newTab.id, isPrivateTab)
                    tabs.add(newTab)
                    activeTabIndex = tabs.lastIndex
                    isHomeScreen = false
                    urlInput = uri
                } else {
                    newSession.open(runtime)
                }
                return GeckoResult.fromValue(newSession)
            }
        }
        targetSession.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                if (!title.isNullOrBlank()) {
                    val idx = tabs.indexOfFirst { it.id == tabId }
                    if (idx >= 0) {
                        val currentUrl = tabs[idx].url
                        tabs[idx] = tabs[idx].copy(title = title)
                        if (!isPrivateTab && currentUrl.isNotBlank()) {
                            historyList = prefs.recordHistoryVisit(currentUrl, title)
                        }
                    }
                }
            }
            override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
                val currentTabId = tabs.getOrNull(activeTabIndex)?.id
                if (currentTabId == tabId) {
                    isFullScreen = fullScreen
                }
            }
            override fun onContextMenu(
                session: GeckoSession,
                screenX: Int,
                screenY: Int,
                element: GeckoSession.ContentDelegate.ContextElement
            ) {
                val imgSrc = element.srcUri?.takeIf { it.isNotBlank() }
                val linkSrc = element.linkUri?.takeIf { it.isNotBlank() }
                if (imgSrc != null || linkSrc != null) {
                    val currentPageUrl = tabs.firstOrNull { it.id == tabId }?.url
                    contextMenuTarget = WebContextMenuTarget(
                        imageUrl = imgSrc,
                        linkUrl = linkSrc,
                        pageUrl = currentPageUrl
                    )
                }
            }
            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                enqueueGeckoDownload(
                    context = context,
                    response = response,
                    store = downloadsStore,
                    strings = latestStrings,
                    onAdded = { downloadsList = it }
                )
            }
        }
        targetSession.promptDelegate = object : GeckoSession.PromptDelegate {
            override fun onFilePrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.FilePrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                pendingFilePrompt = prompt
                pendingFileResult = result
                val mimeTypes = prompt.mimeTypes
                    ?.filter { it.isNotBlank() && it != "/" }
                    ?.toTypedArray()
                    ?.takeIf { it.isNotEmpty() }
                    ?: arrayOf("/")
                runCatching {
                    fileUploadLauncher.launch(mimeTypes)
                }.onFailure {
                    pendingFilePrompt = null
                    pendingFileResult = null
                    result.complete(prompt.dismiss())
                }
                return result
            }
            override fun onAlertPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.AlertPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                activeJsDialog = WebJsDialog.Alert(prompt.message.orEmpty(), prompt, result)
                return result
            }
            override fun onButtonPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.ButtonPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                activeJsDialog = WebJsDialog.Confirm(prompt.message.orEmpty(), prompt, result)
                return result
            }
            override fun onTextPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.TextPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                activeJsDialog = WebJsDialog.TextInput(
                    message = prompt.message.orEmpty(),
                    defaultValue = prompt.defaultValue.orEmpty(),
                    prompt = prompt,
                    result = result
                )
                return result
            }
        }
        targetSession.contentBlockingDelegate = object : ContentBlocking.Delegate {
            override fun onContentBlocked(session: GeckoSession, event: ContentBlocking.BlockEvent) {
                blockedTrackers += 1
                prefs.blockedTrackersCount = blockedTrackers
            }
        }
        targetSession.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onProgressChange(session: GeckoSession, progress: Int) {
                progressMap[tabId] = progress
            }
        }
    }
    fun createNewTab(
        initialUrl: String = "",
        home: Boolean = true,
        isPrivate: Boolean = false
    ): BrowserTab {
        val settings = GeckoSessionSettings.Builder()
            .usePrivateMode(isPrivate)
            .build()
        val newSession = GeckoSession(settings).apply { open(runtime) }
        val tab = BrowserTab(
            session = newSession,
            url = initialUrl,
            isHome = home,
            isPrivate = isPrivate
        )
        attachSessionDelegates(newSession, tab.id, isPrivate)
        return tab
    }
    fun closeSessionSafely(tab: BrowserTab) {
        if (tab.isPrivate) {
            runCatching {
                runtime.storageController.clearDataFromHost(
                    tab.url,
                    StorageController.ClearFlags.SITE_DATA or StorageController.ClearFlags.COOKIES
                )
            }
        }
        runCatching { tab.session.close() }
    }
    fun closeTabAtIndex(index: Int) {
        if (index !in tabs.indices) return
        val currentSafeIdx = activeTabIndex.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
        val closingTab = tabs[index]
        canGoBackMap.remove(closingTab.id)
        canGoForwardMap.remove(closingTab.id)
        progressMap.remove(closingTab.id)
        if (tabs.size == 1) {
            val freshTab = createNewTab(isPrivate = false)
            tabs[0] = freshTab
            activeTabIndex = 0
            isHomeScreen = true
            urlInput = ""
            closeSessionSafely(closingTab)
        } else {
            tabs.removeAt(index)
            activeTabIndex = when {
                currentSafeIdx > index -> currentSafeIdx - 1
                currentSafeIdx >= tabs.size -> tabs.lastIndex
                else -> currentSafeIdx
            }
            closeSessionSafely(closingTab)
        }
    }
    if (tabs.isEmpty()) {
        tabs.add(createNewTab())
    }
    LaunchedEffect(incomingUrlEvent?.first) {
        val rawIncoming = incomingUrlEvent?.second ?: return@LaunchedEffect
        val cleanedUrl = when {
            rawIncoming.startsWith("http://", true) ||
                    rawIncoming.startsWith("https://", true) ||
                    rawIncoming.startsWith("about:", true) ||
                    rawIncoming.startsWith("moz-extension://", true) -> rawIncoming
            rawIncoming.contains(".") && !rawIncoming.contains(" ") -> "https://$rawIncoming"
            else -> prefs.buildSearchUrl(rawIncoming)
        }
        showOnboarding = false
        showTabsOverlay = false
        activeSheet = ActiveSheet.NONE
        showDownloadsWindow = false
        isFullScreen = false
        val currentIdx = activeTabIndex.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
        val currentTab = tabs.getOrNull(currentIdx)
        if (currentTab != null && currentTab.isHome && currentTab.url.isBlank() && !currentTab.isPrivate) {
            tabs[currentIdx] = currentTab.copy(isHome = false, url = cleanedUrl)
            isHomeScreen = false
            urlInput = cleanedUrl
            runCatching { currentTab.session.setActive(true) }
            currentTab.session.loadUri(cleanedUrl)
        } else {
            val newTab = createNewTab(initialUrl = cleanedUrl, home = false, isPrivate = false)
            if (tabs.size >= 100) {
                val oldest = tabs.removeAt(0)
                canGoBackMap.remove(oldest.id)
                canGoForwardMap.remove(oldest.id)
                progressMap.remove(oldest.id)
                closeSessionSafely(oldest)
            }
            tabs.add(newTab)
            activeTabIndex = tabs.lastIndex
            isHomeScreen = false
            urlInput = cleanedUrl
            runCatching { newTab.session.setActive(true) }
            newTab.session.loadUri(cleanedUrl)
        }
        onIncomingUrlConsumed()
    }
    val safeIndex = activeTabIndex.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
    val activeTab = tabs[safeIndex]
    val session = activeTab.session
    val canGoBack = canGoBackMap[activeTab.id] ?: false
    val canGoForward = canGoForwardMap[activeTab.id] ?: false
    val loadingProgress = progressMap[activeTab.id] ?: 0
    LaunchedEffect(activeTab.id, tabs.size, isHomeScreen) {
        tabs.forEach { tab ->
            val shouldBeActive = (tab.id == activeTab.id) && !isHomeScreen
            runCatching { tab.session.setActive(shouldBeActive) }
        }
    }
    LaunchedEffect(activeTab.id) {
        isHomeScreen = activeTab.isHome
        urlInput = activeTab.url
        isFullScreen = false
        focusManager.clearFocus()
    }
    LaunchedEffect(isFullScreen, isHomeScreen) {
        val window = (context as? Activity)?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        if (isFullScreen && !isHomeScreen) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    fun matchesExtension(geckoExt: WebExtension, catalogItem: ExtensionCatalogItem): Boolean {
        val extId = geckoExt.id.lowercase()
        val extName = geckoExt.metaData.name?.lowercase().orEmpty()
        return extId == catalogItem.amoId.lowercase() ||
                extId.contains(catalogItem.id.lowercase()) ||
                extName.contains(catalogItem.name.lowercase())
    }
    fun resolveExtensionPageUrl(geckoExt: WebExtension, catalogItem: ExtensionCatalogItem): String {
        val optionsUrl = geckoExt.metaData.optionsPageUrl
        if (!optionsUrl.isNullOrBlank()) return optionsUrl
        val cleanBase = geckoExt.metaData.baseUrl.trimEnd('/')
        val cleanEntry = catalogItem.entryPage.trimStart('/')
        return "$cleanBase/$cleanEntry"
    }
    LaunchedEffect(Unit) {
        runtime.webExtensionController.list().accept { list ->
            if (list != null) {
                val activeIds = AVAILABLE_EXTENSIONS.filter { cat ->
                    list.any { ext -> matchesExtension(ext, cat) }
                }.map { it.id }.toSet()
                installedExtensions = activeIds
                prefs.installedExtensions = activeIds
            }
        }
    }
    LaunchedEffect(blockAds, blockMiners, blockFingerprinting) {
        var flags = ContentBlocking.AntiTracking.NONE
        if (blockAds) {
            flags = flags or ContentBlocking.AntiTracking.AD or
                    ContentBlocking.AntiTracking.SOCIAL or
                    ContentBlocking.AntiTracking.ANALYTIC
        }
        if (blockMiners) flags = flags or ContentBlocking.AntiTracking.CRYPTOMINING
        if (blockFingerprinting) flags = flags or ContentBlocking.AntiTracking.FINGERPRINTING
        runtime.settings.contentBlocking.setAntiTracking(flags)
        runtime.settings.contentBlocking.setStrictSocialTrackingProtection(blockAds)
    }
    val screenHeightPx = with(density) { configuration.screenHeightDp.dp.toPx() }
    var homeSearchBarY by remember {
        mutableFloatStateOf(if (prefs.savedSearchBarY > 0f) prefs.savedSearchBarY else screenHeightPx * 0.24f)
    }
    var showClockWidget by remember { mutableStateOf(prefs.showClockWidget) }
    var clockWidgetY by remember {
        mutableFloatStateOf(if (prefs.clockWidgetY > 0f) prefs.clockWidgetY else screenHeightPx * 0.36f)
    }
    var showWeatherWidget by remember { mutableStateOf(prefs.showWeatherWidget) }
    var weatherWidgetY by remember {
        mutableFloatStateOf(if (prefs.weatherWidgetY > 0f) prefs.weatherWidgetY else screenHeightPx * 0.50f)
    }
    var showPrivacyWidget by remember { mutableStateOf(prefs.showPrivacyWidget) }
    var privacyWidgetY by remember {
        mutableFloatStateOf(if (prefs.privacyWidgetY > 0f) prefs.privacyWidgetY else screenHeightPx * 0.64f)
    }
    val photoPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            customWallpaperUri = uri.toString()
            prefs.customWallpaperUri = uri.toString()
        }
    }
    DisposableEffect(Unit) {
        onDispose { tabs.forEach { closeSessionSafely(it) } }
    }
    BackHandler(
        enabled = contextMenuTarget != null || showDownloadsWindow || isFullScreen || showAddShortcutDialog || showTabsOverlay || activeSheet != ActiveSheet.NONE || !isHomeScreen
    ) {
        when {
            contextMenuTarget != null -> contextMenuTarget = null
            showDownloadsWindow -> showDownloadsWindow = false
            isFullScreen -> session.exitFullScreen()
            showAddShortcutDialog -> showAddShortcutDialog = false
            showTabsOverlay -> showTabsOverlay = false
            activeSheet != ActiveSheet.NONE && activeSheet != ActiveSheet.MAIN_MENU -> activeSheet = ActiveSheet.MAIN_MENU
            activeSheet == ActiveSheet.MAIN_MENU -> activeSheet = ActiveSheet.NONE
            canGoBack -> session.goBack()
            else -> {
                isHomeScreen = true
                urlInput = ""
                tabs[safeIndex] = tabs[safeIndex].copy(isHome = true, url = "")
            }
        }
    }
    fun openUrlInActiveTab(finalUrl: String, customTitle: String? = null) {
        isHomeScreen = false
        isFullScreen = false
        urlInput = finalUrl
        val current = tabs[safeIndex]
        tabs[safeIndex] = current.copy(isHome = false, url = finalUrl, title = customTitle ?: current.title)
        runCatching { session.setActive(true) }
        session.loadUri(finalUrl)
    }
    fun openUrlInNewTab(targetUrl: String, isPrivate: Boolean = false) {
        val finalUrl = if (httpsOnly && targetUrl.startsWith("http://", true)) {
            targetUrl.replaceFirst("http://", "https://", true)
        } else targetUrl
        val newTab = createNewTab(initialUrl = finalUrl, home = false, isPrivate = isPrivate)
        if (tabs.size >= 100) {
            val oldest = tabs.removeAt(0)
            canGoBackMap.remove(oldest.id)
            canGoForwardMap.remove(oldest.id)
            progressMap.remove(oldest.id)
            closeSessionSafely(oldest)
        }
        tabs.add(newTab)
        activeTabIndex = tabs.lastIndex
        isHomeScreen = false
        isFullScreen = false
        urlInput = finalUrl
        runCatching { newTab.session.setActive(true) }
        newTab.session.loadUri(finalUrl)
    }
    fun navigateToInput(rawInput: String) {
        val query = rawInput.trim()
        if (query.isEmpty()) return
        focusManager.clearFocus()
        val finalUrl = when {
            query.equals("aboutconfig", true) -> "about:config"
            query.startsWith("about:", true) || query.startsWith("moz-extension://", true) -> query
            query.startsWith("http://", true) -> if (httpsOnly) query.replaceFirst("http://", "https://", true) else query
            query.startsWith("https://", true) -> query
            query.contains(".") && !query.contains(" ") -> "https://$query"
            else -> prefs.buildSearchUrl(query)
        }
        openUrlInActiveTab(finalUrl)
    }
    val minY = with(density) { 40.dp.toPx() }
    val maxY = (screenHeightPx - with(density) { 170.dp.toPx() }).coerceAtLeast(minY)
    val barsVisible = isHomeScreen || !isFullScreen
    val webTopPadding by animateDpAsState(
        targetValue = if (isFullScreen) 0.dp else 100.dp,
        animationSpec = tween(250),
        label = "web_top_padding"
    )
    val useHazeCapture = isHomeScreen && !ecoMode && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0E1013))) {
        if (!isHomeScreen) {
            key(activeTab.id) {
                AndroidView(
                    modifier = Modifier.fillMaxSize().padding(top = webTopPadding),
                    factory = { GeckoView(it).apply { setSession(session) } }
                )
            }
        }
        if (isHomeScreen) {
            val wallpaperContainerModifier = if (useHazeCapture) {
                Modifier.fillMaxSize().haze(state = hazeState)
            } else {
                Modifier.fillMaxSize()
            }
            Box(modifier = wallpaperContainerModifier) {
                if (activeTab.isPrivate) {
                    PrivateIndexLiquidWallpaper(ecoMode = ecoMode)
                } else {
                    AnimatedLiquidWallpaper(preset = wallpaperPreset, customImageUri = customWallpaperUri, ecoMode = ecoMode)
                }
            }
        }
        AnimatedVisibility(visible = isHomeScreen, enter = fadeIn(tween(250)), exit = fadeOut(tween(200))) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (activeTab.isPrivate) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(start = 22.dp, end = 18.dp, top = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MinimalistFoxHeadIcon(modifier = Modifier.size(28.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Cesium Index",
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = Color(0xFFE9D5FF),
                                letterSpacing = 0.8.sp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFA855F7).copy(alpha = 0.22f))
                                .border(1.dp, Color(0xFFD8B4FE).copy(alpha = 0.45f), CircleShape)
                                .clickable { closeTabAtIndex(safeIndex) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Exit Cesium Index",
                                tint = Color(0xFFF3E8FF),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Cesium",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        letterSpacing = 0.6.sp,
                        modifier = Modifier.statusBarsPadding().padding(start = 24.dp, top = 16.dp)
                    )
                    DraggableHomeWidgets(
                        hazeState = hazeState,
                        ecoMode = ecoMode,
                        language = appLanguage,
                        minY = minY,
                        maxY = maxY,
                        showClock = showClockWidget,
                        clockY = clockWidgetY.coerceIn(minY, maxY),
                        onClockYChange = { clockWidgetY = it; prefs.clockWidgetY = it },
                        showWeather = showWeatherWidget,
                        weatherY = weatherWidgetY.coerceIn(minY, maxY),
                        onWeatherYChange = { weatherWidgetY = it; prefs.weatherWidgetY = it },
                        showPrivacy = showPrivacyWidget,
                        privacyY = privacyWidgetY.coerceIn(minY, maxY),
                        onPrivacyYChange = { privacyWidgetY = it; prefs.privacyWidgetY = it },
                        blockedCount = blockedTrackers
                    )
                    if (showHomeShortcuts) {
                        HomeShortcutsGrid(
                            shortcuts = homeShortcuts,
                            hazeState = hazeState,
                            ecoMode = ecoMode,
                            strings = strings,
                            onOpenShortcut = { item -> openUrlInActiveTab(item.url, item.title) },
                            onRemoveShortcut = { item ->
                                val updated = homeShortcuts.filterNot { it.id == item.id }
                                homeShortcuts = updated
                                prefs.homeShortcuts = updated
                                Toast.makeText(context, strings.shortcutRemovedToast, Toast.LENGTH_SHORT).show()
                            },
                            onOpenAddDialog = { showAddShortcutDialog = true },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(bottom = 86.dp)
                        )
                    }
                }
            }
        }
        val targetSearchBarY = when {
            !isHomeScreen -> minY
            activeTab.isPrivate -> screenHeightPx * 0.40f
            else -> homeSearchBarY.coerceIn(minY, maxY)
        }
        val animatedBarY by animateFloatAsState(
            targetValue = targetSearchBarY,
            animationSpec = if (ecoMode) tween(120) else spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessLow),
            label = "search_bar_slide"
        )
        AnimatedVisibility(
            visible = barsVisible,
            enter = slideInVertically(initialOffsetY = { -it * 2 }, animationSpec = tween(260)) + fadeIn(tween(220)),
            exit = slideOutVertically(targetOffsetY = { -it * 2 }, animationSpec = tween(220)) + fadeOut(tween(180))
        ) {
            Box(
                modifier = Modifier
                    .graphicsLayer { translationY = animatedBarY }
                    .padding(horizontal = 16.dp)
                    .fillMaxWidth()
                    .height(50.dp)
                    .pointerInput(isHomeScreen, activeTab.isPrivate, minY, maxY) {
                        if (isHomeScreen && !activeTab.isPrivate) {
                            detectDragGestures(onDragEnd = { prefs.savedSearchBarY = homeSearchBarY }) { change, drag ->
                                change.consume()
                                homeSearchBarY = (homeSearchBarY + drag.y).coerceIn(minY, maxY)
                            }
                        }
                    }
                    .hyperBlur(hazeState = hazeState, shape = CircleShape, isOnWebPage = !isHomeScreen, ecoMode = ecoMode)
                    .then(
                        if (activeTab.isPrivate) Modifier.border(1.dp, Color(0xFFA855F7).copy(alpha = 0.65f), CircleShape)
                        else Modifier
                    )
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Icon(
                        imageVector = when {
                            activeTab.isPrivate -> Icons.Rounded.VisibilityOff
                            urlInput.startsWith("about:") || urlInput.startsWith("moz-extension:") -> Icons.Rounded.Tune
                            else -> Icons.Rounded.Search
                        },
                        contentDescription = "Search",
                        tint = if (activeTab.isPrivate) Color(0xFFD8B4FE) else Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (urlInput.isEmpty()) {
                            Text(
                                text = if (activeTab.isPrivate) "index://search..." else strings.searchPlaceholder,
                                color = if (activeTab.isPrivate) Color(0xFFD8B4FE).copy(alpha = 0.65f) else Color.White.copy(alpha = 0.55f),
                                fontFamily = if (activeTab.isPrivate) FontFamily.Monospace else FontFamily.Default,
                                fontSize = 15.sp
                            )
                        }
                        BasicTextField(
                            value = urlInput,
                            onValueChange = { urlInput = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = Color.White,
                                fontSize = 15.sp,
                                fontFamily = if (activeTab.isPrivate) FontFamily.Monospace else FontFamily.Default,
                                fontWeight = FontWeight.Medium
                            ),
                            cursorBrush = SolidColor(if (activeTab.isPrivate) Color(0xFFD8B4FE) else Color.White),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { navigateToInput(urlInput) }),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (urlInput.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        IconButton(onClick = { urlInput = "" }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.Close, "Clear", tint = Color.White.copy(alpha = 0.75f), modifier = Modifier.size(18.dp))
                        }
                    }
                    if (!isHomeScreen && activeTab.isPrivate) {
                        Spacer(modifier = Modifier.width(4.dp))
                        IconButton(onClick = { closeTabAtIndex(safeIndex) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.ExitToApp, "Exit Index", tint = Color(0xFFD8B4FE), modifier = Modifier.size(18.dp))
                        }
                    } else if (isHomeScreen && !activeTab.isPrivate) {
                        Icon(Icons.Rounded.DragHandle, "Drag", tint = Color.White.copy(alpha = 0.45f), modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = barsVisible,
            enter = slideInVertically(initialOffsetY = { it * 2 }, animationSpec = tween(260)) + fadeIn(tween(220)),
            exit = slideOutVertically(targetOffsetY = { it * 2 }, animationSpec = tween(220)) + fadeOut(tween(180)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            BottomNavBar(
                hazeState = hazeState,
                isHomeScreen = isHomeScreen,
                ecoMode = ecoMode,
                canGoBack = canGoBack,
                canGoForward = canGoForward,
                loadingProgress = loadingProgress,
                tabsCount = tabs.size,
                onBack = {
                    if (!isHomeScreen && canGoBack) session.goBack()
                    else {
                        isHomeScreen = true
                        urlInput = ""
                        tabs[safeIndex] = tabs[safeIndex].copy(isHome = true, url = "")
                    }
                },
                onForward = { session.goForward() },
                onHome = {
                    isHomeScreen = true
                    urlInput = ""
                    tabs[safeIndex] = tabs[safeIndex].copy(isHome = true, url = "")
                },
                onTabs = {
                    showTabsOverlay = !showTabsOverlay
                    activeSheet = ActiveSheet.NONE
                },
                onMenu = {
                    activeSheet = if (activeSheet == ActiveSheet.NONE) ActiveSheet.MAIN_MENU else ActiveSheet.NONE
                    showTabsOverlay = false
                }
            )
        }
        TabsOverlay(
            visible = showTabsOverlay,
            strings = strings,
            tabs = tabs,
            activeTabIndex = safeIndex,
            hazeState = hazeState,
            ecoMode = ecoMode,
            onSelectTab = { index ->
                activeTabIndex = index.coerceIn(0, tabs.lastIndex)
                showTabsOverlay = false
            },
            onCloseTab = { index -> closeTabAtIndex(index) },
            onAddTab = {
                if (tabs.size < 100) {
                    tabs.add(createNewTab(isPrivate = false))
                    activeTabIndex = tabs.lastIndex
                }
            },
            onAddPrivateTab = {
                if (tabs.size < 100) {
                    tabs.add(createNewTab(isPrivate = true))
                    activeTabIndex = tabs.lastIndex
                    showTabsOverlay = false
                }
            },
            onCloseAllTabs = {
                val oldTabs = tabs.toList()
                oldTabs.forEach {
                    canGoBackMap.remove(it.id)
                    canGoForwardMap.remove(it.id)
                    progressMap.remove(it.id)
                }
                val freshTab = createNewTab()
                tabs.clear()
                tabs.add(freshTab)
                activeTabIndex = 0
                isHomeScreen = true
                urlInput = ""
                showTabsOverlay = false
                oldTabs.forEach { closeSessionSafely(it) }
            },
            onDismiss = { showTabsOverlay = false }
        )
        CesiumMenuOverlay(
            strings = strings,
            activeSheet = activeSheet,
            isHomeScreen = isHomeScreen,
            hazeState = hazeState,
            ecoMode = ecoMode,
            showHomeShortcuts = showHomeShortcuts,
            currentLanguage = appLanguage,
            currentIcon = appIcon,
            currentPreset = wallpaperPreset,
            hasCustomWallpaper = !customWallpaperUri.isNullOrBlank(),
            currentSearchEngine = searchEngine,
            customSearchUrl = customSearchUrl,
            showClockWidget = showClockWidget,
            showWeatherWidget = showWeatherWidget,
            showPrivacyWidget = showPrivacyWidget,
            blockAds = blockAds,
            blockMiners = blockMiners,
            blockFingerprinting = blockFingerprinting,
            httpsOnly = httpsOnly,
            installedExtensions = installedExtensions,
            installingExtensionId = installingExtensionId,
            historyEntries = historyList,
            appVersionName = appVersionName,
            onOpenPrivateTab = {
                activeSheet = ActiveSheet.NONE
                if (tabs.size < 100) {
                    tabs.add(createNewTab(isPrivate = true))
                    activeTabIndex = tabs.lastIndex
                }
            },
            onOpenHistoryUrl = { historyUrl ->
                activeSheet = ActiveSheet.NONE
                openUrlInActiveTab(historyUrl)
            },
            onDeleteHistoryEntry = { entry ->
                val updated = historyList.filterNot { it.id == entry.id }
                historyList = updated
                prefs.saveHistory(updated)
            },
            onClearHistory = {
                historyList = emptyList()
                prefs.saveHistory(emptyList())
            },
            onOpenDownloads = {
                activeSheet = ActiveSheet.NONE
                downloadsList = downloadsStore.loadAll()
                showDownloadsWindow = true
            },
            onToggleHomeShortcuts = { enabled ->
                showHomeShortcuts = enabled
                prefs.showHomeShortcuts = enabled
            },
            onSelectLanguage = { lang ->
                appLanguage = lang
                prefs.appLanguage = lang
            },
            onSelectIcon = { icon ->
                appIcon = icon
                prefs.appIcon = icon
                CesiumPrefs.applyAppIcon(context, icon)
                Toast.makeText(context, strings.iconChangedToast, Toast.LENGTH_SHORT).show()
            },
            onToggleBlockAds = { blockAds = it; prefs.blockTrackersAndAds = it },
            onToggleBlockMiners = { blockMiners = it; prefs.blockCryptominers = it },
            onToggleBlockFingerprinting = { blockFingerprinting = it; prefs.blockFingerprinting = it },
            onToggleHttpsOnly = { httpsOnly = it; prefs.httpsOnlyMode = it },
            onClearBrowsingData = {
                runtime.storageController.clearData(StorageController.ClearFlags.ALL)
                Toast.makeText(context, strings.dataClearedToast, Toast.LENGTH_SHORT).show()
            },
            onInstallExtension = { ext ->
                installingExtensionId = ext.id
                runtime.webExtensionController.install(ext.buildXpiUrl()).accept(
                    {
                        installingExtensionId = null
                        val updated = installedExtensions + ext.id
                        installedExtensions = updated
                        prefs.installedExtensions = updated
                        Toast.makeText(context, "${ext.name} installed!", Toast.LENGTH_SHORT).show()
                    },
                    {
                        installingExtensionId = null
                        Toast.makeText(context, "Error installing ${ext.name}", Toast.LENGTH_SHORT).show()
                    }
                )
            },
            onOpenExtension = { ext ->
                activeSheet = ActiveSheet.NONE
                runtime.webExtensionController.list().accept(
                    { list ->
                        val found = list?.firstOrNull { matchesExtension(it, ext) }
                        if (found != null) {
                            openUrlInActiveTab(resolveExtensionPageUrl(found, ext), ext.name)
                        } else {
                            installingExtensionId = ext.id
                            runtime.webExtensionController.install(ext.buildXpiUrl()).accept(
                                { installedExt ->
                                    installingExtensionId = null
                                    if (installedExt != null) {
                                        val updated = installedExtensions + ext.id
                                        installedExtensions = updated
                                        prefs.installedExtensions = updated
                                        openUrlInActiveTab(resolveExtensionPageUrl(installedExt, ext), ext.name)
                                    }
                                },
                                {
                                    installingExtensionId = null
                                    Toast.makeText(context, "Failed to open ${ext.name}", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    },
                    { Toast.makeText(context, "Failed to open ${ext.name}", Toast.LENGTH_SHORT).show() }
                )
            },
            onToggleClockWidget = { showClockWidget = it; prefs.showClockWidget = it },
            onToggleWeatherWidget = { showWeatherWidget = it; prefs.showWeatherWidget = it },
            onTogglePrivacyWidget = { showPrivacyWidget = it; prefs.showPrivacyWidget = it },
            onToggleEcoMode = { ecoMode = it; prefs.ecoMode = it },
            onDismiss = { activeSheet = ActiveSheet.NONE },
            onNavigateSheet = { activeSheet = it },
            onSelectPreset = { preset ->
                customWallpaperUri = null
                prefs.customWallpaperUri = null
                wallpaperPreset = preset
                prefs.wallpaperPreset = preset
            },
            onPickGalleryImage = {
                photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onSelectSearchEngine = { engine ->
                searchEngine = engine
                prefs.searchEngine = engine
            },
            onSaveCustomSearchUrl = { url ->
                customSearchUrl = url
                prefs.customSearchUrl = url
            },
            onOpenAboutConfig = {
                activeSheet = ActiveSheet.NONE
                navigateToInput("about:config")
            }
        )
        contextMenuTarget?.let { target ->
            val targetUrlToOpen = target.linkUrl ?: target.imageUrl
            AlertDialog(
                onDismissRequest = { contextMenuTarget = null },
                containerColor = Color(0xFF161922),
                titleContentColor = Color.White,
                title = {
                    Text(
                        text = (target.imageUrl ?: target.linkUrl).orEmpty(),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!target.imageUrl.isNullOrBlank()) {
                            ContextDialogActionRow(
                                icon = Icons.Rounded.Download,
                                text = strings.downloadImageBtn,
                                accentColor = Color(0xFF38BDF8)
                            ) {
                                val img = target.imageUrl
                                val ref = target.pageUrl
                                contextMenuTarget = null
                                CesiumContextImageDownloader.saveImage(
                                    context = context,
                                    rawUrl = img,
                                    refererUrl = ref,
                                    store = downloadsStore,
                                    strings = strings,
                                    onListUpdated = { downloadsList = it }
                                )
                            }
                        }
                        if (!targetUrlToOpen.isNullOrBlank() && !targetUrlToOpen.startsWith("data:", true)) {
                            ContextDialogActionRow(
                                icon = Icons.Rounded.AddToQueue,
                                text = strings.openInNewTabBtn
                            ) {
                                contextMenuTarget = null
                                openUrlInNewTab(targetUrlToOpen, isPrivate = false)
                            }
                            ContextDialogActionRow(
                                icon = Icons.Rounded.VisibilityOff,
                                text = strings.openInPrivateTabBtn,
                                accentColor = Color(0xFFD8B4FE)
                            ) {
                                contextMenuTarget = null
                                openUrlInNewTab(targetUrlToOpen, isPrivate = true)
                            }
                            ContextDialogActionRow(
                                icon = Icons.Rounded.ContentCopy,
                                text = strings.copyLinkBtn
                            ) {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(ClipData.newPlainText("URL", targetUrlToOpen))
                                Toast.makeText(context, strings.linkCopiedToast, Toast.LENGTH_SHORT).show()
                                contextMenuTarget = null
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { contextMenuTarget = null }) {
                        Text(strings.cancelBtn, color = Color.White.copy(alpha = 0.7f))
                    }
                }
            )
        }
        if (showAddShortcutDialog) {
            AddShortcutDialog(
                strings = strings,
                existingShortcuts = homeShortcuts,
                onAddShortcut = { newShortcut ->
                    val updated = homeShortcuts + newShortcut
                    homeShortcuts = updated
                    prefs.homeShortcuts = updated
                },
                onDismiss = { showAddShortcutDialog = false }
            )
        }
        activeJsDialog?.let { dialog ->
            var promptText by remember(dialog) {
                mutableStateOf((dialog as? WebJsDialog.TextInput)?.defaultValue.orEmpty())
            }
            AlertDialog(
                onDismissRequest = {
                    when (dialog) {
                        is WebJsDialog.Alert -> dialog.result.complete(dialog.prompt.dismiss())
                        is WebJsDialog.Confirm -> dialog.result.complete(dialog.prompt.dismiss())
                        is WebJsDialog.TextInput -> dialog.result.complete(dialog.prompt.dismiss())
                    }
                    activeJsDialog = null
                },
                containerColor = Color(0xFF1A1D24),
                titleContentColor = Color.White,
                textContentColor = Color.White.copy(alpha = 0.85f),
                title = { Text("Cesium", fontWeight = FontWeight.Bold, fontSize = 17.sp) },
                text = {
                    Column {
                        if (dialog.message.isNotEmpty()) {
                            Text(dialog.message, fontSize = 14.sp)
                        }
                        if (dialog is WebJsDialog.TextInput) {
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = promptText,
                                onValueChange = { promptText = it },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        when (dialog) {
                            is WebJsDialog.Alert -> dialog.result.complete(dialog.prompt.dismiss())
                            is WebJsDialog.Confirm -> dialog.result.complete(
                                dialog.prompt.confirm(GeckoSession.PromptDelegate.ButtonPrompt.Type.POSITIVE)
                            )
                            is WebJsDialog.TextInput -> dialog.result.complete(dialog.prompt.confirm(promptText))
                        }
                        activeJsDialog = null
                    }) {
                        Text(strings.okBtn, color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = if (dialog !is WebJsDialog.Alert) {
                    {
                        TextButton(
                            onClick = {
                                when (dialog) {
                                    is WebJsDialog.Confirm -> dialog.result.complete(
                                        dialog.prompt.confirm(GeckoSession.PromptDelegate.ButtonPrompt.Type.NEGATIVE)
                                    )
                                    is WebJsDialog.TextInput -> dialog.result.complete(dialog.prompt.dismiss())
                                    else -> {}
                                }
                                activeJsDialog = null
                            }) {
                            Text(strings.cancelBtn, color = Color.White.copy(alpha = 0.7f))
                        }
                    }
                } else null
            )
        }
        DownloadsWindowOverlay(
            visible = showDownloadsWindow,
            isHomeScreen = isHomeScreen,
            strings = strings,
            downloads = downloadsList,
            wallpaperPreset = wallpaperPreset,
            customWallpaperUri = customWallpaperUri,
            ecoMode = ecoMode,
            onDeleteItem = { item ->
                val updated = downloadsList.filterNot { it.id == item.id }
                downloadsList = updated
                downloadsStore.saveAll(updated)
            },
            onClearAll = {
                downloadsList = emptyList()
                downloadsStore.saveAll(emptyList())
            },
            onClose = { showDownloadsWindow = false }
        )
        OnboardingOverlay(
            visible = showOnboarding,
            hazeState = hazeState,
            currentLanguage = appLanguage,
            onSelectLanguage = { lang ->
                appLanguage = lang
                prefs.appLanguage = lang
            },
            onFinish = {
                onboardingPrefs.edit().putBoolean("done", true).apply()
                showOnboarding = false
            }
        )
    }
}
@Composable
private fun ContextDialogActionRow(
    icon: ImageVector,
    text: String,
    accentColor: Color = Color.White,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = accentColor, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Text(text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}