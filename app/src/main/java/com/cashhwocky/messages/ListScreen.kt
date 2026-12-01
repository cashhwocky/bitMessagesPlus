package com.cashhwocky.messages

import android.Manifest
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val AvatarShapes = listOf(
    MaterialShapes.Cookie9Sided, MaterialShapes.Cookie12Sided, MaterialShapes.Clover4Leaf,
    MaterialShapes.Sunny, MaterialShapes.Flower, MaterialShapes.Pentagon
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun Avatar(name: String, size: androidx.compose.ui.unit.Dp = 52.dp, bigText: Boolean = false) {
    val polygon = remember(name) { AvatarShapes[Math.floorMod(name.hashCode(), AvatarShapes.size)] }
    val shape = polygon.toShape()
    val letter = name.firstOrNull { it.isLetter() }?.uppercase() ?: "#"
    Box(Modifier.size(size).clip(shape).background(MaterialTheme.colorScheme.tertiaryContainer), Alignment.Center) {
        Text(
            letter,
            style = if (bigText) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onTertiaryContainer
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)
@Composable
fun ListScreen(
    vm: MainVm,
    onOpen: (Conv) -> Unit,
    onNew: () -> Unit,
    onOpenRcs: () -> Unit,
    onSettings: () -> Unit
) {
    val ctx = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val sb = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val state = rememberLazyListState()
    val expanded by remember { derivedStateOf { state.firstVisibleItemIndex == 0 } }
    val compact = vm.prefs.compact.value
    val previews = vm.prefs.previews.value

    var menuConv by remember { mutableStateOf<Conv?>(null) }
    var deleteConfirmConv by remember { mutableStateOf<Conv?>(null) }

    val pinnedIds = vm.prefs.pinnedIds
    val pinnedConvs = remember(vm.threads, pinnedIds) {
        pinnedIds.mapNotNull { id -> vm.threads.find { it.id == id } }
    }
    val regularConvs = remember(vm.threads, pinnedIds) {
        val pinSet = pinnedIds.toSet()
        vm.threads.filterNot { it.id in pinSet }
    }

    Scaffold(
        Modifier.nestedScroll(sb.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("Messages") },
                actions = {
                    FilledTonalButton(
                        onClick = onOpenRcs,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text("RCS", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onSettings) { Icon(Icons.Default.Settings, "Settings") }
                },
                scrollBehavior = sb
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNew, expanded = expanded,
                icon = { Icon(Icons.Default.Edit, null) }, text = { Text("New chat") }
            )
        }
    ) { pad ->
        if (vm.loaded && vm.threads.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(pad), Alignment.Center) {
                Text("No conversations yet", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        LazyColumn(
            state = state, modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = pad.calculateTopPadding() + 4.dp, bottom = pad.calculateBottomPadding() + 96.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp)
        ) {
            if (pinnedConvs.isNotEmpty()) {
                item(key = "pinned_grid") {
                    AppleBigSixPinGrid(
                        pinned = pinnedConvs,
                        showPreviews = previews,
                        onOpen = onOpen,
                        onLongPress = { conv ->
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuConv = conv
                        }
                    )
                }
            }

            itemsIndexed(regularConvs, key = { _, c -> c.id }) { i, c ->
                var shown by remember { mutableStateOf(!vm.prefs.anim.value) }
                LaunchedEffect(Unit) { delay(minOf(i, 12) * 35L); shown = true }
                AnimatedVisibility(
                    shown,
                    enter = fadeIn(spring(stiffness = 300f)) + slideInVertically(spring(0.75f, 300f)) { it / 2 },
                    modifier = Modifier.animateItem()
                ) {
                    val name = remember(c.address) { SmsRepo.name(ctx, c.address) }
                    Surface(
                        Modifier
                            .padding(horizontal = 12.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .combinedClickable(
                                onClick = { onOpen(c) },
                                onLongClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    menuConv = c
                                }
                            ),
                        color = if (c.unread) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = if (compact) 8.dp else 14.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Avatar(name, if (compact) 40.dp else 52.dp)
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = if (c.unread) FontWeight.Bold else FontWeight.Medium,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (c.isRcs) {
                                        Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = CircleShape) {
                                            Text(
                                                "RCS",
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                                if (!compact) Text(
                                    if (previews) c.snippet else "Message",
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    DateUtils.getRelativeTimeSpanString(c.date, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString(),
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (c.unread) Box(Modifier.size(10.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                            }
                        }
                    }
                }
            }
        }
    }

    if (menuConv != null) {
        val conv = menuConv!!
        val name = remember(conv.address) { SmsRepo.name(ctx, conv.address) }
        val isPinned = pinnedIds.contains(conv.id)
        ModalBottomSheet(
            onDismissRequest = { menuConv = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(bottom = 6.dp)
                ) {
                    Avatar(name, 42.dp)
                    Column {
                        Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(conv.address, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                SheetMenuButton(
                    icon = Icons.Default.PushPin,
                    label = if (isPinned) "Unpin from top" else "Pin to top (${pinnedIds.size}/6)",
                    tint = MaterialTheme.colorScheme.primary
                ) {
                    val res = vm.prefs.togglePin(conv.id)
                    val msg = when (res) {
                        PinResult.PINNED -> "Pinned $name"
                        PinResult.UNPINNED -> "Unpinned $name"
                        PinResult.FULL -> "Max 6 pinned conversations"
                    }
                    Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
                    menuConv = null
                }

                SheetMenuButton(
                    icon = if (conv.unread) Icons.Default.MarkEmailRead else Icons.Default.MarkEmailUnread,
                    label = if (conv.unread) "Mark as read" else "Mark as unread",
                    tint = MaterialTheme.colorScheme.onSurface
                ) {
                    vm.toggleRead(conv)
                    menuConv = null
                }

                SheetMenuButton(
                    icon = Icons.Default.Delete,
                    label = "Delete conversation",
                    tint = MaterialTheme.colorScheme.error
                ) {
                    menuConv = null
                    if (vm.prefs.confirmDelete.value) {
                        deleteConfirmConv = conv
                    } else {
                        vm.delete(conv.id)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (deleteConfirmConv != null) {
        val conv = deleteConfirmConv!!
        val name = remember(conv.address) { SmsRepo.name(ctx, conv.address) }
        AlertDialog(
            onDismissRequest = { deleteConfirmConv = null },
            title = { Text("Delete conversation?") },
            text = { Text("This removes the whole conversation with $name.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.delete(conv.id)
                    deleteConfirmConv = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmConv = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppleBigSixPinGrid(
    pinned: List<Conv>,
    showPreviews: Boolean,
    onOpen: (Conv) -> Unit,
    onLongPress: (Conv) -> Unit
) {
    val ctx = LocalContext.current
    val rows = pinned.chunked(3)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        rows.forEach { rowItems ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                rowItems.forEach { conv ->
                    val name = remember(conv.address) { SmsRepo.name(ctx, conv.address) }
                    Column(
                        modifier = Modifier
                            .width(102.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .combinedClickable(
                                onClick = { onOpen(conv) },
                                onLongClick = { onLongPress(conv) }
                            )
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(contentAlignment = Alignment.TopCenter) {
                            Avatar(name = name, size = 78.dp, bigText = true)
                            if (conv.unread && showPreviews && conv.snippet.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shadowElevation = 4.dp,
                                    modifier = Modifier
                                        .offset(y = (-8).dp)
                                        .widthIn(max = 96.dp)
                                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                                ) {
                                    Text(
                                        text = conv.snippet,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        fontSize = 10.sp,
                                        lineHeight = 12.sp,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (conv.unread) {
                                Box(
                                    Modifier
                                        .size(8.dp)
                                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                                )
                                Spacer(Modifier.width(5.dp))
                            }
                            Text(
                                text = name,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (conv.unread) FontWeight.Bold else FontWeight.Medium,
                                color = if (conv.unread) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SheetMenuButton(icon: ImageVector, label: String, tint: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable { onClick() }
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            Text(label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = tint)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewChatScreen(onBack: () -> Unit, onStart: (String) -> Unit) {
    val ctx = LocalContext.current
    var query by remember { mutableStateOf("") }
    var draftText by remember { mutableStateOf("") }
    var hasContactsPerm by remember { mutableStateOf(ContactsRepo.hasPermission(ctx)) }
    var contacts by remember { mutableStateOf<List<ContactEntry>>(emptyList()) }

    val contactPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasContactsPerm = granted
    }

    LaunchedEffect(hasContactsPerm, query) {
        if (hasContactsPerm) {
            contacts = withContext(Dispatchers.IO) { ContactsRepo.search(ctx, query) }
        } else {
            contacts = emptyList()
        }
    }

    fun launchChat(target: String) {
        val cleanNum = target.trim()
        if (cleanNum.isBlank()) return
        onStart(cleanNum)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("New chat") },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }
            )
        }
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Search contact or enter number") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Clear, "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(22.dp),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = {
                    val directNum = query.filter { it.isDigit() || it == '+' }
                    if (directNum.length >= 3) launchChat(directNum)
                })
            )

            OutlinedTextField(
                value = draftText,
                onValueChange = { draftText = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Quick message (optional)") },
                shape = RoundedCornerShape(20.dp),
                maxLines = 3
            )

            val typedDigits = query.filter { it.isDigit() || it == '+' }
            if (typedDigits.length >= 3) {
                Button(
                    onClick = { launchChat(typedDigits) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Text $typedDigits")
                }
            }

            if (!hasContactsPerm) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Default.Contacts, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                        Column(Modifier.weight(1f)) {
                            Text("Contacts access off", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer)
                            Text("Allow contacts to search names and text directly.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                        FilledTonalButton(onClick = { contactPermLauncher.launch(Manifest.permission.READ_CONTACTS) }) {
                            Text("Allow")
                        }
                    }
                }
            } else {
                Text(
                    if (query.isBlank()) "Contacts (${contacts.size})" else "Matches (${contacts.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 4.dp)
                )
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(contacts, key = { "${it.id}_${it.phone}" }) { entry ->
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .clickable { launchChat(entry.phone) }
                        ) {
                            Row(
                                Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Avatar(entry.name, 42.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(entry.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${entry.label} · ${entry.phone}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}