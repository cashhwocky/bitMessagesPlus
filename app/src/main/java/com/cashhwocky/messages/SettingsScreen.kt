package com.cashhwocky.messages

import android.app.role.RoleManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.provider.Telephony
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            Group("RCS & Read Receipts") {
                SwitchRow(
                    title = "Live Carrier RCS Bridge",
                    sub = "Pairs to Google Messages for true E2EE RCS, iPhone RCS, reactions & live read receipts",
                    checked = p.rcsBridge.value
                ) { p.rcsBridge.set(it) }
                SwitchRow(
                    title = "Root Jibe RCS Sync (Native UI)",
                    sub = vm.rootStatus,
                    checked = p.rcsRootSync.value
                ) { enabled ->
                    p.rcsRootSync.set(enabled)
                    if (enabled) {
                        vm.checkRootStatus()
                        vm.refresh()
                    }
                }
                SwitchRow(
                    title = "Carrier SMS Delivery Reports",
                    sub = "Request delivery confirmations from carrier for outgoing SMS",
                    checked = p.deliveryReports.value
                ) { p.deliveryReports.set(it) }
                SwitchRow(
                    title = "Checkmarks under messages",
                    sub = "Single check when delivered, double check when read",
                    checked = p.showReceipts.value
                ) { p.showReceipts.set(it) }
            }
            Group("Default app") {
                Row2(
                    if (isDefault) "bitMessagesPlus is your default SMS app" else "Not your default SMS app",
                    "Keep Google Messages default for Live RCS Bridge, or set bitMessagesPlus default for native SMS.",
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
                Row2("bitMessagesPlus", "Version 0.3-rcs")
                Row2("Source code", "github.com/cashhwocky/bitMessagesPlus", onClick = {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/cashhwocky/bitMessagesPlus")))
                })
            }
        }
    }
}