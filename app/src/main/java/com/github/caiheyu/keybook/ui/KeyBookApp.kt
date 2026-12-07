package com.github.caiheyu.keybook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ListAlt
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.github.caiheyu.keybook.core.clipboard.SensitiveClipboard
import com.github.caiheyu.keybook.ui.components.KeyBookCard
import com.github.caiheyu.keybook.ui.navigation.AboutRoute
import com.github.caiheyu.keybook.ui.navigation.AccountEditRoute
import com.github.caiheyu.keybook.ui.navigation.AccountRoute
import com.github.caiheyu.keybook.ui.navigation.AppEditRoute
import com.github.caiheyu.keybook.ui.navigation.AppRoute
import com.github.caiheyu.keybook.ui.navigation.CatalogEditRoute
import com.github.caiheyu.keybook.ui.navigation.CatalogRoute
import com.github.caiheyu.keybook.ui.navigation.CompanyEditRoute
import com.github.caiheyu.keybook.ui.navigation.CompanyRoute
import com.github.caiheyu.keybook.ui.navigation.ExportRoute
import com.github.caiheyu.keybook.ui.navigation.GeneratorRoute
import com.github.caiheyu.keybook.ui.navigation.ImportRoute
import com.github.caiheyu.keybook.ui.navigation.LanAccessRoute
import com.github.caiheyu.keybook.ui.navigation.SecretEditRoute
import com.github.caiheyu.keybook.ui.navigation.SecurityRoute
import com.github.caiheyu.keybook.ui.navigation.SettingsRoute
import com.github.caiheyu.keybook.ui.navigation.VaultRoute
import com.github.caiheyu.keybook.ui.screens.AboutScreen
import com.github.caiheyu.keybook.ui.screens.AccountForm
import com.github.caiheyu.keybook.ui.screens.AccountScreen
import com.github.caiheyu.keybook.ui.screens.AppForm
import com.github.caiheyu.keybook.ui.screens.AppScreen
import com.github.caiheyu.keybook.ui.screens.CatalogForm
import com.github.caiheyu.keybook.ui.screens.CatalogScreen
import com.github.caiheyu.keybook.ui.screens.CompanyForm
import com.github.caiheyu.keybook.ui.screens.CompanyScreen
import com.github.caiheyu.keybook.ui.screens.GeneratorScreen
import com.github.caiheyu.keybook.ui.screens.LanAccessScreen
import com.github.caiheyu.keybook.ui.screens.SecretForm
import com.github.caiheyu.keybook.ui.screens.SecurityScreen
import com.github.caiheyu.keybook.ui.screens.SettingsScreen
import com.github.caiheyu.keybook.ui.screens.VaultScreen

@Composable
fun KeyBookApp(
    viewModel: KeyBookViewModel = hiltViewModel(),
    clipboard: SensitiveClipboard = hiltViewModel<ClipboardViewModel>().clipboard,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val route = backStack?.destination?.route.orEmpty()
    val snackbar = remember { SnackbarHostState() }
    val showBottomBar = !route.contains("EditRoute") && !route.contains("ExportRoute") &&
        !route.contains("ImportRoute")

    LaunchedEffect(route) {
        if (!routeKeepsSensitiveDetails(route)) viewModel.releaseSensitiveDetails()
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        clipboard.onBackground()
        viewModel.releaseSensitiveDetails()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { clipboard.onForeground() }

    LaunchedEffect(state.error) {
        state.error?.let {
            snackbar.showSnackbar(it)
            viewModel.dismissError()
        }
    }

    LaunchedEffect(clipboard) {
        clipboard.copyNotices.collect { snackbar.showSnackbar(it) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (showBottomBar) {
                BottomNavigation(
                    route = route,
                    onVault = { navController.navigateRoot(VaultRoute) },
                    onGenerator = { navController.navigateRoot(GeneratorRoute()) },
                    onSettings = { navController.navigateRoot(SettingsRoute) },
                )
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            val fatalError = state.fatalError
            if (fatalError != null) {
                FatalStorageScreen(fatalError)
            } else if (!state.initialized) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "正在初始化加密存储…",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                NavHost(navController, startDestination = VaultRoute) {
                    composable<VaultRoute> {
                        VaultScreen(state, viewModel, navController)
                    }
                    composable<CompanyRoute> { entry ->
                        CompanyScreen(entry.toRoute(), state, viewModel, navController)
                    }
                    composable<AppRoute> { entry ->
                        AppScreen(entry.toRoute(), state, viewModel, navController)
                    }
                    composable<AccountRoute> { entry ->
                        AccountScreen(entry.toRoute(), state, viewModel, navController)
                    }
                    composable<CompanyEditRoute> { entry ->
                        CompanyForm(entry.toRoute(), state, viewModel, navController)
                    }
                    composable<AppEditRoute> { entry ->
                        AppForm(entry.toRoute(), state, viewModel, navController)
                    }
                    composable<AccountEditRoute> { entry ->
                        AccountForm(entry.toRoute(), state, viewModel, navController)
                    }
                    composable<SecretEditRoute> { entry ->
                        SecretForm(entry.toRoute(), state, viewModel, navController)
                    }
                    composable<GeneratorRoute> { entry ->
                        GeneratorScreen(entry.toRoute<GeneratorRoute>().openPresetManager, state, viewModel)
                    }
                    composable<SettingsRoute> { SettingsScreen(state, viewModel, navController) }
                    composable<CatalogRoute> { CatalogScreen(state, viewModel, navController) }
                    composable<CatalogEditRoute> { entry ->
                        CatalogForm(entry.toRoute(), state, viewModel, navController)
                    }
                    composable<AboutRoute> { AboutScreen(state, viewModel, navController) }
                    composable<SecurityRoute> { SecurityScreen(navController) }
                    composable<LanAccessRoute> { LanAccessScreen(navController) }
                    composable<ExportRoute> { entry ->
                        ExportScreen(entry.toRoute(), state, viewModel, navController)
                    }
                    composable<ImportRoute> {
                        ImportScreen(state, viewModel, navController)
                    }
                }
            }
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}

internal fun routeKeepsSensitiveDetails(route: String): Boolean =
    route.contains("AccountRoute") || route.contains("AccountEditRoute") ||
        route.contains("SecretEditRoute")

internal inline fun <reified T : Any> NavController.navigateRoot(route: T) {
    navigate(route) {
        popUpTo<VaultRoute> { inclusive = false }
        launchSingleTop = true
    }
}

@Composable
private fun FatalStorageScreen(detail: String) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        KeyBookCard(shape = MaterialTheme.shapes.large) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    Icons.Outlined.Shield,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.height(16.dp))
                Text("无法打开加密存储", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                Text(
                    "为避免覆盖现有数据，密钥册已停止加载。请勿卸载或清除应用数据。",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun BottomNavigation(
    route: String,
    onVault: () -> Unit,
    onGenerator: () -> Unit,
    onSettings: () -> Unit,
) {
    val itemColors = NavigationBarItemDefaults.colors(
        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
        selectedTextColor = MaterialTheme.colorScheme.primary,
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 0.dp,
        ) {
            NavigationBarItem(
                selected = route.contains("VaultRoute") || route.contains("CompanyRoute") ||
                    route.contains("AppRoute") || route.contains("AccountRoute"),
                onClick = onVault,
                icon = { Icon(Icons.AutoMirrored.Outlined.ListAlt, null) },
                label = { Text("记录") },
                colors = itemColors,
            )
            NavigationBarItem(
                selected = route.contains("GeneratorRoute"),
                onClick = onGenerator,
                icon = { Icon(Icons.Outlined.AutoAwesome, null) },
                label = { Text("生成器") },
                colors = itemColors,
            )
            NavigationBarItem(
                selected = route.contains("SettingsRoute") || route.contains("AboutRoute") ||
                    route.contains("SecurityRoute") || route.contains("CatalogRoute") ||
                    route.contains("LanAccessRoute"),
                onClick = onSettings,
                icon = { Icon(Icons.Outlined.Settings, null) },
                label = { Text("设置") },
                colors = itemColors,
            )
        }
    }
}
