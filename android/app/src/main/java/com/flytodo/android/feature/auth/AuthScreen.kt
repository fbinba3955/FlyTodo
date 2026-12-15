package com.flytodo.android.feature.auth

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flytodo.android.AppContainer
import com.flytodo.android.core.designsystem.FlyTodoTheme
import com.flytodo.android.core.designsystem.flymby.MobileGlassButton
import com.flytodo.android.core.designsystem.flymby.MobileGlassButtonDefaults
import com.flytodo.android.core.designsystem.flymby.MobileGlassButtonVariant
import com.flytodo.android.core.designsystem.flymby.MobileLiquidGlassDefaults
import com.flytodo.android.core.designsystem.flymby.mobileLiquidGlassSurface
import com.flytodo.android.core.model.ServerProfile
import com.flytodo.android.core.util.DeviceInfoProvider
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(
    container: AppContainer,
    onAuthSuccess: () -> Unit,
    onSwitchServer: () -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val focusManager = LocalFocusManager.current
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
        if (submitting || username.isBlank() || password.isBlank()) return
        focusManager.clearFocus()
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

    AmbientAuthCanvas {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "FLYTODO",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp,
                    color = colors.ink3,
                )

                MobileGlassButton(
                    onClick = onSwitchServer,
                    variant = MobileGlassButtonVariant.Normal,
                    minHeight = 36.dp,
                    contentPadding = MobileGlassButtonDefaults.CompactContentPadding,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Dns,
                        contentDescription = null,
                        tint = colors.accentBlue,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = "切换环境",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.ink1,
                    )
                    Spacer(modifier = Modifier.size(3.dp))
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = null,
                        tint = colors.ink3,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AuthBrandBadge(icon = Icons.Rounded.Bolt)

                AnimatedContent(
                    targetState = isRegisterTab && allowRegister,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                    label = "authHeroTitle",
                ) { registering ->
                    Text(
                        text = if (registering) "创建工作台账号" else "欢迎回到 FlyTodo",
                        fontSize = 24.sp,
                        lineHeight = 31.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.3).sp,
                        color = colors.ink1,
                    )
                }

                val profile = activeProfile
                if (profile != null) {
                    ActiveServerStatusPill(
                        profile = profile,
                        onClick = onSwitchServer,
                    )
                }
            }

            AuthGlassCard {
                if (allowRegister) {
                    AuthModeSegmentedControl(
                        isRegisterSelected = isRegisterTab,
                        registerLabel = if (regMode == "invite_only") "邀请码注册" else "开放注册",
                        onSelect = { registering ->
                            if (isRegisterTab != registering) {
                                isRegisterTab = registering
                                errorMsg = null
                            }
                        },
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                }

                GlassFormField(
                    value = username,
                    onValueChange = {
                        username = it
                        errorMsg = null
                    },
                    label = "用户名",
                    placeholder = "输入你的账号名",
                    leadingIcon = Icons.Rounded.Person,
                    showClearButton = true,
                    isError = !errorMsg.isNullOrBlank(),
                    keyboardOptions = KeyboardOptions(
                        imeAction = ImeAction.Next,
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) },
                    ),
                )

                AnimatedVisibility(
                    visible = isRegisterTab && allowRegister,
                    enter = fadeIn(tween(180)) + expandVertically(tween(200)),
                    exit = fadeOut(tween(140)) + shrinkVertically(tween(180)),
                ) {
                    Column {
                        Spacer(modifier = Modifier.height(14.dp))
                        GlassFormField(
                            value = displayName,
                            onValueChange = { displayName = it },
                            label = "显示昵称",
                            placeholder = "在工作台展示的名字（可选）",
                            leadingIcon = Icons.Rounded.Badge,
                            showClearButton = true,
                            keyboardOptions = KeyboardOptions(
                                imeAction = ImeAction.Next,
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                            ),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                val needsInviteCode = isRegisterTab && allowRegister && regMode == "invite_only"
                GlassFormField(
                    value = password,
                    onValueChange = {
                        password = it
                        errorMsg = null
                    },
                    label = "密码",
                    placeholder = if (isRegisterTab && allowRegister) "设置登录密码" else "输入登录密码",
                    leadingIcon = Icons.Rounded.Lock,
                    isPassword = true,
                    passwordVisible = showPassword,
                    onTogglePasswordVisibility = { showPassword = !showPassword },
                    isError = !errorMsg.isNullOrBlank(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = if (needsInviteCode) ImeAction.Next else ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) },
                        onDone = { submit() },
                    ),
                )

                AnimatedVisibility(
                    visible = needsInviteCode,
                    enter = fadeIn(tween(180)) + expandVertically(tween(200)),
                    exit = fadeOut(tween(140)) + shrinkVertically(tween(180)),
                ) {
                    Column {
                        Spacer(modifier = Modifier.height(14.dp))
                        GlassFormField(
                            value = inviteCode,
                            onValueChange = {
                                inviteCode = it
                                errorMsg = null
                            },
                            label = "邀请码",
                            placeholder = "向管理员获取的邀请码",
                            leadingIcon = Icons.Rounded.VpnKey,
                            showClearButton = true,
                            keyboardOptions = KeyboardOptions(
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { submit() },
                            ),
                        )
                    }
                }

                AnimatedVisibility(
                    visible = !errorMsg.isNullOrBlank(),
                    enter = fadeIn(tween(180)) + expandVertically(tween(200)),
                    exit = fadeOut(tween(140)) + shrinkVertically(tween(180)),
                ) {
                    Column {
                        Spacer(modifier = Modifier.height(14.dp))
                        AuthErrorBanner(message = errorMsg.orEmpty())
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                MobileGlassButton(
                    onClick = { submit() },
                    enabled = !submitting && username.isNotBlank() && password.isNotBlank(),
                    variant = MobileGlassButtonVariant.Primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                ) {
                    if (submitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.White,
                        )
                        Spacer(modifier = Modifier.size(9.dp))
                        Text(
                            text = if (isRegisterTab && allowRegister) "正在创建账号…" else "正在验证身份…",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    } else {
                        Text(
                            text = if (isRegisterTab && allowRegister) "注册并登录" else "登录工作台",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Devices,
                    contentDescription = null,
                    tint = colors.ink3.copy(alpha = 0.8f),
                    modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text(
                    text = "${DeviceInfoProvider.readableDeviceName()} · Android 90 天长会话",
                    fontSize = 12.sp,
                    color = colors.ink3,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ActiveServerStatusPill(
    profile: ServerProfile,
    onClick: () -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val pillShape = RoundedCornerShape(50)
    val hostText = remember(profile.baseUrl) {
        profile.baseUrl
            .removePrefix("https://")
            .removePrefix("http://")
            .trimEnd('/')
    }
    val versionText = "v${profile.serverCapabilities.version.ifBlank { "1.0" }}"

    Row(
        modifier = Modifier
            .mobileLiquidGlassSurface(
                shape = pillShape,
                palette = if (colors.isDark) {
                    MobileLiquidGlassDefaults.neutralDark().copy(
                        fillColor = Color(0xCC161B26),
                        rimBaseColor = Color(0x1EFFFFFF),
                        rimTopLeftColor = Color(0x52FFFFFF),
                        rimBottomRightColor = Color(0x28FFFFFF),
                    )
                } else {
                    MobileLiquidGlassDefaults.neutralLight().copy(
                        fillColor = Color(0xF0FFFFFF),
                        rimBaseColor = Color(0x140F172A),
                    )
                },
            )
            .clip(pillShape)
            .clickable(onClick = onClick)
            .padding(start = 11.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(colors.green.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(6.5.dp)
                    .clip(CircleShape)
                    .background(colors.green),
            )
        }

        Text(
            text = profile.alias,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.ink1,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Text(
            text = "·",
            fontSize = 12.sp,
            color = colors.ink3,
        )

        Text(
            text = hostText,
            fontSize = 12.sp,
            color = colors.ink3,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )

        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(colors.accentBlueSoft)
                .padding(horizontal = 7.dp, vertical = 2.dp),
        ) {
            Text(
                text = versionText,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                color = colors.accentBlue,
            )
        }
    }
}

@Composable
private fun AuthModeSegmentedControl(
    isRegisterSelected: Boolean,
    registerLabel: String,
    onSelect: (Boolean) -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val trackShape = RoundedCornerShape(50)
    val trackBg = if (colors.isDark) Color(0xFF1A1F2B) else Color(0xFFECEFF4)
    val trackBorder = if (colors.isDark) Color(0x1AFFFFFF) else Color(0x100F172A)
    val pillBg = if (colors.isDark) Color(0xFF283144) else Color(0xFFFFFFFF)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(trackShape)
            .background(trackBg)
            .border(1.dp, trackBorder, trackShape)
            .padding(4.dp),
    ) {
        val segmentWidth = maxWidth / 2
        val indicatorOffset by animateDpAsState(
            targetValue = if (isRegisterSelected) segmentWidth else 0.dp,
            animationSpec = spring(
                stiffness = Spring.StiffnessMediumLow,
                dampingRatio = 0.84f,
            ),
            label = "segmentedIndicatorOffset",
        )

        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .then(
                    if (!colors.isDark) {
                        Modifier.shadow(
                            elevation = 3.dp,
                            shape = trackShape,
                            ambientColor = Color(0x140F172A),
                            spotColor = Color(0x1A0F172A),
                        )
                    } else {
                        Modifier
                    },
                )
                .clip(trackShape)
                .background(pillBg)
                .then(
                    if (colors.isDark) {
                        Modifier.border(0.8.dp, Color(0x28FFFFFF), trackShape)
                    } else {
                        Modifier
                    },
                ),
        )

        Row(modifier = Modifier.fillMaxSize()) {
            listOf(false to "登录", true to registerLabel).forEach { (isReg, label) ->
                val selected = isRegisterSelected == isReg
                val textColor by animateColorAsState(
                    targetValue = if (selected) colors.ink1 else colors.ink3,
                    animationSpec = tween(160),
                    label = "segmentTextColor",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(trackShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onSelect(isReg) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        fontSize = 13.5.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
