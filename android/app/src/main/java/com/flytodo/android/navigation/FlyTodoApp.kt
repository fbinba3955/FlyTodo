package com.flytodo.android.navigation

import android.net.Uri
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.flytodo.android.AppContainer
import com.flytodo.android.core.designsystem.FlyTodoTheme
import com.flytodo.android.core.model.QuickCaptureAction
import com.flytodo.android.core.network.SessionExpiredBus
import com.flytodo.android.feature.auth.AuthScreen
import com.flytodo.android.feature.auth.ServerConnectScreen
import com.flytodo.android.feature.books.BookTagsScreen
import com.flytodo.android.feature.books.BookWallScreen
import com.flytodo.android.feature.composer.ComposerScreen
import com.flytodo.android.feature.composer.DraftBoxScreen
import com.flytodo.android.feature.events.EventDetailScreen
import com.flytodo.android.feature.events.ImageLightboxScreen
import com.flytodo.android.feature.settings.SettingsScreen
import com.flytodo.android.feature.shell.MainShellScreen

private const val TRANSITION_MS = 260

/**
 * FlyTodo 根导航宿主（严格采用 Navigation Compose 多页面 Push/Pop BackStack 模式）：
 * - 顶层路由：splash / server_connect / auth / main_shell
 * - 独立入栈二级页：composer / event_detail/{eventId} / image_viewer/{eventId}/{initialIndex} / books_manage / book_tags/{bookId} / drafts / settings
 * - 全量配置原生水平滑入/滑出 + 轻淡入淡出过渡动画，支持系统返回键与预测性返回手势，返回时原列表状态与滚动位置无损保留。
 */
@Composable
fun FlyTodoApp(
    container: AppContainer,
    pendingDeepLink: Uri?,
    onDeepLinkConsumed: () -> Unit,
) {
    val navController = rememberNavController()
    val colors = FlyTodoTheme.colors

    // 全局 401 会话过期事件监听：清理本地会话并平滑回退到登录页（草稿队列暂停但不丢草稿）
    LaunchedEffect(Unit) {
        SessionExpiredBus.events.collect { expiredProfileId ->
            if (container.repository.currentProfileId() == expiredProfileId) {
                container.repository.clearCurrentSessionLocally()
                navController.navigate(AppRoutes.AUTH) {
                    popUpTo(0) { inclusive = true }
                    launchSingleTop = true
                }
            }
        }
    }

    // 处理外部通知栏 / 桌面快捷方式 DeepLink
    LaunchedEffect(pendingDeepLink) {
        val target = AppRoutes.parseDeepLink(pendingDeepLink) ?: return@LaunchedEffect
        val profile = container.preferencesStore.snapshotActiveProfile()
        val loggedIn = profile != null && profile.isLoggedIn &&
            !container.tokenStore.getToken(profile.tokenRefKey).isNullOrBlank()
        if (loggedIn) {
            when (target) {
                is AppRoutes.DeepLinkTarget.Todo -> {
                    navController.navigate(AppRoutes.mainShell(tab = 2, highlightTodoId = target.todoId)) {
                        popUpTo(AppRoutes.MAIN_SHELL_PATTERN) { inclusive = true }
                        launchSingleTop = true
                    }
                }
                is AppRoutes.DeepLinkTarget.Event -> {
                    navController.navigate(AppRoutes.eventDetail(target.eventId))
                }
                AppRoutes.DeepLinkTarget.Drafts -> {
                    navController.navigate(AppRoutes.DRAFTS)
                }
                is AppRoutes.DeepLinkTarget.Composer -> {
                    navController.navigate(
                        AppRoutes.composer(bookId = target.bookId, action = target.action)
                    )
                }
            }
            onDeepLinkConsumed()
        }
    }

    NavHost(
        navController = navController,
        startDestination = AppRoutes.SPLASH,
        enterTransition = {
            slideIntoContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Left,
                animationSpec = tween(TRANSITION_MS),
            ) + fadeIn(tween(TRANSITION_MS))
        },
        exitTransition = {
            slideOutOfContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Left,
                animationSpec = tween(TRANSITION_MS),
                targetOffset = { it / 4 },
            ) + fadeOut(tween(TRANSITION_MS))
        },
        popEnterTransition = {
            slideIntoContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Right,
                animationSpec = tween(TRANSITION_MS),
                initialOffset = { it / 4 },
            ) + fadeIn(tween(TRANSITION_MS))
        },
        popExitTransition = {
            slideOutOfContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Right,
                animationSpec = tween(TRANSITION_MS),
            ) + fadeOut(tween(TRANSITION_MS))
        },
    ) {
        // 1. 启动页 Splash：读取当前 ServerProfile 与 Keystore Token 自动分流
        composable(AppRoutes.SPLASH) {
            LaunchedEffect(Unit) {
                val profile = container.preferencesStore.snapshotActiveProfile()
                val token = profile?.let { container.tokenStore.getToken(it.tokenRefKey) }
                val nextRoute = when {
                    profile == null -> AppRoutes.SERVER_CONNECT
                    !profile.isLoggedIn || token.isNullOrBlank() -> AppRoutes.AUTH
                    else -> {
                        container.sseClient.onForeground()
                        AppRoutes.mainShell(tab = 2)
                    }
                }
                navController.navigate(nextRoute) {
                    popUpTo(AppRoutes.SPLASH) { inclusive = true }
                    launchSingleTop = true
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.bgCanvas),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "FlyTodo",
                        style = MaterialTheme.typography.displaySmall,
                        color = colors.ink1,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    CircularProgressIndicator(color = colors.accentBlue)
                }
            }
        }

        // 2. 服务器连接与多服务器管理页
        composable(AppRoutes.SERVER_CONNECT) {
            val canPop = navController.previousBackStackEntry != null
            ServerConnectScreen(
                container = container,
                canNavigateBack = canPop,
                onNavigateBack = { navController.popBackStack() },
                onProceedToAuth = {
                    navController.navigate(AppRoutes.AUTH) {
                        popUpTo(AppRoutes.SERVER_CONNECT) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onProceedToMain = {
                    navController.navigate(AppRoutes.mainShell(tab = 2)) {
                        popUpTo(0) { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }

        // 3. 登录 / 邀请码注册页
        composable(AppRoutes.AUTH) {
            AuthScreen(
                container = container,
                onAuthSuccess = {
                    navController.navigate(AppRoutes.mainShell(tab = 2)) {
                        popUpTo(0) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onSwitchServer = {
                    navController.navigate(AppRoutes.SERVER_CONNECT)
                },
            )
        }

        // 4. 主框架（对称 4-Tab：事件簿 / 笔记 / 待办 / 我的 + 右下角 56dp FAB + 3 项快记 Speed-Dial）
        composable(
            route = AppRoutes.MAIN_SHELL_PATTERN,
            arguments = listOf(
                navArgument("tab") { type = NavType.IntType; defaultValue = 2 },
                navArgument("highlightTodoId") { type = NavType.StringType; defaultValue = "" },
            ),
        ) { backStackEntry ->
            val initialTab = backStackEntry.arguments?.getInt("tab") ?: 2
            val highlightTodoId = backStackEntry.arguments?.getString("highlightTodoId")?.takeIf { it.isNotBlank() }

            MainShellScreen(
                container = container,
                initialTab = initialTab,
                highlightTodoId = highlightTodoId,
                onOpenComposer = { bookId, action, entryType ->
                    navController.navigate(
                        AppRoutes.composer(bookId = bookId, action = action, entryType = entryType)
                    )
                },
                onOpenEventDetail = { eventId ->
                    navController.navigate(AppRoutes.eventDetail(eventId))
                },
                onOpenImageViewer = { eventId, idx ->
                    navController.navigate(AppRoutes.imageViewer(eventId, idx))
                },
                onOpenBookWall = {
                    navController.navigate(AppRoutes.BOOKS_MANAGE)
                },
                onOpenBookTags = { bookId ->
                    navController.navigate(AppRoutes.bookTags(bookId))
                },
                onOpenDraftBox = {
                    navController.navigate(AppRoutes.DRAFTS)
                },
                onOpenSettings = {
                    navController.navigate(AppRoutes.SETTINGS)
                },
                onOpenServerConnect = {
                    navController.navigate(AppRoutes.SERVER_CONNECT)
                },
            )
        }

        // 5. 一体化事件/笔记记录页（独立入栈页面）
        composable(
            route = AppRoutes.COMPOSER_PATTERN,
            arguments = listOf(
                navArgument("bookId") { type = NavType.StringType; defaultValue = "" },
                navArgument("action") { type = NavType.StringType; defaultValue = QuickCaptureAction.NOTE.key },
                navArgument("draftId") { type = NavType.StringType; defaultValue = "" },
                navArgument("entryType") { type = NavType.StringType; defaultValue = "event" },
            ),
        ) { backStackEntry ->
            val bookId = backStackEntry.arguments?.getString("bookId")?.takeIf { it.isNotBlank() }
            val action = QuickCaptureAction.fromKey(backStackEntry.arguments?.getString("action"))
            val draftId = backStackEntry.arguments?.getString("draftId")?.takeIf { it.isNotBlank() }
            val entryType = backStackEntry.arguments?.getString("entryType") ?: "event"

            ComposerScreen(
                container = container,
                initialBookId = bookId,
                initialAction = action,
                editDraftId = draftId,
                initialEntryType = entryType,
                onNavigateBack = { navController.popBackStack() },
            )
        }

        // 6. 笔记式事件详情页（独立入栈页面）
        composable(
            route = AppRoutes.EVENT_DETAIL_PATTERN,
            arguments = listOf(
                navArgument("eventId") { type = NavType.StringType },
            ),
        ) { backStackEntry ->
            val eventId = backStackEntry.arguments?.getString("eventId").orEmpty()
            EventDetailScreen(
                container = container,
                eventId = eventId,
                onNavigateBack = { navController.popBackStack() },
                onOpenImageViewer = { evId, idx ->
                    navController.navigate(AppRoutes.imageViewer(evId, idx))
                },
            )
        }

        // 7. 高清原图双指缩放查看器（独立入栈页面）
        composable(
            route = AppRoutes.IMAGE_VIEWER_PATTERN,
            arguments = listOf(
                navArgument("eventId") { type = NavType.StringType },
                navArgument("initialIndex") { type = NavType.IntType; defaultValue = 0 },
            ),
        ) { backStackEntry ->
            val eventId = backStackEntry.arguments?.getString("eventId").orEmpty()
            val initialIndex = backStackEntry.arguments?.getInt("initialIndex") ?: 0
            ImageLightboxScreen(
                container = container,
                eventId = eventId,
                initialIndex = initialIndex,
                onNavigateBack = { navController.popBackStack() },
            )
        }

        // 8. 事件簿封面墙与管理页（独立入栈页面）
        composable(AppRoutes.BOOKS_MANAGE) {
            BookWallScreen(
                container = container,
                onNavigateBack = { navController.popBackStack() },
                onSelectBookAndReturn = { navController.popBackStack() },
                onOpenBookTags = { bookId ->
                    navController.navigate(AppRoutes.bookTags(bookId))
                },
            )
        }

        // 9. 事件簿标签管理页（独立入栈页面）
        composable(
            route = AppRoutes.BOOK_TAGS_PATTERN,
            arguments = listOf(
                navArgument("bookId") { type = NavType.StringType },
            ),
        ) { backStackEntry ->
            val bookId = backStackEntry.arguments?.getString("bookId").orEmpty()
            BookTagsScreen(
                container = container,
                bookId = bookId,
                onNavigateBack = { navController.popBackStack() },
            )
        }

        // 10. 离线草稿箱（独立入栈页面）
        composable(AppRoutes.DRAFTS) {
            DraftBoxScreen(
                container = container,
                onNavigateBack = { navController.popBackStack() },
                onEditDraft = { draftId ->
                    navController.navigate(AppRoutes.composer(draftId = draftId))
                },
            )
        }

        // 11. 提醒、外观、账户与设备会话设置页（独立入栈页面）
        composable(AppRoutes.SETTINGS) {
            SettingsScreen(
                container = container,
                onNavigateBack = { navController.popBackStack() },
                onLoggedOut = {
                    navController.navigate(AppRoutes.AUTH) {
                        popUpTo(0) { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }
    }
}
