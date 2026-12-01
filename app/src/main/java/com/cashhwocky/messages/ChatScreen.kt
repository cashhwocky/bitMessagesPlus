package com.cashhwocky.messages

import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ChatScreen(vm: MainVm, id: Long, addr: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current
    val name = remember(addr) { SmsRepo.name(ctx, addr) }
    var text by remember { mutableStateOf(vm.forwardDraft) }
    var confirm by remember { mutableStateOf(false) }
    var selectedMsg by remember { mutableStateOf<Msg?>(null) }
    var detailsMsg by remember { mutableStateOf<Msg?>(null) }
    val enterSends = vm.prefs.enterSends.value
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        if (vm.forwardDraft.isNotEmpty()) {
            text = vm.forwardDraft
            vm.forwardDraft = ""
        }
    }

    LaunchedEffect(id, addr) { vm.open(id, addr) }
    DisposableEffect(Unit) { onDispose { vm.close() } }

    LaunchedEffect(vm.msgs.size) {
        if (vm.msgs.isNotEmpty()) {
            listState.scrollToItem(0)
        }
    }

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
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextField(
                    text, { text = it }, Modifier.weight(1f), placeholder = { Text("Text message") },
                    shape = RoundedCornerShape(28.dp), maxLines = 5,
                    colors = TextFieldDefaults.colors(
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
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
        // Fixed: proper top/bottom contentPadding + Arrangement.Bottom so messages stay anchored right above the input bar and keyboard
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            reverseLayout = true,
            contentPadding = PaddingValues(
                top = pad.calculateTopPadding() + 8.dp,
                bottom = pad.calculateBottomPadding() + 12.dp,
                start = 12.dp,
                end = 12.dp
            ),
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Bottom)
        ) {
            items(vm.msgs.reversed(), key = { it.id }) { m ->
                Bubble(
                    m = m,
                    reaction = vm.prefs.reactions[m.id],
                    onLongPress = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        selectedMsg = m
                    },
                    onClearReaction = { vm.prefs.toggleReaction(m.id, null) },
                    modifier = Modifier.animateItem()
                )
            }
        }
    }

    // Message Bubble Hold Menu
    if (selectedMsg != null) {
        val m = selectedMsg!!
        ModalBottomSheet(
            onDismissRequest = { selectedMsg = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Quick Emoji Reaction Bar
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(vertical = 8.dp, horizontal = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf("❤️", "😂", "😮", "😢", "👍", "🔥").forEach { emoji ->
                        val active = vm.prefs.reactions[m.id] == emoji
                        Text(
                            text = emoji,
                            fontSize = 24.sp,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                                .clickable {
                                    vm.prefs.toggleReaction(m.id, emoji)
                                    selectedMsg = null
                                }
                                .padding(6.dp)
                        )
                    }
                }

                SheetMenuButton(
                    icon = Icons.Default.ContentCopy,
                    label = "Copy text",
                    tint = MaterialTheme.colorScheme.primary
                ) {
                    clipboard.setText(AnnotatedString(m.body))
                    Toast.makeText(ctx, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                    selectedMsg = null
                }

                SheetMenuButton(
                    icon = Icons.Default.Share,
                    label = "Forward message",
                    tint = MaterialTheme.colorScheme.onSurface
                ) {
                    vm.forwardDraft = m.body
                    selectedMsg = null
                    onBack()
                }

                SheetMenuButton(
                    icon = Icons.Default.Info,
                    label = "Message details",
                    tint = MaterialTheme.colorScheme.onSurface
                ) {
                    selectedMsg = null
                    detailsMsg = m
                }

                SheetMenuButton(
                    icon = Icons.Default.Delete,
                    label = "Delete message",
                    tint = MaterialTheme.colorScheme.error
                ) {
                    selectedMsg = null
                    vm.deleteMessage(m.id) { deleted ->
                        Toast.makeText(
                            ctx,
                            if (deleted) "Message deleted" else "Hidden (set as Default SMS to delete permanently)",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (detailsMsg != null) {
        val m = detailsMsg!!
        AlertDialog(
            onDismissRequest = { detailsMsg = null },
            title = { Text("Message details") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Type: ${if (m.mine) "Sent SMS" else "Received SMS"}")
                    Text("Number: $addr")
                    Text("Time: ${DateFormat.format("EEE, MMM d, yyyy · h:mm:ss a", Date(m.date))}")
                    Text("Length: ${m.body.length} chars")
                }
            },
            confirmButton = {
                TextButton(onClick = { detailsMsg = null }) { Text("Done") }
            }
        )
    }

    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Delete conversation?") },
        text = { Text("This removes the whole conversation with $name. Requires Messages to be your default SMS app.") },
        confirmButton = { TextButton({ confirm = false; doDelete() }) { Text("Delete") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Bubble(
    m: Msg,
    reaction: String?,
    onLongPress: () -> Unit,
    onClearReaction: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val shape = if (m.mine) RoundedCornerShape(24.dp, 24.dp, 6.dp, 24.dp) else RoundedCornerShape(24.dp, 24.dp, 24.dp, 6.dp)
    var show by remember { mutableStateOf(false) }
    Column(modifier.fillMaxWidth(), horizontalAlignment = if (m.mine) Alignment.End else Alignment.Start) {
        Box(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(shape)
                .background(if (m.mine) cs.primary else cs.surfaceContainerHighest)
                .combinedClickable(
                    onClick = { show = !show },
                    onLongClick = onLongPress
                )
        ) {
            Text(
                m.body,
                Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = if (m.mine) cs.onPrimary else cs.onSurface
            )
        }
        if (reaction != null) {
            Text(
                text = reaction,
                fontSize = 14.sp,
                modifier = Modifier
                    .offset(y = (-6).dp)
                    .clip(CircleShape)
                    .background(cs.surfaceContainer)
                    .border(1.dp, cs.primary.copy(alpha = 0.45f), CircleShape)
                    .clickable { onClearReaction() }
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
        AnimatedVisibility(show) {
            Text(
                DateFormat.format("EEE, MMM d · h:mm a", Date(m.date)).toString(),
                Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant
            )
        }
    }
}