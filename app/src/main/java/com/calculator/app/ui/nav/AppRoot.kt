package com.calculator.app.ui.nav

import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calculator.app.AppViewModel
import com.calculator.app.ui.calculator.CalculatorScreen
import com.calculator.app.ui.screens.AboutScreen
import com.calculator.app.ui.screens.HistoryScreen
import com.calculator.app.ui.screens.PlannedScreen
import com.calculator.app.ui.screens.SettingsScreen
import com.calculator.app.ui.theme.LocalCalcPalette
import kotlinx.coroutines.launch

@Composable
fun AppRoot(vm: AppViewModel) {
    var current by rememberSaveable { mutableStateOf(Destination.Calculator) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val openMenu: () -> Unit = { scope.launch { drawerState.open() } }
    val goHome: () -> Unit = { current = Destination.Calculator }

    // Back: close drawer first, then return to the calculator, then leave the app.
    BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }
    BackHandler(enabled = !drawerState.isOpen && current != Destination.Calculator) { goHome() }

    fun navigate(d: Destination) {
        when (d) {
            Destination.Scientific -> { current = Destination.Calculator; vm.setScientific(true) }
            Destination.Calculator -> { current = d; vm.setScientific(false) }
            else -> current = d
        }
        scope.launch { drawerState.close() }
    }

    // The drawer slides in from the right (opened by the three-dot button); layout direction is flipped
    // for the drawer container only and restored for everything inside it.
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
                        CalculatorScreen(vm, onOpenHistory = { current = Destination.History }, onOpenMenu = openMenu)
                    Destination.History -> HistoryScreen(vm, onBack = goHome, onMenu = openMenu, onUse = goHome)
                    Destination.Settings -> SettingsScreen(vm, onBack = goHome, onMenu = openMenu)
                    Destination.About -> AboutScreen(onBack = goHome, onMenu = openMenu)
                    else -> PlannedScreen(current, onBack = goHome, onMenu = openMenu)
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
            // Header: logo + branding + user-configurable identity
            Row(Modifier.padding(horizontal = 24.dp, vertical = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).background(p.keyOp, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Calculate, contentDescription = null, tint = p.keyOpText)
                }
                Spacer(Modifier.width(16.dp))
                Column {
                    Text("Calculator", fontSize = 22.sp, color = p.displayText)
                    Text(vm.identityName, fontSize = 13.sp, color = p.secondaryText)
                }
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
                    val badge: (@Composable () -> Unit)? = if (d.plannedPhase != null) {
                        ({ Text("Soon", fontSize = 11.sp, color = p.secondaryText) })
                    } else null
                    NavigationDrawerItem(
                        label = { Text(d.title) },
                        icon = { Icon(d.icon, contentDescription = null) },
                        badge = badge,
                        selected = selected,
                        onClick = { onNavigate(d) },
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                        colors = NavigationDrawerItemDefaults.colors(
                            selectedContainerColor = p.keyOp.copy(alpha = 0.28f),
                            unselectedContainerColor = Color0,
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

private val Color0 = androidx.compose.ui.graphics.Color.Transparent
