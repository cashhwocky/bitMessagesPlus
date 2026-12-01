package com.cashhwocky.messages

import android.text.format.DateUtils
import androidx.compose.animation.*
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val AvatarShapes = listOf(
    MaterialShapes.Cookie9Sided, MaterialShapes.Cookie12Sided, MaterialShapes.Clover4Leaf,
    MaterialShapes.Sunny, MaterialShapes.Flower, MaterialShapes.Pentagon
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun Avatar(name: String, size: androidx.compose.ui.unit.Dp = 52.dp) {
    val polygon = remember(name) { AvatarShapes[Math.floorMod(name.hashCode(), AvatarShapes.size)] }
    val shape = polygon.toShape()
    val letter = name.firstOrNull { it.isLetter() }?.uppercase() ?: "#"
    Box(Modifier.size(size).clip(shape).background(MaterialTheme.colorScheme.tertiaryContainer), Alignment.Center) {
        Text(letter, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onTertiaryContainer)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ListScreen(vm: MainVm, onOpen: (Conv) -> Unit, onNew: () -> Unit, onSettings: () -> Unit) {
    val ctx = LocalContext.current
    val sb = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val state = rememberLazyListState()
    val expanded by remember { derivedStateOf { state.firstVisibleItemIndex == 0 } }
    val compact = vm.prefs.compact.value
    val previews = vm.prefs.previews.value

    Scaffold(
        Modifier.nestedScroll(sb.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("Messages") },
                actions = { IconButton(onSettings) { Icon(Icons.Default.Settings, "Settings") } },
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
            verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 4.dp)
        ) {
            itemsIndexed(vm.threads, key = { _, c -> c.id }) { i, c ->
                var shown by remember { mutableStateOf(!vm.prefs.anim.value) }
                LaunchedEffect(Unit) { delay(minOf(i, 12) * 35L); shown = true }
                AnimatedVisibility(
                    shown,
                    enter = fadeIn(spring(stiffness = 300f)) + slideInVertically(spring(0.75f, 300f)) { it / 2 },
                    modifier = Modifier.animateItem()
                ) {
                    val name = remember(c.address) { SmsRepo.name(ctx, c.address) }
                    Surface(
                        Modifier.padding(horizontal = 12.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).clickable { onOpen(c) },
                        color = if (c.unread) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = if (compact) 8.dp else 14.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Avatar(name, if (compact) 40.dp else 52.dp)
                            Column(Modifier.weight(1f)) {
                                Text(
                                    name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = if (c.unread) FontWeight.Bold else FontWeight.Medium
                                )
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewChatScreen(onBack: () -> Unit, onStart: (String) -> Unit) {
    var num by remember { mutableStateOf("") }
    Scaffold(topBar = {
        TopAppBar(title = { Text("New chat") },
            navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } })
    }) { pad ->
        Column(Modifier.padding(pad).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            OutlinedTextField(
                num, { num = it }, Modifier.fillMaxWidth(), label = { Text("Phone number") }, singleLine = true,
                shape = RoundedCornerShape(20.dp),
                keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone)
            )
            Button(onClick = { onStart(num.trim()) }, enabled = num.isNotBlank(), modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text("Start conversation")
            }
        }
    }
}