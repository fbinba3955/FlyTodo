package com.flytodo.android.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.flytodo.android.AppContainer
import com.flytodo.android.core.designsystem.FlyCard
import com.flytodo.android.core.designsystem.FlyTodoDimens
import com.flytodo.android.core.designsystem.FlyTodoTheme
import com.flytodo.android.core.util.DeviceInfoProvider
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(
    container: AppContainer,
    onAuthSuccess: () -> Unit,
    onSwitchServer: () -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val scope = rememberCoroutineScope()
    val activeProfile by container.repository.activeProfileState.collectAsState()

    val regMode = activeProfile?.serverCapabilities?.registrationMode ?: "invite_only"
    val allowRegister = regMode == "invite_only" || regMode == "open"

    var isRegisterTab by remember { mutableStateOf(false) }
    var username by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var inviteCode by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var submitting by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(activeProfile?.profileId) {
        container.repository.refreshSystemInfoForActiveProfile()
    }

    fun submit() {
        if (submitting) return
        scope.launch {
            submitting = true
            errorMsg = null
            val res = if (isRegisterTab && allowRegister) {
                container.repository.register(
                    username = username,
                    displayName = displayName.ifBlank { username },
                    password = password,
                    inviteCode = inviteCode,
                )
            } else {
                container.repository.login(username = username, password = password)
            }
            submitting = false
            res.onSuccess {
                onAuthSuccess()
            }.onFailure { err ->
                errorMsg = err.message ?: "认证失败"
            }
        }
    }

    Scaffold(
        containerColor = colors.bgCanvas,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = FlyTodoDimens.pageHorizontal, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "FlyTodo",
                        style = MaterialTheme.typography.displaySmall,
                        color = colors.ink1,
                    )
                    Text(
                        text = "登录到私有工作台",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.ink3,
                    )
                }
                TextButton(onClick = onSwitchServer) {
                    Icon(
                        imageVector = Icons.Rounded.Dns,
                        contentDescription = null,
                        tint = colors.accentBlue,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text("切换服务器", color = colors.accentBlue)
                }
            }

            if (activeProfile != null) {
                Surface(
                    color = colors.bgSurface,
                    shape = RoundedCornerShape(FlyTodoDimens.radiusLg),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, colors.line, RoundedCornerShape(FlyTodoDimens.radiusLg)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeProfile!!.alias,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.ink1,
                            )
                            Text(
                                text = activeProfile!!.baseUrl,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.ink3,
                            )
                        }
                        Text(
                            text = "v${activeProfile!!.serverCapabilities.version.ifBlank { "1.0" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.accentBlue,
                        )
                    }
                }
            }

            if (allowRegister) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(FlyTodoDimens.radiusMd))
                        .background(colors.bgSubtle)
                        .border(1.dp, colors.line, RoundedCornerShape(FlyTodoDimens.radiusMd))
                        .padding(3.dp),
                ) {
                    listOf(false to "登录", true to if (regMode == "invite_only") "邀请码注册" else "开放注册")
                        .forEach { (reg, label) ->
                            val selected = isRegisterTab == reg
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(FlyTodoDimens.radiusSm))
                                    .background(if (selected) colors.bgSurface else colors.bgSubtle)
                                    .clickable {
                                        isRegisterTab = reg
                                        errorMsg = null
                                    }
                                    .padding(vertical = 9.dp),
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

            FlyCard {
                OutlinedTextField(
                    value = username,
                    onValueChange = {
                        username = it
                        errorMsg = null
                    },
                    label = { Text("用户名") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (isRegisterTab && allowRegister) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text("显示昵称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        errorMsg = null
                    },
                    label = { Text("密码") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "切换密码可见",
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                if (isRegisterTab && regMode == "invite_only") {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = inviteCode,
                        onValueChange = { inviteCode = it },
                        label = { Text("邀请码") },
                        placeholder = { Text("向管理员获取的邀请码") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "登录设备标识：${DeviceInfoProvider.readableDeviceName()} (Android · 90 天长会话)",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.ink3,
                )

                if (!errorMsg.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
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

                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = { submit() },
                    enabled = !submitting && username.isNotBlank() && password.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(FlyTodoDimens.radiusMd),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.btnBg,
                        contentColor = colors.btnInk,
                    ),
                ) {
                    if (submitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = colors.btnInk,
                        )
                    } else {
                        Text(
                            text = if (isRegisterTab && allowRegister) "注册并登录" else "登录",
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}
