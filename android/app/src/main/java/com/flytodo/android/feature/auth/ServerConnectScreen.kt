package com.flytodo.android.feature.auth

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.flytodo.android.AppContainer
import com.flytodo.android.core.data.ServerProbeResult
import com.flytodo.android.core.designsystem.FlyCard
import com.flytodo.android.core.designsystem.FlyTodoDimens
import com.flytodo.android.core.designsystem.FlyTodoTheme
import com.flytodo.android.core.model.ServerProfile
import kotlinx.coroutines.launch

@Composable
fun ServerConnectScreen(
    container: AppContainer,
    canNavigateBack: Boolean,
    onNavigateBack: () -> Unit,
    onProceedToAuth: () -> Unit,
    onProceedToMain: () -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val profiles by container.preferencesStore.profiles.collectAsState(initial = emptyList())
    val activeProfile by container.repository.activeProfileState.collectAsState()

    var serverUrl by remember { mutableStateOf("") }
    var alias by remember { mutableStateOf("") }
    var allowHttpFallback by remember { mutableStateOf(false) }
    var probing by remember { mutableStateOf(false) }
    var probeResult by remember { mutableStateOf<ServerProbeResult?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun runProbeAndConnect() {
        if (probing) return
        scope.launch {
            probing = true
            errorMsg = null
            probeResult = null
            val res = container.repository.probeServer(serverUrl, allowHttpFallback = allowHttpFallback)
            probing = false
            res.onSuccess { result ->
                probeResult = result
                if (result.info.initialized) {
                    val saved = container.repository.saveOrSelectServerProfile(alias, result)
                    if (saved.isLoggedIn && !container.tokenStore.getToken(saved.tokenRefKey).isNullOrBlank()) {
                        onProceedToMain()
                    } else {
                        onProceedToAuth()
                    }
                }
            }.onFailure { err ->
                errorMsg = err.message ?: "连接探测失败"
            }
        }
    }

    Scaffold(
        containerColor = colors.bgCanvas,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (canNavigateBack) {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "返回",
                            tint = colors.ink1,
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.size(12.dp))
                }
                Text(
                    text = "连接 FlyTodo 服务器",
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.ink1,
                )
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = FlyTodoDimens.pageHorizontal),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "输入您自建的 FlyTodo 服务地址（支持域名、局域网 IP、非标端口及反向代理子路径）",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.ink2,
                )
            }

            item {
                FlyCard {
                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = {
                            serverUrl = it
                            errorMsg = null
                        },
                        label = { Text("服务器地址") },
                        placeholder = { Text("如 192.168.1.100:8080 或 todo.example.com") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { runProbeAndConnect() }),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = alias,
                        onValueChange = { alias = it },
                        label = { Text("服务器别名（可选）") },
                        placeholder = { Text("如 家庭 NAS / 公司研发内网") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { allowHttpFallback = !allowHttpFallback },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = allowHttpFallback,
                            onCheckedChange = { allowHttpFallback = it },
                        )
                        Text(
                            text = "HTTPS 失败时允许尝试明文 HTTP",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.ink2,
                        )
                    }

                    if (!errorMsg.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            color = colors.redSoft,
                            shape = RoundedCornerShape(FlyTodoDimens.radiusMd),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = errorMsg!!,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.red,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }

                    val probed = probeResult
                    if (probed != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            color = if (probed.info.initialized) colors.greenSoft else colors.amberSoft,
                            shape = RoundedCornerShape(FlyTodoDimens.radiusMd),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "已识别 FlyTodo v${probed.info.version} · 延迟 ${probed.latencyMs}ms",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (probed.info.initialized) colors.green else colors.amber,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                if (!probed.info.initialized) {
                                    Text(
                                        text = "该 FlyTodo 服务尚未完成首次初始化，请先在浏览器打开 ${probed.resolvedUrl}/setup 创建首个管理员账号。",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.ink1,
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            val setupUri = Uri.parse("${probed.resolvedUrl}/setup")
                                            context.startActivity(Intent(Intent.ACTION_VIEW, setupUri))
                                        },
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.OpenInBrowser,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.size(6.dp))
                                        Text("前往浏览器完成初始化")
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = { runProbeAndConnect() },
                        enabled = !probing && serverUrl.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(FlyTodoDimens.radiusMd),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.btnBg,
                            contentColor = colors.btnInk,
                        ),
                    ) {
                        if (probing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = colors.btnInk,
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text("正在探测服务连通性…")
                        } else {
                            Text("连接并验证服务器", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            if (profiles.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "历史服务器（点击快速切换）",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.ink3,
                    )
                }

                items(profiles, key = { it.profileId }) { profile ->
                    ServerProfileRow(
                        profile = profile,
                        isActive = activeProfile?.profileId == profile.profileId,
                        onSelect = {
                            scope.launch {
                                container.repository.switchActiveProfile(profile)
                                val hasToken = profile.isLoggedIn &&
                                    !container.tokenStore.getToken(profile.tokenRefKey).isNullOrBlank()
                                if (hasToken) {
                                    onProceedToMain()
                                } else {
                                    onProceedToAuth()
                                }
                            }
                        },
                        onDelete = {
                            scope.launch { container.repository.removeProfile(profile.profileId) }
                        },
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(32.dp)) }
        }
    }
}

@Composable
private fun ServerProfileRow(
    profile: ServerProfile,
    isActive: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = FlyTodoTheme.colors
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(FlyTodoDimens.radiusCard))
            .clickable(onClick = onSelect),
        shape = RoundedCornerShape(FlyTodoDimens.radiusCard),
        color = colors.bgSurface,
        border = BorderStroke(1.dp, if (isActive) colors.accentBlueBorder else colors.line),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (isActive) colors.accentBlueSoft else colors.bgSubtle),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Dns,
                    contentDescription = null,
                    tint = if (isActive) colors.accentBlue else colors.ink3,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = profile.alias,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.ink1,
                    )
                    if (isActive) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "当前服务器",
                            tint = colors.accentBlue,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
                Text(
                    text = profile.baseUrl,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.ink3,
                )
                if (!profile.username.isNullOrBlank()) {
                    Text(
                        text = "已登录：${profile.displayName ?: profile.username} (@${profile.username})",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.green,
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "移除服务器",
                    tint = colors.ink3,
                )
            }
        }
    }
}
