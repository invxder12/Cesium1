package com.invxder.cesium

import android.content.ComponentCallbacks2
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.StorageController
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController

class MainActivity : ComponentActivity() {

    companion object {
        private var runtime: GeckoRuntime? = null
    }

    private var incomingUrlState by mutableStateOf<Pair<Long, String>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        extractIncomingUrl(intent)

        val currentRuntime = runtime ?: run {
            val contentBlocking = ContentBlocking.Settings.Builder()
                .antiTracking(
                    ContentBlocking.AntiTracking.DEFAULT or ContentBlocking.AntiTracking.STP
                )
                .enhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.DEFAULT)
                .cookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_ALL)
                .cookieBehaviorPrivateMode(ContentBlocking.CookieBehavior.ACCEPT_NON_TRACKERS)
                .build()

            val runtimeSettings = GeckoRuntimeSettings.Builder()
                .contentBlocking(contentBlocking)
                .preferredColorScheme(GeckoRuntimeSettings.COLOR_SCHEME_DARK)
                .aboutConfigEnabled(true)
                .consoleOutput(false)
                .allowInsecureConnections(GeckoRuntimeSettings.ALLOW_ALL)
                .build()

            GeckoRuntime.create(applicationContext, runtimeSettings).also { rt ->
                rt.webExtensionController.promptDelegate = object : WebExtensionController.PromptDelegate {
                    override fun onInstallPromptRequest(
                        extension: WebExtension,
                        permissions: Array<out String>,
                        origins: Array<out String>,
                        dataCollectionPermissions: Array<out String>
                    ): GeckoResult<WebExtension.PermissionPromptResponse> {
                        return GeckoResult.fromValue(
                            WebExtension.PermissionPromptResponse(true, true, true)
                        )
                    }
                }
                runtime = rt
            }
        }

        setContent {
            MaterialTheme {
                CesiumBrowserApp(
                    runtime = currentRuntime,
                    incomingUrlEvent = incomingUrlState,
                    onIncomingUrlConsumed = { incomingUrlState = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractIncomingUrl(intent)
    }

    private fun extractIncomingUrl(intent: Intent?) {
        if (intent == null) return
        val action = intent.action
        if (action == Intent.ACTION_VIEW || action == Intent.ACTION_SEND) {
            val rawUrl = intent.dataString ?: intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!rawUrl.isNullOrBlank()) {
                val urlMatch = Regex("https?://\\S+", RegexOption.IGNORE_CASE).find(rawUrl)?.value ?: rawUrl.trim()
                incomingUrlState = System.nanoTime() to urlMatch
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) {
            runCatching {
                runtime?.storageController?.clearData(StorageController.ClearFlags.ALL_CACHES)
            }
        }
    }
}
