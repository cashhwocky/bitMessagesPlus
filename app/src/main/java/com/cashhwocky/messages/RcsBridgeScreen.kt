package com.cashhwocky.messages

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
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
    var isLoading by remember { mutableStateOf(true) }
    var loadProgress by remember { mutableFloatStateOf(0.1f) }
    var loadError by remember { mutableStateOf<String?>(null) }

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
                if (location.pathname.indexOf('/conversations') === -1) return;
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
                    IconButton(onClick = {
                        loadError = null
                        isLoading = true
                        webViewRef?.reload()
                    }) {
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
            if (isLoading) {
                LinearProgressIndicator(
                    progress = { loadProgress },
                    modifier = Modifier.fillMaxWidth().height(3.dp)
                )
            }

            AnimatedVisibility(showHelp) {
                Surface(
                    color = cs.secondaryContainer,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("RCS Bridge Controls", fontWeight = FontWeight.Bold, color = cs.onSecondaryContainer)
                        Text(
                            "Sign in with Google or pair via QR code from a device with RCS connected in Google Messages.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSecondaryContainer
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = {
                                showHelp = false
                                loadError = null
                                webViewRef?.loadUrl("https://messages.google.com/web/authentication")
                            }) { Text("Pairing / Sign-In", fontSize = 12.sp) }
                            FilledTonalButton(onClick = {
                                showHelp = false
                                loadError = null
                                webViewRef?.loadUrl("https://messages.google.com/web/conversations")
                            }) { Text("Open Chats", fontSize = 12.sp) }
                        }
                    }
                }
            }

            if (loadError != null) {
                Surface(
                    color = cs.errorContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().padding(12.dp)
                ) {
                    Row(
                        Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(loadError!!, color = cs.onErrorContainer, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = {
                            loadError = null
                            isLoading = true
                            webViewRef?.loadUrl("https://messages.google.com/web/authentication")
                        }) { Text("Retry") }
                    }
                }
            }

            Box(Modifier.weight(1f).fillMaxWidth().background(cs.background)) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            isFocusable = true
                            isFocusableInTouchMode = true
                            setBackgroundColor(android.graphics.Color.WHITE)

                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                databaseEnabled = true
                                allowFileAccess = true
                                allowContentAccess = true
                                javaScriptCanOpenWindowsAutomatically = true
                                setSupportMultipleWindows(false)
                                loadWithOverviewMode = true
                                useWideViewPort = true
                                builtInZoomControls = true
                                displayZoomControls = false
                                cacheMode = WebSettings.LOAD_DEFAULT
                                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                userAgentString = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
                            }

                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                    val host = request?.url?.host ?: return false
                                    val allowed = host.endsWith("google.com") ||
                                        host.endsWith("gstatic.com") ||
                                        host.endsWith("googleapis.com") ||
                                        host.endsWith("googleusercontent.com") ||
                                        host.endsWith("youtube.com") ||
                                        host == "g.co"
                                    if (allowed) return false
                                    try { ctx.startActivity(Intent(Intent.ACTION_VIEW, request.url)) } catch (_: Exception) {}
                                    return true
                                }

                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    super.onPageStarted(view, url, favicon)
                                    isLoading = true
                                    loadError = null
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    isLoading = false
                                    CookieManager.getInstance().flush()
                                    if (url != null && url.contains("/web/conversations")) {
                                        view?.setBackgroundColor(cs.background.toArgb())
                                        view?.evaluateJavascript(themeCssJs, null)
                                    }
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?
                                ) {
                                    super.onReceivedError(view, request, error)
                                    if (request?.isForMainFrame == true) {
                                        isLoading = false
                                        loadError = "RCS Bridge failed (${error?.errorCode}): ${error?.description}"
                                    }
                                }
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    loadProgress = (newProgress / 100f).coerceIn(0.05f, 1f)
                                    if (newProgress >= 100) isLoading = false
                                }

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

                            loadUrl("https://messages.google.com/web/authentication")
                            webViewRef = this
                        }
                    }
                )
            }
        }
    }
}