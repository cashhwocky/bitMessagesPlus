package com.cashhwocky.messages

import android.app.role.RoleManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.provider.Telephony
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(title, Modifier.padding(start = 12.dp, bottom = 8.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Column(Modifier.clip(RoundedCornerShape(28.dp)), verticalArrangement = Arrangement.spacedBy(2.dp), content = content)
    }
}

@Composable
private fun SwitchRow(title: String, sub: String? = null, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = sub?.let { { Text(it) } },
        trailingContent = { Switch(checked, onChange, enabled = enabled) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.clickable(enabled = enabled) { onChange(!checked) }
    )
}

@Composable
private fun Row2(title: String, sub: String? = null, onClick: (() -> Unit)? = null, trailing: @Composable (() -> Unit)? = null) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = sub?.let { { Text(it) } },
        trailingContent = trailing,
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = if (onClick != null) Modifier.clickable { onClick() } else Modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: MainVm, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val p = vm.prefs
    val sb = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var isDefault by remember { mutableStateOf(Telephony.Sms.getDefaultSmsPackage(ctx) == ctx.packageName) }
    var showAdvancedRcs by remember { mutableStateOf(false) }
    var showMautrixDialog by remember { mutableStateOf(false) }
    var showBitRcsDialog by remember { mutableStateOf(false) }

    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        isDefault = Telephony.Sms.getDefaultSmsPackage(ctx) == ctx.packageName
        vm.refresh()
    }

    Scaffold(
        Modifier.nestedScroll(sb.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                scrollBehavior = sb
            )
        }
    ) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(bottom = 36.dp)) {

            Group("Software Updates (Session OTA)") {
                Row2(
                    title = "Check for updates",
                    sub = vm.updateStatus,
                    onClick = { vm.checkUpdates(manual = true) },
                    trailing = {
                        if (vm.checkingUpdate) {
                            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
                        } else {
                            FilledTonalButton(onClick = { vm.checkUpdates(manual = true) }) {
                                Text(if (vm.updateInfo != null) "Update" else "Check")
                            }
                        }
                    }
                )
                SwitchRow(
                    title = "Auto-check on launch",
                    sub = "Show full-screen OTA update page when a new GitHub release drops",
                    checked = p.autoCheckUpdates.value
                ) { p.autoCheckUpdates.set(it) }
            }

            Group("RCS (Android & iPhone)") {
                SwitchRow(
                    title = "Enable RCS Chats (Zero-Key)",
                    sub = "Activates Android & iPhone RCS with read receipts—no API keys needed (pairs once with Google Messages)",
                    checked = p.rcsBridge.value
                ) { enabled ->
                    p.rcsBridge.set(enabled)
                    if (enabled) {
                        vm.checkRootStatus()
                    }
                }
                SwitchRow(
                    title = "Carrier SMS Delivery Reports",
                    sub = "Show ✓ Delivered checkmarks under SMS when carrier confirms delivery",
                    checked = p.deliveryReports.value
                ) { p.deliveryReports.set(it) }
                SwitchRow(
                    title = "Checkmarks under messages",
                    sub = "Single check when delivered, double check when read",
                    checked = p.showReceipts.value
                ) { p.showReceipts.set(it) }

                Row2(
                    title = if (showAdvancedRcs) "Hide Advanced / Custom ROM RCS" else "Advanced / Custom ROM RCS",
                    sub = "Root Jibe DB sync, AOSP priv-app IMS probe, mautrix relay, bitRCS IP",
                    onClick = { showAdvancedRcs = !showAdvancedRcs }
                )

                AnimatedVisibility(showAdvancedRcs) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        SwitchRow(
                            title = "Root Jibe RCS DB Sync (Native UI)",
                            sub = vm.rootStatus,
                            checked = p.rcsRootSync.value
                        ) { enabled ->
                            p.rcsRootSync.set(enabled)
                            if (enabled) { vm.checkRootStatus(); vm.refresh() }
                        }
                        SwitchRow(
                            title = "Direct AOSP IMS / priv-app Probe",
                            sub = vm.aospStatus,
                            checked = p.aospImsProbe.value
                        ) { enabled ->
                            p.aospImsProbe.set(enabled)
                            vm.runAospProbe()
                        }
                        SwitchRow(
                            title = "Self-Hosted mautrix-gmessages Relay",
                            sub = vm.mautrixStatus,
                            checked = p.mautrixEnabled.value
                        ) { enabled ->
                            p.mautrixEnabled.set(enabled)
                            if (enabled && p.mautrixUrl.value.isBlank()) showMautrixDialog = true else if (enabled) vm.runMautrixTest()
                        }
                        Row2(
                            title = "Configure mautrix Relay URL",
                            sub = p.mautrixUrl.value.ifBlank { "Not configured" },
                            onClick = { showMautrixDialog = true }
                        )
                        SwitchRow(
                            title = "Zero-Google bitRCS IP Engine",
                            sub = vm.bitRcsStatus,
                            checked = p.bitRcsEnabled.value
                        ) { enabled ->
                            p.bitRcsEnabled.set(enabled)
                            if (enabled && (p.bitRcsUrl.value.isBlank() || p.myPhone.value.isBlank())) showBitRcsDialog = true else if (enabled) vm.runBitRcsTest()
                        }
                        Row2(
                            title = "Configure bitRCS Backend & Number",
                            sub = if (p.bitRcsUrl.value.isNotBlank()) "${p.bitRcsUrl.value} (${p.myPhone.value})" else "Set custom RTDB URL + phone",
                            onClick = { showBitRcsDialog = true }
                        )
                    }
                }
            }

            Group("Default app") {
                Row2(
                    if (isDefault) "bitMessagesPlus is your default SMS app" else "Not your default SMS app",
                    "Needed for native SMS sending, deleting, and carrier delivery reports.",
                    trailing = if (isDefault) null else ({
                        FilledTonalButton({
                            val i = if (Build.VERSION.SDK_INT >= 29)
                                ctx.getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_SMS)
                            else Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT)
                                .putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, ctx.packageName)
                            roleLauncher.launch(i)
                        }) { Text("Set") }
                    })
                )
                if (!isDefault) {
                    Row2(
                        title = "App Info (Unlock Restricted Settings)",
                        sub = "If Android blocks Default SMS, tap ⋮ -> Allow restricted settings",
                        onClick = {
                            ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
                        }
                    )
                }
            }

            Group("Appearance") {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column(Modifier.padding(16.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Theme", style = MaterialTheme.typography.bodyLarge)
                        val opts = listOf("System", "Light", "Dark")
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            opts.forEachIndexed { i, l ->
                                SegmentedButton(
                                    selected = p.theme.value == i, onClick = { p.theme.set(i) },
                                    shape = SegmentedButtonDefaults.itemShape(i, opts.size)
                                ) { Text(l) }
                            }
                        }
                    }
                }
                SwitchRow("Dynamic color", if (Build.VERSION.SDK_INT >= 31) "Use colors from your wallpaper" else "Requires Android 12+",
                    p.dynamic.value, Build.VERSION.SDK_INT >= 31) { p.dynamic.set(it) }
                Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column(Modifier.padding(16.dp).fillMaxWidth()) {
                        Text("Text size · ${(p.textScale.value * 100).toInt()}%", style = MaterialTheme.typography.bodyLarge)
                        Slider(p.textScale.value, { p.textScale.set(it) }, valueRange = 0.8f..1.4f, steps = 5)
                    }
                }
                SwitchRow("Compact conversation list", "Smaller rows, no previews", p.compact.value) { p.compact.set(it) }
                SwitchRow("Animations", "Expressive transitions and list motion", p.anim.value) { p.anim.set(it) }
            }

            Group("Conversations") {
                SwitchRow("Enter key sends", "Keyboard action button sends instead of new line", p.enterSends.value) { p.enterSends.set(it) }
                SwitchRow("Show message previews", "In the list and in notifications", p.previews.value) { p.previews.set(it) }
                SwitchRow("Confirm before deleting", null, p.confirmDelete.value) { p.confirmDelete.set(it) }
            }

            Group("Notifications") {
                SwitchRow("Message notifications", null, p.notifications.value) { p.notifications.set(it) }
                Row2("System notification settings", "Sound, vibration and channels", onClick = {
                    ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
                })
            }

            Group("About") {
                Row2("bitMessagesPlus", "Version ${BuildConfig.VERSION_NAME} (Session OTA)")
                Row2("Source code", "github.com/cashhwocky/bitMessagesPlus", onClick = {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/cashhwocky/bitMessagesPlus")))
                })
            }
        }
    }

    if (showMautrixDialog) {
        var urlIn by remember { mutableStateOf(p.mautrixUrl.value) }
        var tokIn by remember { mutableStateOf(p.mautrixToken.value) }
        AlertDialog(
            onDismissRequest = { showMautrixDialog = false },
            title = { Text("mautrix-gmessages Bridge") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(urlIn, { urlIn = it }, label = { Text("Server URL (https://...)") }, singleLine = true)
                    OutlinedTextField(tokIn, { tokIn = it }, label = { Text("Access Token (optional)") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    p.mautrixUrl.set(urlIn.trim()); p.mautrixToken.set(tokIn.trim())
                    showMautrixDialog = false; vm.runMautrixTest()
                }) { Text("Save & Test") }
            },
            dismissButton = { TextButton(onClick = { showMautrixDialog = false }) { Text("Cancel") } }
        )
    }

    if (showBitRcsDialog) {
        var urlIn by remember { mutableStateOf(p.bitRcsUrl.value) }
        var numIn by remember { mutableStateOf(p.myPhone.value) }
        AlertDialog(
            onDismissRequest = { showBitRcsDialog = false },
            title = { Text("Zero-Google bitRCS Setup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(urlIn, { urlIn = it }, label = { Text("Firebase RTDB URL") }, singleLine = true)
                    OutlinedTextField(numIn, { numIn = it }, label = { Text("Your Phone Number") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    p.bitRcsUrl.set(urlIn.trim()); p.myPhone.set(numIn.trim())
                    showBitRcsDialog = false; vm.runBitRcsTest(); vm.refresh()
                }) { Text("Save & Test") }
            },
            dismissButton = { TextButton(onClick = { showBitRcsDialog = false }) { Text("Cancel") } }
        )
    }
}