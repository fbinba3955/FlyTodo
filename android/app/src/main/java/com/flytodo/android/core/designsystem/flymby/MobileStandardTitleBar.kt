package com.flytodo.android.core.designsystem.flymby

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 复用自 Flymby Android 的标准二级页沉浸式标题栏：
 * - 状态栏安全区之下高 56dp，自带三阶渐进滚动模糊背景（延伸至状态栏背后）；
 * - 左侧 40dp 液态玻璃圆形返回按钮 + 20sp Bold 标题 + 右侧自定义操作槽。
 */
@Composable
fun MobileStandardTitleBar(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    blurState: MobileTitleBarBlurState? = null,
    blurFraction: (() -> Float)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val blurModifier = if (blurFraction != null) {
        Modifier.mobileTitleBarBlurBackdrop(
            state = blurState,
            blurFraction = blurFraction,
        )
    } else {
        Modifier
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(blurModifier)
            .statusBarsPadding()
            .height(56.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (onBack != null) {
            MobileTopBarActionButton(
                onClick = onBack,
                circleSize = 38.dp,
                touchTargetSize = 40.dp,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                    contentDescription = "返回",
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Text(
            text = title,
            modifier = Modifier
                .weight(1f)
                .padding(start = if (onBack != null) 4.dp else 0.dp),
            color = textColor,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        trailing()
    }
}
