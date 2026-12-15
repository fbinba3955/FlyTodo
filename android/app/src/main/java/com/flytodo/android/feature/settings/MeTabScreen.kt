package com.flytodo.android.feature.settings

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flytodo.android.AppContainer
import com.flytodo.android.core.designsystem.FlyCard
import com.flytodo.android.core.designsystem.FlyTodoDimens
import com.flytodo.android.core.designsystem.FlyTodoTheme
import com.flytodo.android.core.designsystem.flymby.mobileTitleBarBlurBackdrop
import com.flytodo.android.core.designsystem.flymby.mobileTitleBarBlurSource
import com.flytodo.android.core.designsystem.flymby.rememberMobileTitleBarBlurState
import com.flytodo.android.core.designsystem.flymby.rememberMobileTitleBarScrollFraction
import com.flytodo.android.core.model.ThemeMode
import com.flytodo.android.core.network.CoilMediaFactory
import com.flytodo.android.core.util.DateTimeUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun MeTabScreen(
    container: AppContainer,
    pendingDraftCount: Int,
    bottomContentPadding: Dp = FlyTodoDimens.bottomListClearance,
    onOpenDraftBox: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenServerConnect: () -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val titleBlurState = rememberMobileTitleBarBlurState()
    val titleBlurFraction = rememberMobileTitleBarScrollFraction(listState)
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val headerHeightDp = if (headerHeightPx > 0) with(density) { headerHeightPx.toDp() } else statusBarTop + 56.dp

    val activeProfile by container.repository.activeProfileState.collectAsState()
    val themeMode by container.preferencesStore.themeMode.collectAsState(initial = ThemeMode.DARK)
    val canExactAlarm = remember { container.reminderScheduler.canScheduleExactAlarms() }
    var cacheBytes by remember { mutableLongStateOf(0L) }

    LaunchedEffect(Unit) {
        cacheBytes = withContext(Dispatchers.IO) { CoilMediaFactory.getCacheSizeBytes(context) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgCanvas),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .mobileTitleBarBlurSource(titleBlurState),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = headerHeightDp + 6.dp,
                bottom = bottomContentPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 账户与服务器名片
            item {
                FlyCard(onClick = onOpenSettings) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        val initialChar = (activeProfile?.displayName ?: activeProfile?.username ?: "F")
                            .first().uppercaseChar().toString()
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(colors.accentBlueSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = initialChar,
                                style = MaterialTheme.typography.headlineSmall,
                                color = colors.accentBlue,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeProfile?.displayName ?: activeProfile?.username ?: "未登录",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.ink1,
                            )
                            Text(
                                text = "@${activeProfile?.username.orEmpty()} · ${activeProfile?.alias.orEmpty()}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.ink3,
                            )
                            Text(
                                text = activeProfile?.baseUrl.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.ink3,
                            )
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = colors.ink3)
                    }
                }
            }

            // 离线草稿箱与服务器切换
            item {
                FlyCard {
                    MeActionRow(
                        icon = Icons.Rounded.CloudUpload,
                        iconTint = colors.accentBlue,
                        title = "离线草稿箱",
                        subtitle = if (pendingDraftCount > 0) "有 $pendingDraftCount 条待同步草稿" else "弱网暂存与幂等续传队列",
                        badgeCount = pendingDraftCount,
                        onClick = onOpenDraftBox,
                    )
                    HorizontalDivider(thickness = 1.dp, color = colors.line, modifier = Modifier.padding(vertical = 8.dp))
                    MeActionRow(
                        icon = Icons.Rounded.Dns,
                        iconTint = colors.green,
                        title = "服务器与多账户切换",
                        subtitle = activeProfile?.alias ?: "添加或切换私有自建服务器",
                        onClick = onOpenServerConnect,
                    )
                }
            }

            // 三态外观主题切换
            item {
                FlyCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.Palette, contentDescription = null, tint = colors.accentBlue, modifier = Modifier.size(20.dp))
                        Text("外观主题", style = MaterialTheme.typography.titleMedium, color = colors.ink1)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(FlyTodoDimens.radiusMd))
                            .background(colors.bgSubtle)
                            .border(1.dp, colors.line, RoundedCornerShape(FlyTodoDimens.radiusMd))
                            .padding(3.dp),
                    ) {
                        listOf(
                            ThemeMode.LIGHT to "浅色",
                            ThemeMode.DARK to "深色",
                            ThemeMode.SYSTEM to "跟随系统",
                        ).forEach { (mode, label) ->
                            val selected = themeMode == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(FlyTodoDimens.radiusSm))
                                    .background(if (selected) colors.bgSurface else colors.bgSubtle)
                                    .clickable {
                                        scope.launch { container.preferencesStore.setThemeMode(mode) }
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) colors.ink1 else colors.ink3,
                                )
                            }
                        }
                    }
                }
            }

            // 本地提醒自检、缓存清理与高级设置
            item {
                FlyCard {
                    MeActionRow(
                        icon = Icons.Rounded.Alarm,
                        iconTint = if (canExactAlarm) colors.green else colors.amber,
                        title = "精准闹钟权限自检",
                        subtitle = if (canExactAlarm) "已授权：待办到期将准点唤醒" else "未授权：点此前往系统开启精准闹钟",
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !canExactAlarm) {
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
                                }
                            } else {
                                onOpenSettings()
                            }
                        },
                    )
                    HorizontalDivider(thickness = 1.dp, color = colors.line, modifier = Modifier.padding(vertical = 8.dp))
                    MeActionRow(
                        icon = Icons.Rounded.CleaningServices,
                        iconTint = colors.ink2,
                        title = "清理图片缓存",
                        subtitle = "当前占用 ${DateTimeUtils.formatFileSize(cacheBytes)}（绝不清理离线草稿）",
                        onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) { CoilMediaFactory.clearImageCache(context) }
                                cacheBytes = 0L
                                snackbarHostState.showSnackbar("已清理媒体缓存")
                            }
                        },
                    )
                    HorizontalDivider(thickness = 1.dp, color = colors.line, modifier = Modifier.padding(vertical = 8.dp))
                    MeActionRow(
                        icon = Icons.Rounded.Settings,
                        iconTint = colors.ink2,
                        title = "提醒、资料与设备会话设置",
                        subtitle = "昵称/密码修改、已登录多端设备管理与退出登录",
                        onClick = onOpenSettings,
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .mobileTitleBarBlurBackdrop(
                    state = titleBlurState,
                    blurFraction = titleBlurFraction,
                )
                .onSizeChanged { headerHeightPx = it.height }
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(
                text = "我的",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = colors.ink1,
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = bottomContentPadding),
        )
    }
}

@Composable
private fun MeActionRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    badgeCount: Int = 0,
    onClick: () -> Unit,
) {
    val colors = FlyTodoTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(FlyTodoDimens.radiusMd))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = colors.ink1)
            Text(subtitle, style = MaterialTheme.typography.labelMedium, color = colors.ink3)
        }
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.red)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            ) {
                Text(badgeCount.toString(), style = MaterialTheme.typography.labelSmall, color = Color.White)
            }
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = colors.ink3)
    }
}
