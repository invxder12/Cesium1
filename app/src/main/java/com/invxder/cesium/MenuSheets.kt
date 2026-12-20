package com.invxder.cesium

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.chrisbanes.haze.HazeState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ActiveSheet {
    NONE, MAIN_MENU, HISTORY, WALLPAPERS, ICONS, LANGUAGE, WIDGETS, SETTINGS, SECURITY, EXTENSIONS
}

data class ExtensionCatalogItem(
    val id: String,
    val amoId: String,
    val slug: String,
    val name: String,
    val description: String,
    val entryPage: String
) {
    fun buildXpiUrl(): String = Uri.Builder()
        .scheme("https")
        .authority("addons.mozilla.org")
        .appendPath("firefox")
        .appendPath("downloads")
        .appendPath("latest")
        .appendPath(slug)
        .appendPath("latest.xpi")
        .build()
        .toString()
}

val AVAILABLE_EXTENSIONS = listOf(
    ExtensionCatalogItem("ublock", "uBlock0@raymondhill.net", "ublock-origin", "uBlock Origin", "Ad & tracker blocker", "dashboard.html"),
    ExtensionCatalogItem("stylus", "{7a7a4a92-a2a0-41d1-9fd7-1e92480d612d}", "styl-us", "Stylus", "Custom CSS themes for websites", "manage.html"),
    ExtensionCatalogItem("darkreader", "addon@darkreader.org", "darkreader", "Dark Reader", "Dark mode for every website", "ui/popup/index.html"),
    ExtensionCatalogItem("privacybadger", "jid1-MnnxcxisBPnSXQ@jetpack", "privacy-badger17", "Privacy Badger", "Blocks invisible trackers", "skin/options.html"),
    ExtensionCatalogItem("sponsorblock", "sponsorBlocker@ajay.app", "sponsorblock", "SponsorBlock", "Skip YouTube sponsorships", "options/options.html")
)

private fun isCesiumDefaultBrowser(context: Context): Boolean {
    return runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_BROWSER)) {
                return roleManager.isRoleHeld(RoleManager.ROLE_BROWSER)
            }
        }
        val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        val resolveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.resolveActivity(
                browserIntent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.resolveActivity(browserIntent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        resolveInfo?.activityInfo?.packageName == context.packageName
    }.getOrDefault(false)
}

@Composable
fun CesiumMenuOverlay(
    strings: CesiumStrings,
    activeSheet: ActiveSheet,
    isHomeScreen: Boolean,
    hazeState: HazeState,
    ecoMode: Boolean,
    showHomeShortcuts: Boolean,
    currentLanguage: AppLanguage,
    currentIcon: AppIconOption,
    currentPreset: WallpaperPreset,
    hasCustomWallpaper: Boolean,
    currentSearchEngine: SearchEngine,
    customSearchUrl: String,
    showClockWidget: Boolean,
    showWeatherWidget: Boolean,
    showPrivacyWidget: Boolean,
    blockAds: Boolean,
    blockMiners: Boolean,
    blockFingerprinting: Boolean,
    httpsOnly: Boolean,
    installedExtensions: Set<String>,
    installingExtensionId: String?,
    historyEntries: List<HistoryEntry> = emptyList(),
    appVersionName: String = "1.0.2",
    onOpenPrivateTab: () -> Unit = {},
    onOpenHistoryUrl: (String) -> Unit = {},
    onDeleteHistoryEntry: (HistoryEntry) -> Unit = {},
    onClearHistory: () -> Unit = {},
    onOpenDownloads: () -> Unit,
    onToggleHomeShortcuts: (Boolean) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSelectIcon: (AppIconOption) -> Unit,
    onToggleBlockAds: (Boolean) -> Unit,
    onToggleBlockMiners: (Boolean) -> Unit,
    onToggleBlockFingerprinting: (Boolean) -> Unit,
    onToggleHttpsOnly: (Boolean) -> Unit,
    onClearBrowsingData: () -> Unit,
    onInstallExtension: (ExtensionCatalogItem) -> Unit,
    onOpenExtension: (ExtensionCatalogItem) -> Unit,
    onToggleClockWidget: (Boolean) -> Unit,
    onToggleWeatherWidget: (Boolean) -> Unit,
    onTogglePrivacyWidget: (Boolean) -> Unit,
    onToggleEcoMode: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onNavigateSheet: (ActiveSheet) -> Unit,
    onSelectPreset: (WallpaperPreset) -> Unit,
    onPickGalleryImage: () -> Unit,
    onSelectSearchEngine: (SearchEngine) -> Unit,
    onSaveCustomSearchUrl: (String) -> Unit,
    onOpenAboutConfig: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isVisible = activeSheet != ActiveSheet.NONE
    var lastSheet by remember { mutableStateOf(ActiveSheet.MAIN_MENU) }
    if (activeSheet != ActiveSheet.NONE) lastSheet = activeSheet

    var isDefaultBrowser by remember { mutableStateOf(isCesiumDefaultBrowser(context)) }
    val historyDateFormat = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }

    val roleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        isDefaultBrowser = isCesiumDefaultBrowser(context)
    }

    LaunchedEffect(isVisible) {
        if (isVisible) {
            isDefaultBrowser = isCesiumDefaultBrowser(context)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isDefaultBrowser = isCesiumDefaultBrowser(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun requestSetDefaultBrowser() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val roleManager = context.getSystemService(RoleManager::class.java)
                if (roleManager != null &&
                    roleManager.isRoleAvailable(RoleManager.ROLE_BROWSER) &&
                    !roleManager.isRoleHeld(RoleManager.ROLE_BROWSER)
                ) {
                    roleLauncher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_BROWSER))
                    return
                }
            }
            val intent = Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_SETTINGS).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                )
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(visible = isVisible, enter = fadeIn(tween(220)), exit = fadeOut(tween(220))) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.56f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() }
            )
        }

        AnimatedVisibility(
            visible = isVisible,
            enter = slideInHorizontally(
                initialOffsetX = { it },
                animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
            ) + fadeIn(tween(200)),
            exit = slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(220)) + fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 16.dp, bottom = 74.dp)
        ) {
            val menuModifier = if (!isHomeScreen || ecoMode) {
                Modifier.fillMaxWidth().heightIn(max = 540.dp).clip(RoundedCornerShape(28.dp)).background(Color(0xFF11141D))
            } else {
                Modifier.fillMaxWidth().heightIn(max = 540.dp).hyperBlur(hazeState, RoundedCornerShape(28.dp), isOnWebPage = false, ecoMode = false).background(Color(0xFF0E1118).copy(alpha = 0.58f))
            }
            Column(
                modifier = menuModifier
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (lastSheet != ActiveSheet.MAIN_MENU) {
                            IconButton(onClick = { onNavigateSheet(ActiveSheet.MAIN_MENU) }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Rounded.ArrowBackIosNew, "Back", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            text = when (lastSheet) {
                                ActiveSheet.MAIN_MENU -> strings.menuTitle
                                ActiveSheet.HISTORY -> strings.historyTitle
                                ActiveSheet.WALLPAPERS -> strings.wallpapersTitle
                                ActiveSheet.ICONS -> strings.iconsTitle
                                ActiveSheet.LANGUAGE -> strings.languageTitle
                                ActiveSheet.WIDGETS -> strings.widgetsTitle
                                ActiveSheet.SETTINGS -> strings.settingsTitle
                                ActiveSheet.SECURITY -> strings.securityTitle
                                ActiveSheet.EXTENSIONS -> strings.extensionsTitle
                                else -> ""
                            },
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (lastSheet == ActiveSheet.MAIN_MENU) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.10f))
                                    .border(0.8.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "v$appVersionName",
                                    color = Color.White.copy(alpha = 0.72f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (lastSheet == ActiveSheet.HISTORY && historyEntries.isNotEmpty()) {
                            IconButton(onClick = onClearHistory, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Rounded.DeleteSweep, "Clear History", tint = Color(0xFFF87171), modifier = Modifier.size(19.dp))
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Rounded.Close, "Close", tint = Color.White.copy(alpha = 0.75f), modifier = Modifier.size(20.dp))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                AnimatedContent(
                    targetState = lastSheet,
                    transitionSpec = {
                        val isForward = targetState != ActiveSheet.MAIN_MENU
                        if (isForward) {
                            (slideInHorizontally { it / 2 } + fadeIn(tween(220)))
                                .togetherWith(slideOutHorizontally { -it / 2 } + fadeOut(tween(180)))
                        } else {
                            (slideInHorizontally { -it / 2 } + fadeIn(tween(220)))
                                .togetherWith(slideOutHorizontally { it / 2 } + fadeOut(tween(180)))
                        }
                    },
                    label = "menu_section_anim"
                ) { sheet ->
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        when (sheet) {
                            ActiveSheet.MAIN_MENU -> {
                                if (!isDefaultBrowser) {
                                    DefaultBrowserBanner(
                                        title = strings.defaultBrowserTitle,
                                        subtitle = strings.defaultBrowserSubtitle,
                                        onClick = { requestSetDefaultBrowser() }
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                }
                                PrivateIndexTile(
                                    title = strings.privateTabTitle,
                                    subtitle = strings.privateTabSubtitle,
                                    onClick = { onOpenPrivateTab() }
                                )
                                MenuTile(Icons.Rounded.History, strings.historyTitle, strings.historySubtitle) { onNavigateSheet(ActiveSheet.HISTORY) }
                                MenuTile(Icons.Rounded.Download, strings.downloadsTitle, strings.downloadsSubtitle) { onOpenDownloads() }
                                SwitchTile(Icons.Rounded.GridView, strings.homeShortcutsTitle, strings.homeShortcutsSubtitle, showHomeShortcuts, onToggleHomeShortcuts)
                                MenuTile(Icons.Rounded.Wallpaper, strings.wallpapersTitle, strings.wallpapersSubtitle) { onNavigateSheet(ActiveSheet.WALLPAPERS) }
                                MenuTile(Icons.Rounded.AppShortcut, strings.iconsTitle, currentIcon.title) { onNavigateSheet(ActiveSheet.ICONS) }
                                MenuTile(Icons.Rounded.Language, strings.languageTitle, currentLanguage.nativeName) { onNavigateSheet(ActiveSheet.LANGUAGE) }
                                MenuTile(Icons.Rounded.Widgets, strings.widgetsTitle, strings.widgetsSubtitle) { onNavigateSheet(ActiveSheet.WIDGETS) }
                                MenuTile(Icons.Rounded.Settings, strings.settingsTitle, strings.settingsSubtitle) { onNavigateSheet(ActiveSheet.SETTINGS) }
                                MenuTile(Icons.Rounded.Shield, strings.securityTitle, strings.securitySubtitle) { onNavigateSheet(ActiveSheet.SECURITY) }
                                MenuTile(Icons.Rounded.Extension, strings.extensionsTitle, strings.extensionsSubtitle) { onNavigateSheet(ActiveSheet.EXTENSIONS) }
                                SwitchTile(Icons.Rounded.Bolt, strings.ecoModeTitle, strings.ecoModeSubtitle, ecoMode, onToggleEcoMode)
                            }
                            ActiveSheet.HISTORY -> {
                                var searchQuery by remember { mutableStateOf("") }
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = { Text(strings.historySearchPlaceholder, color = Color.White.copy(alpha = 0.45f), fontSize = 13.sp) },
                                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = Color.White.copy(alpha = 0.65f), modifier = Modifier.size(18.dp)) },
                                    trailingIcon = if (searchQuery.isNotEmpty()) {
                                        {
                                            IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(24.dp)) {
                                                Icon(Icons.Rounded.Close, null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    } else null,
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        focusedBorderColor = Color(0xFF38BDF8).copy(alpha = 0.7f),
                                        unfocusedBorderColor = Color.White.copy(alpha = 0.16f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                val filtered = remember(historyEntries, searchQuery) {
                                    val q = searchQuery.trim().lowercase()
                                    if (q.isEmpty()) historyEntries
                                    else historyEntries.filter {
                                        it.title.lowercase().contains(q) || it.url.lowercase().contains(q)
                                    }
                                }
                                if (filtered.isEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 36.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Icon(Icons.Rounded.HistoryToggleOff, null, tint = Color.White.copy(alpha = 0.45f), modifier = Modifier.size(36.dp))
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text(strings.noHistoryText, color = Color.White.copy(alpha = 0.65f), fontSize = 13.sp)
                                        }
                                    }
                                } else {
                                    filtered.forEach { entry ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 3.dp)
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(Color.White.copy(alpha = 0.05f))
                                                .clickable { onOpenHistoryUrl(entry.url) }
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Rounded.Public, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(19.dp))
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = entry.title.ifBlank { entry.url },
                                                    color = Color.White,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 13.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${entry.url.removePrefix("https://").removePrefix("http://")} • ${historyDateFormat.format(Date(entry.timestamp))}",
                                                    color = Color.White.copy(alpha = 0.55f),
                                                    fontSize = 11.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            IconButton(onClick = { onDeleteHistoryEntry(entry) }, modifier = Modifier.size(28.dp)) {
                                                Icon(Icons.Rounded.Close, "Remove", tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }
                            ActiveSheet.ICONS -> {
                                AppIconOption.entries.forEach { option ->
                                    val selected = currentIcon == option
                                    val resId = when (option) {
                                        AppIconOption.SAPPHIRE -> R.drawable.ic_launcher_sapphire
                                        AppIconOption.SUNSET -> R.drawable.ic_launcher_sunset
                                        AppIconOption.EMERALD -> R.drawable.ic_launcher_emerald
                                        AppIconOption.OBSIDIAN -> R.drawable.ic_launcher_obsidian
                                        AppIconOption.AURORA -> R.drawable.ic_launcher_aurora
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp)
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(if (selected) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.05f))
                                            .clickable { onSelectIcon(option) }
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Image(painter = painterResource(id = resId), contentDescription = option.title, contentScale = ContentScale.Crop, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(11.dp)))
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(option.title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                        if (selected) Icon(Icons.Rounded.CheckCircle, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(strings.iconHint, color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp, lineHeight = 14.sp, modifier = Modifier.padding(horizontal = 4.dp))
                            }
                            ActiveSheet.LANGUAGE -> {
                                AppLanguage.entries.forEach { lang ->
                                    val selected = currentLanguage == lang
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(if (selected) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.05f))
                                            .clickable { onSelectLanguage(lang) }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(lang.nativeName, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                                        Icon(if (selected) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked, null, tint = if (selected) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.45f), modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                            ActiveSheet.WIDGETS -> {
                                SwitchTile(Icons.Rounded.Schedule, strings.clockWidgetTitle, strings.clockWidgetSubtitle, showClockWidget, onToggleClockWidget)
                                SwitchTile(Icons.Rounded.Cloud, strings.weatherWidgetTitle, strings.weatherWidgetSubtitle, showWeatherWidget, onToggleWeatherWidget)
                                SwitchTile(Icons.Rounded.Shield, strings.privacyWidgetTitle, strings.privacyWidgetSubtitle, showPrivacyWidget, onTogglePrivacyWidget)
                            }
                            ActiveSheet.WALLPAPERS -> {
                                MenuTile(Icons.Rounded.PhotoLibrary, strings.pickFromGallery, if (hasCustomWallpaper) strings.customPhotoSet else strings.imageFromPhone) { onPickGalleryImage() }
                                Spacer(modifier = Modifier.height(6.dp))
                                WallpaperPreset.entries.forEach { preset ->
                                    val selected = !hasCustomWallpaper && currentPreset == preset
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 3.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(if (selected) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.05f))
                                            .clickable { onSelectPreset(preset) }
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(modifier = Modifier.size(26.dp).clip(CircleShape).background(presetPreviewBrush(preset)))
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(preset.title, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                        if (selected) Icon(Icons.Rounded.CheckCircle, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                            ActiveSheet.SETTINGS -> {
                                var customUrlText by remember(customSearchUrl) { mutableStateOf(customSearchUrl) }
                                SearchEngine.entries.forEach { engine ->
                                    val isSelected = currentSearchEngine == engine
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 3.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (isSelected) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.05f))
                                            .clickable { onSelectSearchEngine(engine) }
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(engine.title, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                        Icon(if (isSelected) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked, null, tint = if (isSelected) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.45f), modifier = Modifier.size(20.dp))
                                    }
                                }
                                if (currentSearchEngine == SearchEngine.CUSTOM) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    OutlinedTextField(
                                        value = customUrlText,
                                        onValueChange = { customUrlText = it; onSaveCustomSearchUrl(it) },
                                        label = { Text(strings.customSearchLabel, fontSize = 11.sp) },
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                MenuTile(Icons.Rounded.Tune, strings.openAboutConfig, strings.aboutConfigSubtitle) { onOpenAboutConfig() }
                            }
                            ActiveSheet.SECURITY -> {
                                SwitchTile(Icons.Rounded.Block, strings.blockAdsTitle, strings.blockAdsSubtitle, blockAds, onToggleBlockAds)
                                SwitchTile(Icons.Rounded.Memory, strings.blockMinersTitle, strings.blockMinersSubtitle, blockMiners, onToggleBlockMiners)
                                SwitchTile(Icons.Rounded.Fingerprint, strings.blockFpTitle, strings.blockFpSubtitle, blockFingerprinting, onToggleBlockFingerprinting)
                                SwitchTile(Icons.Rounded.Https, strings.httpsOnlyTitle, strings.httpsOnlySubtitle, httpsOnly, onToggleHttpsOnly)
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(Color(0xFFEF4444).copy(alpha = 0.16f))
                                        .clickable { onClearBrowsingData() }
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.DeleteForever, null, tint = Color(0xFFF87171))
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(strings.clearBrowsingData, color = Color(0xFFFCA5A5), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                }
                            }
                            ActiveSheet.EXTENSIONS -> {
                                AVAILABLE_EXTENSIONS.forEach { ext ->
                                    val isInstalled = installedExtensions.contains(ext.id)
                                    val isInstalling = installingExtensionId == ext.id
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp)
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(Color.White.copy(alpha = 0.05f))
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.Extension, null, tint = Color(0xFF818CF8), modifier = Modifier.size(24.dp))
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(ext.name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                            Text(ext.description, color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp)
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Button(
                                            onClick = { if (isInstalled) onOpenExtension(ext) else if (!isInstalling) onInstallExtension(ext) },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = if (isInstalled) Color(0xFF22C55E).copy(alpha = 0.35f) else Color(0xFF3B82F6)),
                                            modifier = Modifier.height(32.dp)
                                        ) {
                                            Text(text = if (isInstalling) "..." else if (isInstalled) strings.openBtn else strings.downloadBtn, color = Color.White, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                            else -> {}
                        }
                    }
                }
            }
        }
    }
}
@Composable
private fun PrivateIndexTile(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFFA855F7).copy(alpha = 0.18f))
            .border(0.8.dp, Color(0xFFA855F7).copy(alpha = 0.42f), RoundedCornerShape(18.dp))
            .clickable { onClick() }
            .padding(13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.VisibilityOff, null, tint = Color(0xFFD8B4FE), modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(subtitle, color = Color(0xFFE9D5FF).copy(alpha = 0.78f), fontSize = 12.sp)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = Color(0xFFD8B4FE))
    }
}
@Composable
private fun DefaultBrowserBanner(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xFF2563EB).copy(alpha = 0.34f),
                        Color(0xFF38BDF8).copy(alpha = 0.22f)
                    )
                )
            )
            .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            .clickable { onClick() }
            .padding(13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(Color(0xFF38BDF8).copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Public, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(19.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(subtitle, color = Color.White.copy(alpha = 0.78f), fontSize = 12.sp)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = Color(0xFF38BDF8))
    }
}
@Composable
private fun SwitchTile(icon: ImageVector, title: String, subtitle: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .clickable { onToggle(!checked) }
            .padding(horizontal = 13.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(subtitle, color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp)
        }
        Switch(checked = checked, onCheckedChange = onToggle)
    }
}
@Composable
private fun MenuTile(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .clickable { onClick() }
            .padding(13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(subtitle, color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = Color.White.copy(alpha = 0.5f))
    }
}
private fun presetPreviewBrush(preset: WallpaperPreset): Brush = when (preset) {
    WallpaperPreset.SAPPHIRE -> Brush.linearGradient(listOf(Color(0xFF3B82F6), Color(0xFFEC4899)))
    WallpaperPreset.SUNSET -> Brush.linearGradient(listOf(Color(0xFFF97316), Color(0xFFC026D3)))
    WallpaperPreset.EMERALD -> Brush.linearGradient(listOf(Color(0xFF10B981), Color(0xFF06B6D4)))
    WallpaperPreset.OBSIDIAN -> Brush.linearGradient(listOf(Color(0xFF1E293B), Color(0xFF6366F1)))
    WallpaperPreset.AURORA -> Brush.linearGradient(listOf(Color(0xFF2DD4BF), Color(0xFFF472B6)))
}