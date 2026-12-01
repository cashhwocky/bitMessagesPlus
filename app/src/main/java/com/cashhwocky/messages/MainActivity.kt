package com.cashhwocky.messages

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    private val vm by viewModels<MainVm>()
    private var startAddr by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        startAddr = extractAddr(intent)
        setContent { Root(vm, startAddr) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        extractAddr(intent)?.let { startAddr = it }
    }

    private fun extractAddr(i: Intent?): String? =
        i?.data?.schemeSpecificPart?.substringBefore('?')?.takeIf { it.isNotBlank() }
}

@Composable
fun Root(vm: MainVm, startAddr: String?) {
    val p = vm.prefs
    val dark = when (p.theme.value) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    MessagesTheme(dark, p.dynamic.value) {
        val d = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale * p.textScale.value)) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                PermissionGate(vm) { MessagesApp(vm, startAddr) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PermissionGate(vm: MainVm, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val perms = remember {
        buildList {
            add(Manifest.permission.READ_SMS); add(Manifest.permission.SEND_SMS)
            add(Manifest.permission.RECEIVE_SMS); add(Manifest.permission.READ_CONTACTS)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.toTypedArray()
    }
    fun has() = ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
    var ok by remember { mutableStateOf(has()) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        ok = has(); if (ok) vm.refresh()
    }
    LaunchedEffect(ok) { if (ok) vm.refresh() }
    if (ok) content() else Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LoadingIndicator(Modifier.size(96.dp))
        Spacer(Modifier.height(32.dp))
        Text("Welcome to bitMessagesPlus", style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text(
            "Allow SMS, contacts and notification access so your conversations can show up.",
            style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(28.dp))
        Button(onClick = { launcher.launch(perms) }, contentPadding = PaddingValues(horizontal = 32.dp, vertical = 16.dp)) {
            Text("Get started")
        }
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = {
            ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
        }) {
            Text("SMS blocked? Open App Info (⋮ -> Allow restricted settings)", textAlign = TextAlign.Center)
        }
    }
}