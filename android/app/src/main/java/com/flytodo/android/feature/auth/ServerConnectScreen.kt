package com.flytodo.android.feature.auth

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flytodo.android.AppContainer
import com.flytodo.android.core.data.ServerProbeResult
import com.flytodo.android.core.designsystem.FlyTodoTheme
import com.flytodo.android.core.designsystem.flymby.MobileGlassButton
import com.flytodo.android.core.designsystem.flymby.MobileGlassButtonDefaults
import com.flytodo.android.core.designsystem.flymby.MobileGlassButtonVariant
import com.flytodo.android.core.designsystem.flymby.MobileLiquidGlassDefaults
import com.flytodo.android.core.designsystem.flymby.MobileLiquidGlassPalette
import com.flytodo.android.core.designsystem.flymby.MobileStandardTitleBar
import com.flytodo.android.core.designsystem.flymby.mobileLiquidGlassSurface
import com.flytodo.android.core.designsystem.flymby.mobileTitleBarBlurSource
import com.flytodo.android.core.designsystem.flymby.rememberMobileTitleBarBlurState
import com.flytodo.android.core.designsystem.flymby.rememberMobileTitleBarScrollFraction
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
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val profiles by container.preferencesStore.profiles.collectAsState(initial = emptyList())
    val activeProfile by container.repository.activeProfileState.collectAsState()

    val listState = rememberLazyListState()
    val titleBlurState = rememberMobileTitleBarBlurState()
    val titleBlurFraction = rememberMobileTitleBarScrollFraction(listState)
    val showCompactBarTitle by remember {
        derivedStateOf { titleBlurFraction() > 0.55f }
    }
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    var serverUrl by remember { mutableStateOf("") }
    var alias by remember { mutableStateOf("") }
    var allowHttpFallback by remember { mutableStateOf(false) }
    var probing by remember { mutableStateOf(false) }
    var probeResult by remember { mutableStateOf<ServerProbeResult?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun runProbeAndConnect() {
        if (probing || serverUrl.isBlank()) return
        focusManager.clearFocus()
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

    AmbientAuthCanvas {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .mobileTitleBarBlurSource(titleBlurState)
                .imePadding(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = statusBarTop + if (canNavigateBack) 68.dp else 36.dp,
                bottom = navBarBottom + 36.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "hero") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AuthBrandBadge(icon = Icons.Rounded.CloudDone)
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = "连接私有工作台",
                            fontSize = 24.sp,
                            lineHeight = 31.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.3).sp,
                            color = colors.ink1,
                        )
                        Text(
                            text = "填写自建 FlyTodo 服务地址，支持局域网、HTTPS 与反向代理",
                            fontSize = 13.5.sp,
                            lineHeight = 20.sp,
                            color = colors.ink3,
                        )
                    }
                }
            }

            item(key = "connect_form") {
                AuthGlassCard {
                    GlassFormField(
                        value = serverUrl,
                        onValueChange = {
                            serverUrl = it
                            errorMsg = null
                        },
                        label = "服务器地址",
                        placeholder = "192.168.1.100:8080 或 todo.example.com",
                        leadingIcon = Icons.Rounded.Public,
                        showClearButton = true,
                        isError = !errorMsg.isNullOrBlank(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Next,
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = { focusManager.moveFocus(FocusDirection.Down) },
                        ),
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    GlassFormField(
                        value = alias,
                        onValueChange = { alias = it },
                        label = "环境别名（可选）",
                        placeholder = "如 家庭 NAS / 公司研发内网",
                        leadingIcon = Icons.Rounded.Label,
                        showClearButton = true,
                        keyboardOptions = KeyboardOptions(
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { runProbeAndConnect() },
                        ),
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    HttpFallbackSettingRow(
                        checked = allowHttpFallback,
                        onCheckedChange = { allowHttpFallback = it },
                    )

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

                    val probed = probeResult
                    AnimatedVisibility(
                        visible = probed != null,
                        enter = fadeIn(tween(200)) + expandVertically(tween(220)),
                        exit = fadeOut(tween(150)) + shrinkVertically(tween(180)),
                    ) {
                        if (probed != null) {
                            Column {
                                Spacer(modifier = Modifier.height(14.dp))
                                ProbeResultBanner(
                                    probed = probed,
                                    onOpenSetup = {
                                        val setupUri = Uri.parse("${probed.resolvedUrl}/setup")
                                        context.startActivity(Intent(Intent.ACTION_VIEW, setupUri))
                                    },
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    MobileGlassButton(
                        onClick = { runProbeAndConnect() },
                        enabled = !probing && serverUrl.isNotBlank(),
                        variant = MobileGlassButtonVariant.Primary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                    ) {
                        if (probing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color.White,
                            )
                            Spacer(modifier = Modifier.size(9.dp))
                            Text(
                                text = "正在探测服务连通性…",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        } else {
                            Text(
                                text = "连接并验证服务器",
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
            }

            if (profiles.isNotEmpty()) {
                item(key = "saved_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, start = 2.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "已保存的环境",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.ink2,
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (colors.isDark) Color(0x18FFFFFF) else Color(0x120F172A),
                                )
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = "${profiles.size}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = FontFamily.Monospace,
                                color = colors.ink3,
                            )
                        }
                    }
                }

                items(profiles, key = { it.profileId }) { profile ->
                    ServerProfileCard(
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
        }

        MobileStandardTitleBar(
            title = if (showCompactBarTitle) "连接私有工作台" else "",
            onBack = if (canNavigateBack) onNavigateBack else null,
            textColor = colors.ink1,
            blurState = titleBlurState,
            blurFraction = titleBlurFraction,
            modifier = Modifier.align(Alignment.TopStart),
        )
    }
}

@Composable
private fun HttpFallbackSettingRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val rowBg = if (colors.isDark) Color(0xFF1A1F2B) else Color(0xFFF3F5F9)
    val rowBorder = if (colors.isDark) Color(0x16FFFFFF) else Color(0x0E0F172A)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(rowBg)
            .border(1.dp, rowBorder, RoundedCornerShape(15.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "HTTPS 失败时尝试明文 HTTP",
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                color = colors.ink1,
            )
            Text(
                text = "适合无 TLS 证书的局域网或家庭 NAS 环境",
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                color = colors.ink3,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.scale(0.84f),
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Color(0xFF0A59F7),
                checkedBorderColor = Color.Transparent,
                uncheckedThumbColor = if (colors.isDark) Color(0xFFD1D5DB) else Color.White,
                uncheckedTrackColor = if (colors.isDark) Color(0xFF2B3242) else Color(0xFFD5DCE6),
                uncheckedBorderColor = Color.Transparent,
            ),
        )
    }
}

@Composable
private fun ProbeResultBanner(
    probed: ServerProbeResult,
    onOpenSetup: () -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val accent = if (probed.info.initialized) colors.green else colors.amber
    val bg = if (probed.info.initialized) colors.greenSoft else colors.amberSoft

    Surface(
        color = bg,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accent),
                )
                Text(
                    text = "已识别 FlyTodo v${probed.info.version}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "${probed.latencyMs}ms",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                        color = accent,
                    )
                }
            }
            if (!probed.info.initialized) {
                Text(
                    text = "该 FlyTodo 服务尚未完成首次初始化，请先在浏览器打开 ${probed.resolvedUrl}/setup 创建首个管理员账号。",
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = colors.ink1,
                )
                MobileGlassButton(
                    onClick = onOpenSetup,
                    variant = MobileGlassButtonVariant.Normal,
                    minHeight = 38.dp,
                    contentPadding = MobileGlassButtonDefaults.CompactContentPadding,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInBrowser,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("前往浏览器完成初始化", fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun ServerProfileCard(
    profile: ServerProfile,
    isActive: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val cardShape = RoundedCornerShape(20.dp)
    val cardFill = when {
        colors.isDark && isActive -> Color(0xE6171E2E)
        colors.isDark -> Color(0xCC141822)
        isActive -> Color(0xFFF6F9FF)
        else -> Color(0xF5FFFFFF)
    }
    val cardBorder = when {
        isActive -> colors.accentBlueBorder
        colors.isDark -> Color(0x1EFFFFFF)
        else -> Color(0x140F172A)
    }
    val statusDotColor = when {
        profile.isLoggedIn -> colors.green
        isActive -> colors.accentBlue
        else -> colors.ink3
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (!colors.isDark) {
                    Modifier.shadow(
                        elevation = if (isActive) 8.dp else 4.dp,
                        shape = cardShape,
                        ambientColor = Color(0x100A59F7),
                        spotColor = Color(0x120F172A),
                    )
                } else {
                    Modifier
                },
            )
            .clip(cardShape)
            .background(cardFill)
            .border(1.dp, cardBorder, cardShape)
            .clickable(onClick = onSelect)
            .padding(horizontal = 14.dp, vertical = 13.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier.size(42.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (isActive) {
                                colors.accentBlueSoft
                            } else if (colors.isDark) {
                                Color(0xFF1D2330)
                            } else {
                                Color(0xFFF1F4F9)
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Dns,
                        contentDescription = null,
                        tint = if (isActive) colors.accentBlue else colors.ink2,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(11.dp)
                        .clip(CircleShape)
                        .background(cardFill)
                        .padding(2.dp)
                        .clip(CircleShape)
                        .background(statusDotColor),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Text(
                        text = profile.alias,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.ink1,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isActive) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.accentBlueSoft)
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "当前服务器",
                                tint = colors.accentBlue,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = "当前",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.accentBlue,
                            )
                        }
                    }
                }
                Text(
                    text = profile.baseUrl,
                    fontSize = 12.5.sp,
                    color = colors.ink3,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!profile.username.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(top = 2.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(colors.green),
                        )
                        Text(
                            text = "${profile.displayName ?: profile.username} (@${profile.username})",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.green,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (colors.isDark) Color(0x16FFFFFF) else Color(0x0D0F172A))
                    .border(
                        width = 0.8.dp,
                        color = if (colors.isDark) Color(0x20FFFFFF) else Color(0x140F172A),
                        shape = CircleShape,
                    )
                    .clickable(onClick = onDelete),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "移除服务器",
                    tint = colors.ink3,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
    }
}

/* -------------------------------------------------------------------------- */
/* Shared Flagship Onboarding & Auth Visual Primitives (package-internal)     */
/* -------------------------------------------------------------------------- */

@Composable
internal fun AmbientAuthCanvas(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val primaryGlowAlpha = if (colors.isDark) 0.17f else 0.085f
    val secondaryGlowAlpha = if (colors.isDark) 0.09f else 0.045f

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bgCanvas)
            .drawBehind {
                val w = size.width
                val h = size.height
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to Color(0xFF0A59F7).copy(alpha = primaryGlowAlpha),
                        0.55f to Color(0xFF2563EB).copy(alpha = primaryGlowAlpha * 0.36f),
                        1.0f to Color.Transparent,
                        center = Offset(w * 0.50f, h * 0.06f),
                        radius = w * 0.92f,
                    ),
                    radius = w * 0.92f,
                    center = Offset(w * 0.50f, h * 0.06f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to Color(0xFF38BDF8).copy(alpha = secondaryGlowAlpha),
                        0.5f to Color(0xFF6366F1).copy(alpha = secondaryGlowAlpha * 0.45f),
                        1.0f to Color.Transparent,
                        center = Offset(w * 0.92f, h * 0.24f),
                        radius = w * 0.72f,
                    ),
                    radius = w * 0.72f,
                    center = Offset(w * 0.92f, h * 0.24f),
                )
            },
        content = content,
    )
}

@Composable
internal fun AuthBrandBadge(
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    val colors = FlyTodoTheme.colors
    val shape = RoundedCornerShape(18.dp)
    val haloAlpha = if (colors.isDark) 0.28f else 0.18f

    Box(
        modifier = modifier
            .size(56.dp)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to Color(0xFF0A59F7).copy(alpha = haloAlpha),
                        0.65f to Color(0xFF3B82F6).copy(alpha = haloAlpha * 0.35f),
                        1.0f to Color.Transparent,
                        center = center,
                        radius = size.maxDimension * 1.08f,
                    ),
                    radius = size.maxDimension * 1.08f,
                    center = center,
                )
            }
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF0A59F7),
                        Color(0xFF2F74FF),
                        Color(0xFF3B82F6),
                    ),
                    start = Offset.Zero,
                    end = Offset(140f, 160f),
                ),
            )
            .mobileLiquidGlassSurface(
                shape = shape,
                palette = MobileLiquidGlassDefaults.chromeOverlay(darkTheme = colors.isDark).copy(
                    rimTopLeftColor = Color(0xCCFFFFFF),
                    rimBottomRightColor = Color(0x66FFFFFF),
                    topSheenColor = Color(0x29FFFFFF),
                    borderWidth = 1.dp,
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(28.dp),
        )
    }
}

@Composable
internal fun AuthGlassCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val shape = RoundedCornerShape(24.dp)

    val cardPalette = remember(colors.isDark) {
        if (colors.isDark) {
            MobileLiquidGlassPalette(
                fillColor = Color(0xD9141822),
                topSheenColor = Color(0x0DFFFFFF),
                bottomSheenColor = Color(0x05FFFFFF),
                rimBaseColor = Color(0x1EFFFFFF),
                rimTopLeftColor = Color(0x54FFFFFF),
                rimBottomRightColor = Color(0x28FFFFFF),
                innerGlowColor = Color(0x10FFFFFF),
                shadowColor = Color(0x45000000),
                borderWidth = 0.95.dp,
            )
        } else {
            MobileLiquidGlassPalette(
                fillColor = Color(0xF5FFFFFF),
                topSheenColor = Color(0x33FFFFFF),
                bottomSheenColor = Color.Transparent,
                rimBaseColor = Color(0x140F172A),
                rimTopLeftColor = Color(0xFFFFFFFF),
                rimBottomRightColor = Color(0x88FFFFFF),
                innerGlowColor = Color(0x18FFFFFF),
                shadowColor = Color(0x100F172A),
                borderWidth = 0.9.dp,
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (!colors.isDark) {
                    Modifier.shadow(
                        elevation = 16.dp,
                        shape = shape,
                        ambientColor = Color(0x140A59F7),
                        spotColor = Color(0x160F172A),
                    )
                } else {
                    Modifier
                },
            )
            .mobileLiquidGlassSurface(shape = shape, palette = cardPalette)
            .clip(shape)
            .padding(20.dp),
        content = content,
    )
}

@Composable
internal fun GlassFormField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    leadingIcon: ImageVector,
    modifier: Modifier = Modifier,
    isPassword: Boolean = false,
    passwordVisible: Boolean = false,
    onTogglePasswordVisibility: (() -> Unit)? = null,
    showClearButton: Boolean = false,
    isError: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val colors = FlyTodoTheme.colors
    var isFocused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    val borderColor by animateColorAsState(
        targetValue = when {
            isError && !isFocused -> colors.red.copy(alpha = 0.72f)
            isFocused -> colors.accentBlue
            colors.isDark -> Color(0xFF282F3E)
            else -> Color(0xFFE4E8F0)
        },
        animationSpec = tween(180),
        label = "fieldBorderColor",
    )
    val containerColor by animateColorAsState(
        targetValue = when {
            isFocused && colors.isDark -> Color(0xFF1F2533)
            colors.isDark -> Color(0xFF1B202C)
            isFocused -> Color(0xFFFFFFFF)
            else -> Color(0xFFF2F4F8)
        },
        animationSpec = tween(180),
        label = "fieldContainerColor",
    )
    val iconTint by animateColorAsState(
        targetValue = when {
            isError && !isFocused -> colors.red
            isFocused -> colors.accentBlue
            else -> colors.ink3
        },
        animationSpec = tween(180),
        label = "fieldIconTint",
    )
    val labelTint by animateColorAsState(
        targetValue = if (isFocused) colors.accentBlue else colors.ink2,
        animationSpec = tween(180),
        label = "fieldLabelTint",
    )

    val fieldShape = RoundedCornerShape(16.dp)
    val visualTransformation = if (isPassword && !passwordVisible) {
        PasswordVisualTransformation()
    } else {
        VisualTransformation.None
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            color = labelTint,
            modifier = Modifier.padding(start = 2.dp),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clip(fieldShape)
                .background(containerColor)
                .border(
                    width = if (isFocused) 1.35.dp else 1.dp,
                    color = borderColor,
                    shape = fieldShape,
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { focusRequester.requestFocus() }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(19.dp),
            )

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        fontSize = 14.5.sp,
                        color = colors.ink3.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Normal,
                        color = colors.ink1,
                    ),
                    cursorBrush = SolidColor(colors.accentBlue),
                    visualTransformation = visualTransformation,
                    keyboardOptions = keyboardOptions,
                    keyboardActions = keyboardActions,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onFocusChanged { isFocused = it.isFocused },
                )
            }

            if (showClearButton && value.isNotEmpty() && !isPassword) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(if (colors.isDark) Color(0x26FFFFFF) else Color(0x180F172A))
                        .clickable { onValueChange("") },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "清空",
                        tint = colors.ink2,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }

            if (isPassword && onTogglePasswordVisibility != null) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onTogglePasswordVisibility),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (passwordVisible) {
                            Icons.Rounded.VisibilityOff
                        } else {
                            Icons.Rounded.Visibility
                        },
                        contentDescription = if (passwordVisible) "隐藏密码" else "显示密码",
                        tint = if (passwordVisible) colors.accentBlue else colors.ink3,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun AuthErrorBanner(
    message: String,
    modifier: Modifier = Modifier,
) {
    val colors = FlyTodoTheme.colors
    Surface(
        color = colors.redSoft,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, colors.red.copy(alpha = 0.25f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = colors.red,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = colors.red,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
