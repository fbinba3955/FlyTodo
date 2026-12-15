package com.flytodo.android

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import com.flytodo.android.core.designsystem.DarkFlyTodoColors
import com.flytodo.android.core.designsystem.FlyTodoTheme
import com.flytodo.android.core.designsystem.LightFlyTodoColors
import com.flytodo.android.core.model.ThemeMode
import com.flytodo.android.navigation.FlyTodoApp

class MainActivity : ComponentActivity() {

    private val pendingDeepLinkState = mutableStateOf<Uri?>(null)

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* 用户选择后即可，不阻断主流程 */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handOffWindowInsetsToContent()
        pendingDeepLinkState.value = intent?.data

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        val container = (application as FlyTodoApplication).container

        setContent {
            val themeMode by container.preferencesStore.themeMode.collectAsState(initial = ThemeMode.DARK)
            val isDark = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            DisposableEffect(isDark) {
                val windowBg = (if (isDark) DarkFlyTodoColors.bgCanvas else LightFlyTodoColors.bgCanvas).toArgb()
                window.setBackgroundDrawable(ColorDrawable(windowBg))
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                )
                // 与 Flymby Android 保持一致：页面全宽沉浸延伸到底部安全区，关闭系统导航栏对比遮罩
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isNavigationBarContrastEnforced = false
                }
                onDispose {}
            }

            FlyTodoTheme(themeMode = themeMode) {
                FlyTodoApp(
                    container = container,
                    pendingDeepLink = pendingDeepLinkState.value,
                    onDeepLinkConsumed = { pendingDeepLinkState.value = null },
                )
            }
        }
    }

    /** 复用自 Flymby Android：Android 15 起的平台容器可能提前应用系统栏内边距，交还给 Compose 页面实现真正沉浸式。 */
    private fun handOffWindowInsetsToContent() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
        val decor = window.decorView
        val contentHost = decor.findViewById<View>(android.R.id.content)?.parent as? View ?: return
        if (contentHost.parent === decor && contentHost.fitsSystemWindows) {
            contentHost.fitsSystemWindows = false
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.data?.let { pendingDeepLinkState.value = it }
    }
}
