package com.calculator.app.ui.nav

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.calculator.app.AppViewModel
import com.calculator.app.ui.calculator.CalculatorScreen
import com.calculator.app.ui.components.rememberReduceMotion
import com.calculator.app.ui.screens.AboutScreen
import com.calculator.app.ui.screens.HistoryScreen
import com.calculator.app.ui.screens.PlannedScreen
import com.calculator.app.ui.screens.SafeCopyScreen
import com.calculator.app.ui.screens.SettingsScreen
import com.calculator.app.ui.screens.ToolsScreen
import com.calculator.app.ui.screens.VaultDashboardScreen
import com.calculator.app.ui.screens.VaultSectionScreen
import com.calculator.app.ui.theme.LocalCalcPalette
import kotlinx.coroutines.launch

@Composable
fun AppRoot(vm: AppViewModel) {
    var current by rememberSaveable { mutableStateOf(Destination.Calculator) }
    var vaultItem by rememberSaveable { mutableStateOf<VaultItem?>(null) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val context = LocalContext.current

    // Auto-lock: leaving the app (home, recents, another app) locks the dashboard. Rotation does not.
    // Exception: while a system picker / file dialog is open (vm.externalPending) we must stay unlocked to receive its result.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (!vm.externalPending && (context as? Activity)?.isChangingConfigurations != true) vm.lockVault()
    }
    // Back in the app with a picker still marked open and no result delivered (user came back another way): lock.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (vm.externalPending) { vm.endExternal(); vm.lockVault() }
    }
    LaunchedEffect(vm.vaultOpen) { if (!vm.vaultOpen) vaultItem = null }

    // Block screenshots / recents thumbnail while the private dashboard is open.
    DisposableEffect(vm.vaultOpen, vm.secureScreen) {
        val window = (context as? Activity)?.window
        if (vm.vaultOpen && vm.secureScreen) window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }

    val reduceMotion = rememberReduceMotion()
    Crossfade(
        targetState = vm.vaultOpen,
        animationSpec = if (reduceMotion) snap<Float>() else tween<Float>(320),
        label = "appMode",
    ) { open ->
        if (open) {
            BackHandler { if (vaultItem != null) vaultItem = null else vm.lockVault() }
            AnimatedContent(
                targetState = vaultItem,
                transitionSpec = {
                    if (reduceMotion) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else if (targetState != null) {
                        (slideInHorizontally(tween(280)) { it / 6 } + fadeIn(tween(280))) togetherWith fadeOut(tween(160))
                    } else {
                        fadeIn(tween(280)) togetherWith (slideOutHorizontally(tween(280)) { it / 6 } + fadeOut(tween(200)))
                    }
                },
                label = "vaultNav",
            ) { item ->
                if (item == null) {
                    VaultDashboardScreen(vm, onOpen = { vaultItem = it }, onExit = vm::lockVault)
                } else {
                    val kind = item.kind
                    if (kind != null) {
                        VaultSectionScreen(vm, item, kind, onBack = { vaultItem = null }, onExit = vm::lockVault)
                    } else if (item == VaultItem.SafeCopy) {
                        SafeCopyScreen(vm, onBack = { vaultItem = null }, onExit = vm::lockVault)
                    } else {
                        PlannedScreen(item, onBack = { vaultItem = null }, onExit = vm::lockVault)
                    }
                }
            }
        } else {
            PublicApp(vm, current, { current = it }, drawerState)
        }
    }
}

@Composable
private fun PublicApp(vm: AppViewModel, current: Destination, setCurrent: (Destination) -> Unit, drawerState: DrawerState) {
    val scope = rememberCoroutineScope()
    val openMenu: () -> Unit = { scope.launch { drawerState.open() } }
    val goHome: () -> Unit = { setCurrent(Destination.Calculator) }

    // Back: close drawer first, then return to the calculator, then leave the app.
    BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }
    BackHandler(enabled = !drawerState.isOpen && current != Destination.Calculator) { goHome() }

    fun navigate(d: Destination) {
        when (d) {
            Destination.Scientific -> { setCurrent(Destination.Calculator); vm.setScientific(true) }
            Destination.Calculator -> { setCurrent(d); vm.setScientific(false) }
            else -> setCurrent(d)
        }
        scope.launch { drawerState.close() }
    }

    // The drawer slides in from the right (three-dot button); layout direction is flipped for the drawer
    // container only and restored for everything inside it.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = drawerState.isOpen,
            drawerContent = {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    DrawerContent(vm, current, ::navigate)
                }
            },
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                when (current) {
                    Destination.Calculator, Destination.Scientific ->
                        CalculatorScreen(vm, onOpenHistory = { setCurrent(Destination.History) }, onOpenMenu = openMenu)
                    Destination.Tools -> ToolsScreen(onBack = goHome, onMenu = openMenu)
                    Destination.History -> HistoryScreen(vm, onBack = goHome, onMenu = openMenu, onUse = goHome)
                    Destination.Settings -> SettingsScreen(vm, onBack = goHome, onMenu = openMenu)
                    Destination.About -> AboutScreen(onBack = goHome, onMenu = openMenu)
                }
            }
        }
    }
}

@Composable
private fun DrawerContent(vm: AppViewModel, current: Destination, onNavigate: (Destination) -> Unit) {
    val p = LocalCalcPalette.current
    ModalDrawerSheet(
        drawerShape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp),
        drawerContainerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Row(Modifier.padding(horizontal = 24.dp, vertical = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).background(p.keyOp, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Calculate, contentDescription = null, tint = p.keyOpText)
                }
                Spacer(Modifier.width(16.dp))
                Text("Calculator", fontSize = 22.sp, color = p.displayText)
            }
            Destination.entries.groupBy { it.section }.forEach { (section, items) ->
                HorizontalDivider(Modifier.padding(horizontal = 24.dp, vertical = 4.dp), color = p.secondaryText.copy(alpha = 0.2f))
                Text(
                    section.uppercase(), fontSize = 11.sp, color = p.secondaryText,
                    modifier = Modifier.padding(start = 28.dp, top = 8.dp, bottom = 4.dp),
                )
                items.forEach { d ->
                    val selected = when (d) {
                        Destination.Calculator -> current == Destination.Calculator && !vm.scientificExpanded
                        Destination.Scientific -> current == Destination.Calculator && vm.scientificExpanded
                        else -> current == d
                    }
                    NavigationDrawerItem(
                        label = { Text(d.title) },
                        icon = { Icon(d.icon, contentDescription = null) },
                        selected = selected,
                        onClick = { onNavigate(d) },
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                        colors = NavigationDrawerItemDefaults.colors(
                            selectedContainerColor = p.keyOp.copy(alpha = 0.28f),
                            unselectedContainerColor = Color.Transparent,
                            selectedTextColor = p.accent,
                            unselectedTextColor = p.displayText,
                            selectedIconColor = p.accent,
                            unselectedIconColor = p.secondaryText,
                        ),
                    )
                }
            }
        }
    }
}
