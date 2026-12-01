package com.cashhwocky.messages

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun UpdateScreen(info: UpdateInfo, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()

    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var downloadedApk by remember { mutableStateOf<File?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = !downloading) { onDismiss() }

    Surface(Modifier.fillMaxSize(), color = cs.background) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(24.dp))

            Box(
                Modifier
                    .size(92.dp)
                    .clip(MaterialShapes.Cookie12Sided.toShape())
                    .background(cs.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.SystemUpdate, null, tint = cs.onPrimaryContainer, modifier = Modifier.size(44.dp))
            }

            Spacer(Modifier.height(20.dp))
            Text("Update Available", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(color = cs.surfaceContainerHigh, shape = CircleShape) {
                    Text("v${BuildConfig.VERSION_NAME}", Modifier.padding(horizontal = 12.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                }
                Text("->", color = cs.primary, fontWeight = FontWeight.Bold)
                Surface(color = cs.primary, shape = CircleShape) {
                    Text(info.tag, Modifier.padding(horizontal = 12.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = cs.onPrimary)
                }
            }

            if (info.apkSizeBytes > 0) {
                Spacer(Modifier.height(6.dp))
                val mb = String.format("%.1f MB", info.apkSizeBytes / (1024f * 1024f))
                Text("Signed Release OTA • $mb", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            }

            Spacer(Modifier.height(24.dp))

            Surface(
                color = cs.surfaceContainer,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.fillMaxWidth().weight(1f)
            ) {
                Column(Modifier.padding(20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.NewReleases, null, tint = cs.primary, modifier = Modifier.size(20.dp))
                        Text(info.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Text(info.notes, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, lineHeight = 20.sp)
                }
            }

            Spacer(Modifier.height(20.dp))

            if (errorMsg != null) {
                Text(errorMsg!!, color = cs.error, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
            }

            if (downloading) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(10.dp).clip(CircleShape)
                    )
                    Text("Downloading signed OTA... ${(progress * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = cs.primary)
                }
            } else {
                Button(
                    onClick = {
                        errorMsg = null
                        val existing = downloadedApk
                        if (existing != null && existing.exists()) {
                            val launched = GitHubUpdater.installApk(ctx, existing)
                            if (!launched) Toast.makeText(ctx, "Allow install permission, then tap Install again", Toast.LENGTH_LONG).show()
                        } else {
                            downloading = true
                            progress = 0f
                            scope.launch {
                                val res = GitHubUpdater.downloadApk(ctx, info.apkUrl) { p -> progress = p }
                                downloading = false
                                res.onSuccess { file ->
                                    downloadedApk = file
                                    val launched = GitHubUpdater.installApk(ctx, file)
                                    if (!launched) Toast.makeText(ctx, "Enable 'Allow from this source', then tap Install APK", Toast.LENGTH_LONG).show()
                                }.onFailure { err ->
                                    errorMsg = "Download failed: ${err.message}"
                                }
                            }
                        }
                    },
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth().height(58.dp)
                ) {
                    Icon(Icons.Default.Download, null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (downloadedApk != null) "Install APK Now" else "Download & Install Update",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(10.dp))
                TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Text("Not now")
                }
            }
        }
    }
}