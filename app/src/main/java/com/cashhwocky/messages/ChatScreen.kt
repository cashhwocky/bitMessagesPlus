package com.cashhwocky.messages

import android.text.format.DateFormat
import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ChatScreen(vm: MainVm, id: Long, addr: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val name = remember(addr) { SmsRepo.name(ctx, addr) }
    var text by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    val enterSends = vm.prefs.enterSends.value

    LaunchedEffect(id, addr) { vm.open(id, addr) }
    DisposableEffect(Unit) { onDispose { vm.close() } }

    fun doSend() { vm.send(text); text = "" }
    fun doDelete() { vm.delete(id); onBack() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Avatar(name, 36.dp)
                        Column {
                            Text(name, style = MaterialTheme.typography.titleMedium)
                            if (name != addr) Text(addr, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    IconButton({ if (vm.prefs.confirmDelete.value) confirm = true else doDelete() }) {
                        Icon(Icons.Default.Delete, "Delete conversation")
                    }
                }
            )
        },
        bottomBar = {
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextField(
                    text, { text = it }, Modifier.weight(1f), placeholder = { Text("Text message") },
                    shape = RoundedCornerShape(28.dp), maxLines = 5,
                    colors = TextFieldDefaults.colors(
                        focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                        unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = if (enterSends) ImeAction.Send else ImeAction.Default),
                    keyboardActions = KeyboardActions(onSend = { doSend() })
                )
                AnimatedVisibility(
                    text.isNotBlank(),
                    enter = scaleIn(spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium)) + fadeIn(),
                    exit = scaleOut() + fadeOut()
                ) {
                    FilledIconButton({ doSend() }, Modifier.size(56.dp)) { Icon(Icons.AutoMirrored.Filled.Send, "Send") }
                }
            }
        }
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize(), reverseLayout = true,
            contentPadding = PaddingValues(top = pad.calculateBottomPadding() + 8.dp, bottom = pad.calculateTopPadding() + 8.dp, start = 12.dp, end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(vm.msgs.reversed(), key = { it.id }) { m -> Bubble(m, Modifier.animateItem()) }
        }
    }

    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Delete conversation?") },
        text = { Text("This removes the whole conversation with $name. Requires Messages to be your default SMS app.") },
        confirmButton = { TextButton({ confirm = false; doDelete() }) { Text("Delete") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } }
    )
}

@Composable
fun Bubble(m: Msg, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val shape = if (m.mine) RoundedCornerShape(24.dp, 24.dp, 6.dp, 24.dp) else RoundedCornerShape(24.dp, 24.dp, 24.dp, 6.dp)
    var show by remember { mutableStateOf(false) }
    Column(modifier.fillMaxWidth(), horizontalAlignment = if (m.mine) Alignment.End else Alignment.Start) {
        Surface(
            shape = shape, color = if (m.mine) cs.primary else cs.surfaceContainerHighest,
            contentColor = if (m.mine) cs.onPrimary else cs.onSurface,
            onClick = { show = !show }, modifier = Modifier.widthIn(max = 300.dp)
        ) { Text(m.body, Modifier.padding(horizontal = 16.dp, vertical = 10.dp), style = MaterialTheme.typography.bodyLarge) }
        AnimatedVisibility(show) {
            Text(
                DateFormat.format("EEE, MMM d · h:mm a", Date(m.date)).toString(),
                Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant
            )
        }
    }
}