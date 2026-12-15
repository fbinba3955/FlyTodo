package com.flytodo.android.feature.settings

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.flytodo.android.AppContainer
import com.flytodo.android.core.designsystem.FlyCard
import com.flytodo.android.core.designsystem.FlyTodoDimens
import com.flytodo.android.core.designsystem.FlyTodoTheme
import com.flytodo.android.core.model.ReminderSettings
import com.flytodo.android.core.model.SessionItem
import com.flytodo.android.core.model.UpdateProfileRequest
import com.flytodo.android.core.util.DateTimeUtils
import kotlinx.coroutines.launch

/**
 * 提醒、账户与设备会话设置页（独立入栈路由：settings）。
 */
@Composable
fun SettingsScreen(
    container: AppContainer,
    onNavigateBack: () -> Unit,
    onLoggedOut: () -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val activeProfile by container.repository.activeProfileState.collectAsState()
    val reminderSettings by container.preferencesStore.reminderSettings.collectAsState(initial = ReminderSettings())

    var displayName by remember(activeProfile?.displayName) { mutableStateOf(activeProfile?.displayName.orEmpty()) }
    var timezone by remember(activeProfile?.timezone) { mutableStateOf(activeProfile?.timezone ?: "Asia/Shanghai") }
    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var sessions by remember { mutableStateOf<List<SessionItem>>(emptyList()) }
    val canExactAlarm = remember { container.reminderScheduler.canScheduleExactAlarms() }

    fun loadSessions() {
        scope.launch {
            container.repository.listSessions().onSuccess { sessions = it }
        }
    }

    LaunchedEffect(Unit) {
        container.repository.fetchMe()
        loadSessions()
    }

    Scaffold(
        containerColor = colors.bgCanvas,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Surface(color = colors.bgSurface) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onNavigateBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = colors.ink1)
                        }
                        Text("提醒与账户设置", style = MaterialTheme.typography.headlineSmall, color = colors.ink1)
                    }
                    HorizontalDivider(thickness = 1.dp, color = colors.line)
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. 本地到期提醒配置
            item {
                FlyCard {
                    Text("本地到期提醒", style = MaterialTheme.typography.titleMedium, color = colors.ink1)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("开启本地待办到期通知", style = MaterialTheme.typography.bodyMedium, color = colors.ink1)
                            Text("使用系统 AlarmManager，离线亦可准时触发", style = MaterialTheme.typography.labelMedium, color = colors.ink3)
                        }
                        Switch(
                            checked = reminderSettings.enabled,
                            onCheckedChange = { enabled ->
                                scope.launch {
                                    container.preferencesStore.setReminderSettings(reminderSettings.copy(enabled = enabled))
                                    runCatching { container.repository.refreshRemindersOnly() }
                                }
                            },
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("默认提前提醒时间", style = MaterialTheme.typography.labelMedium, color = colors.ink2)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "准点", 15 to "提前 15 分", 60 to "提前 1 小时").forEach { (mins, label) ->
                            val selected = reminderSettings.defaultLeadMinutes == mins
                            Surface(
                                onClick = {
                                    scope.launch {
                                        container.preferencesStore.setReminderSettings(
                                            reminderSettings.copy(defaultLeadMinutes = mins)
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(FlyTodoDimens.radiusPill),
                                color = if (selected) colors.accentBlueSoft else colors.bgSubtle,
                                border = BorderStroke(1.dp, if (selected) colors.accentBlueBorder else colors.line),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) colors.accentBlue else colors.ink2,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !canExactAlarm) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(onClick = {
                            runCatching { context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)) }
                        }) {
                            Text("前往系统设置授予精准闹钟权限")
                        }
                    }
                }
            }

            // 2. 个人资料修改
            item {
                FlyCard {
                    Text("个人资料", style = MaterialTheme.typography.titleMedium, color = colors.ink1)
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text("显示昵称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = timezone,
                        onValueChange = { timezone = it },
                        label = { Text("时区（决定「今日待办」归属）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            scope.launch {
                                container.repository.updateProfile(
                                    UpdateProfileRequest(
                                        displayName = displayName.trim().ifBlank { null },
                                        timezone = timezone.trim().ifBlank { null },
                                    )
                                ).onSuccess {
                                    snackbarHostState.showSnackbar("个人资料已更新")
                                }.onFailure { err ->
                                    snackbarHostState.showSnackbar(err.message ?: "更新失败")
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.btnBg, contentColor = colors.btnInk),
                        shape = RoundedCornerShape(FlyTodoDimens.radiusMd),
                    ) {
                        Text("保存资料")
                    }
                }
            }

            // 3. 修改密码
            item {
                FlyCard {
                    Text("修改密码", style = MaterialTheme.typography.titleMedium, color = colors.ink1)
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = currentPassword,
                        onValueChange = { currentPassword = it },
                        label = { Text("当前密码") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newPassword,
                        onValueChange = { newPassword = it },
                        label = { Text("新密码（至少 6 位）") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            scope.launch {
                                container.repository.updateProfile(
                                    UpdateProfileRequest(
                                        currentPassword = currentPassword,
                                        newPassword = newPassword,
                                    )
                                ).onSuccess {
                                    currentPassword = ""
                                    newPassword = ""
                                    snackbarHostState.showSnackbar("密码修改成功")
                                }.onFailure { err ->
                                    snackbarHostState.showSnackbar(err.message ?: "修改失败")
                                }
                            }
                        },
                        enabled = currentPassword.isNotBlank() && newPassword.length >= 6,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.btnBg, contentColor = colors.btnInk),
                        shape = RoundedCornerShape(FlyTodoDimens.radiusMd),
                    ) {
                        Text("更新密码")
                    }
                }
            }

            // 4. 已登录设备会话管理与远程吊销
            item {
                Text(
                    text = "已登录设备会话 (${sessions.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.ink3,
                )
            }

            items(sessions, key = { it.id }) { session ->
                FlyCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Devices,
                            contentDescription = null,
                            tint = if (session.isCurrent) colors.accentBlue else colors.ink3,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = session.deviceName.ifBlank { session.deviceType },
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.ink1,
                                )
                                if (session.isCurrent) {
                                    Surface(
                                        color = colors.accentBlueSoft,
                                        shape = RoundedCornerShape(FlyTodoDimens.radiusPill),
                                    ) {
                                        Text(
                                            text = "当前设备",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.accentBlue,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "${session.deviceType} · 最近活跃 ${DateTimeUtils.formatRelative(session.lastUsedAt)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.ink3,
                            )
                        }
                        if (!session.isCurrent) {
                            TextButton(onClick = {
                                scope.launch {
                                    container.repository.revokeSession(session.id).onSuccess {
                                        sessions = sessions.filterNot { it.id == session.id }
                                        snackbarHostState.showSnackbar("已远程撤销设备会话")
                                    }.onFailure { err ->
                                        snackbarHostState.showSnackbar(err.message ?: "撤销失败")
                                    }
                                }
                            }) {
                                Text("踢下线", color = colors.red)
                            }
                        }
                    }
                }
            }

            // 5. 退出登录
            item {
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            container.repository.logout()
                            onLoggedOut()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(FlyTodoDimens.radiusMd),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.red),
                    border = BorderStroke(1.dp, colors.red.copy(alpha = 0.4f)),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("退出登录", fontWeight = FontWeight.SemiBold)
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}
