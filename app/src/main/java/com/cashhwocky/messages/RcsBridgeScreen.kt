package com.cashhwocky.messages

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RcsBridgeScreen(
    onSwitchToNative: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val primaryHex = String.format("#%06X", (0xFFFFFF and cs.primary.toArgb()))
    val bgHex = String.format("#%06X", (0xFFFFFF and cs.background.toArgb()))
    val surfHex = String.format("#%06X", (0xFFFFFF and cs.surfaceContainer.toArgb()))
    val surfHighHex = String.format("#%06X", (0xFFFFFF and cs.surfaceContainerHigh.toArgb()))

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var fileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    var showHelp by remember { mutableStateOf(false) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        fileCallback?.onReceiveValue(uris.toTypedArray())
        fileCallback = null
    }

    BackHandler(enabled = webViewRef?.canGoBack() == true) {
        webViewRef?.goBack()
    }

    val themeCssJs = """
        (function() {
            function applyM3() {
                if (!document.head) return;
                let s = document.getElementById('bitmessages-m3e');
                if (!s) {
                    s = document.createElement('style');
                    s.id = 'bitmessages-m3e';
                    document.head.appendChild(s);
                }
                s.textContent = `
                    html, body, mw-app, mw-main-nav, mw-conversation-container,
                    .main-nav, .content-container, .input-area, mat-sidenav, mat-sidenav-content {
                        background-color: $bgHex !important;
                        --gm3-sys-color-primary: $primaryHex !important;
                        --gm3-sys-color-background: $bgHex !important;
                        --gm3-sys-color-surface: $bgHex !important;
                        --gm3-sys-color-surface-container: $surfHex !important;
                        --gm3-sys-color-surface-container-low: $bgHex !important;
                        --gm3-sys-color-surface-container-high: $surfHighHex !important;
                    }
                `;
            }
            applyM3();
            new MutationObserver(applyM3).observe(document.documentElement, { childList: true, subtree: true });
        })();
    """.trimIndent()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Messages", fontWeight = FontWeight.Bold)
                        Surface(color = cs.primary, shape = CircleShape) {
                            Text(
                                "RCS LIVE",
                                color = cs.onPrimary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                },
                actions = {
                    FilledTonalButton(
                        onClick = onSwitchToNative,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text("SMS", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = { showHelp = !showHelp }) {
                        Icon(Icons.Default.HelpOutline, "RCS Setup Help")
                    }
                    IconButton(onClick = { webViewRef?.reload() }) {
                        Icon(Icons.Default.Refresh, "Sync RCS")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, "Settings")
                    }
                }
            )
        }
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .navigationBarsPadding()
                .imePadding()
        ) {
            AnimatedVisibility(showHelp) {
                Surface(
                    color = cs.secondaryContainer,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Real Carrier RCS Setup (30 sec)", fontWeight = FontWeight.Bold, color = cs.onSecondaryContainer)
                        Text(
                            "1. Keep Google Messages set as Default SMS with RCS Connected.\n2. Sign in with your Google Account below (or pair via Device Pairing).\n3. Tap the matching emoji prompt on your phone—gives real E2EE RCS, iPhone RCS, reactions & read double-checks.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSecondaryContainer
                        )
                    }
                }
            }

            AndroidView(
                modifier = Modifier.weight(1f).fillMaxWidth().background(cs.background),
                factory = { ctx ->
                    WebView(ctx).apply {
                        setBackgroundColor(cs.background.toArgb())
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            databaseEnabled = true
                            allowFileAccess = true
                            allowContentAccess = true
                            loadWithOverviewMode = true
                            useWideViewPort = true
                            setSupportZoom(false)
                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            userAgentString = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
                        }

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                val host = request?.url?.host ?: return false
                                if (host.endsWith("google.com") || host.endsWith("gstatic.com") || host.endsWith("googleapis.com")) {
                                    return false
                                }
                                ctx.startActivity(Intent(Intent.ACTION_VIEW, request.url))
                                return true
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                view?.evaluateJavascript(themeCssJs, null)
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onShowFileChooser(
                                webView: WebView?,
                                callback: ValueCallback<Array<Uri>>?,
                                fileChooserParams: FileChooserParams?
                            ): Boolean {
                                fileCallback?.onReceiveValue(null)
                                fileCallback = callback
                                filePicker.launch("*/*")
                                return true
                            }
                        }

                        loadUrl("https://messages.google.com/web/conversations")
                        webViewRef = this
                    }
                },
                update = { view -> view.evaluateJavascript(themeCssJs, null) }
            )
        }
    }
}