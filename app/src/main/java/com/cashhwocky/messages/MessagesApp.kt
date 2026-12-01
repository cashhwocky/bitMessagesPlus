package com.cashhwocky.messages

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument

@Composable
fun MessagesApp(vm: MainVm, startAddr: String?) {
    val nav = rememberNavController()
    val ctx = LocalContext.current
    val animOn = vm.prefs.anim.value

    LaunchedEffect(Unit) {
        if (vm.prefs.autoCheckUpdates.value) {
            vm.checkUpdates(manual = false)
        }
    }

    LaunchedEffect(startAddr) {
        if (!startAddr.isNullOrBlank()) {
            val tid = SmsRepo.threadIdFor(ctx, startAddr)
            nav.navigate("chat/$tid/${Uri.encode(startAddr)}") { launchSingleTop = true }
        }
    }

    Box(Modifier.fillMaxSize()) {
        NavHost(
            navController = nav,
            startDestination = "list",
            enterTransition = {
                if (!animOn) EnterTransition.None else
                    slideInHorizontally(spring(0.82f, Spring.StiffnessMediumLow)) { it / 4 } +
                        fadeIn(spring(stiffness = Spring.StiffnessMedium))
            },
            exitTransition = {
                if (!animOn) ExitTransition.None else
                    scaleOut(spring(stiffness = Spring.StiffnessMediumLow), targetScale = 0.94f) + fadeOut()
            },
            popEnterTransition = {
                if (!animOn) EnterTransition.None else
                    scaleIn(spring(stiffness = Spring.StiffnessMediumLow), initialScale = 0.94f) + fadeIn()
            },
            popExitTransition = {
                if (!animOn) ExitTransition.None else
                    scaleOut(spring(stiffness = Spring.StiffnessMediumLow), targetScale = 0.90f) +
                        slideOutHorizontally { it / 5 } + fadeOut()
            }
        ) {
            composable("list") {
                if (vm.prefs.rcsBridge.value) {
                    RcsBridgeScreen(
                        onSwitchToNative = { vm.prefs.rcsBridge.set(false) },
                        onOpenSettings = { nav.navigate("settings") }
                    )
                } else {
                    ListScreen(
                        vm = vm,
                        onOpen = { conv -> nav.navigate("chat/${conv.id}/${Uri.encode(conv.address)}") },
                        onNew = { nav.navigate("new") },
                        onOpenRcs = { vm.prefs.rcsBridge.set(true) },
                        onSettings = { nav.navigate("settings") }
                    )
                }
            }
            composable(
                route = "chat/{id}/{addr}",
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType },
                    navArgument("addr") { type = NavType.StringType }
                )
            ) { backStack ->
                val id = backStack.arguments?.getLong("id") ?: 0L
                val addr = Uri.decode(backStack.arguments?.getString("addr") ?: "")
                ChatScreen(vm = vm, id = id, addr = addr, onBack = { nav.popBackStack() })
            }
            composable("new") {
                NewChatScreen(
                    onBack = { nav.popBackStack() },
                    onStart = { num ->
                        val tid = SmsRepo.threadIdFor(ctx, num)
                        nav.navigate("chat/$tid/${Uri.encode(num)}") { popUpTo("new") { inclusive = true } }
                    }
                )
            }
            composable("settings") {
                SettingsScreen(vm = vm, onBack = { nav.popBackStack() })
            }
        }

        // Full-Screen M3E OTA Update Screen
        val info = vm.updateInfo
        AnimatedVisibility(
            visible = vm.showUpdateScreen && info != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut()
        ) {
            if (info != null) {
                UpdateScreen(info = info, onDismiss = { vm.showUpdateScreen = false })
            }
        }
    }
}