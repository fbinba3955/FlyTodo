package com.flytodo.android.feature.events

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil3.compose.SubcomposeAsyncImage
import com.flytodo.android.AppContainer
import com.flytodo.android.core.media.ImageCompressor
import com.flytodo.android.core.model.EventImageItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File

/**
 * 高清原图双指缩放查看器（独立入栈路由：image_viewer/{eventId}/{initialIndex}）：
 * - 左右滑动切换（HorizontalPager）
 * - 双指捏合缩放与拖拽查看细节
 * - 一键保存高清原图至系统相册（MediaStore）或系统外部分享
 */
@Composable
fun ImageLightboxScreen(
    container: AppContainer,
    eventId: String,
    initialIndex: Int,
    onNavigateBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var images by remember { mutableStateOf<List<EventImageItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(eventId) {
        val cached = container.repository.getCachedEvent(eventId)
        if (cached != null && cached.images.isNotEmpty()) {
            images = cached.images
            loading = false
        }
        container.repository.getEventDetail(eventId).onSuccess { ev ->
            images = ev.images
        }
        loading = false
    }

    suspend fun downloadOriginalBytes(img: EventImageItem): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val url = container.repository.resolveMediaUrl(img.originalUrl.ifBlank { img.thumbUrl })
            val req = Request.Builder().url(url).build()
            container.mediaOkHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("下载失败 (${resp.code})")
                resp.body?.bytes() ?: error("响应体为空")
            }
        }
    }

    Scaffold(
        containerColor = Color.Black,
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        if (loading && images.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = Color.White)
            }
        } else if (images.isNotEmpty()) {
            val safeInitial = initialIndex.coerceIn(0, images.lastIndex)
            val pagerState = rememberPagerState(initialPage = safeInitial, pageCount = { images.size })

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    val img = images[page]
                    val originalUrl = container.repository.resolveMediaUrl(img.originalUrl.ifBlank { img.thumbUrl })
                    ZoomableImagePage(
                        imageUrl = originalUrl,
                        contentDescription = img.originalFilename,
                    )
                }

                // 顶部透明操作栏
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(Color(0x66000000))
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = Color.White)
                    }
                    Text(
                        text = "${pagerState.currentPage + 1} / ${images.size}",
                        color = Color.White,
                    )
                    Row {
                        IconButton(onClick = {
                            val currentImg = images[pagerState.currentPage]
                            scope.launch {
                                downloadOriginalBytes(currentImg).onSuccess { bytes ->
                                    val name = currentImg.originalFilename.ifBlank { "flytodo_${System.currentTimeMillis()}.jpg" }
                                    ImageCompressor.saveBytesToGallery(
                                        context = context,
                                        bytes = bytes,
                                        displayName = name,
                                        mimeType = currentImg.mimeType.ifBlank { "image/jpeg" },
                                    ).onSuccess {
                                        snackbarHostState.showSnackbar("已保存原图到系统相册 Pictures/FlyTodo")
                                    }.onFailure { err ->
                                        snackbarHostState.showSnackbar(err.message ?: "保存失败")
                                    }
                                }.onFailure { err ->
                                    snackbarHostState.showSnackbar(err.message ?: "下载原图失败")
                                }
                            }
                        }) {
                            Icon(Icons.Rounded.Download, contentDescription = "保存到相册", tint = Color.White)
                        }
                        IconButton(onClick = {
                            val currentImg = images[pagerState.currentPage]
                            scope.launch {
                                downloadOriginalBytes(currentImg).onSuccess { bytes ->
                                    val shareDir = File(context.cacheDir, "shared_media").apply { mkdirs() }
                                    val file = File(shareDir, currentImg.originalFilename.ifBlank { "share.jpg" })
                                    withContext(Dispatchers.IO) { file.writeBytes(bytes) }
                                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = currentImg.mimeType.ifBlank { "image/*" }
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "分享原图"))
                                }.onFailure { err ->
                                    snackbarHostState.showSnackbar(err.message ?: "转发失败")
                                }
                            }
                        }) {
                            Icon(Icons.Rounded.Share, contentDescription = "转发原图", tint = Color.White)
                        }
                    }
                }

                // 底部图片文件名提示
                val currentImg = images[pagerState.currentPage]
                if (currentImg.originalFilename.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .background(Color(0x66000000))
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = "${currentImg.originalFilename} (${currentImg.width}×${currentImg.height})",
                            color = Color(0xDDFFFFFF),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomableImagePage(
    imageUrl: String,
    contentDescription: String,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val nextScale = (scale * zoom).coerceIn(1f, 4f)
                    scale = nextScale
                    offset = if (nextScale > 1f) {
                        Offset(offset.x + pan.x, offset.y + pan.y)
                    } else {
                        Offset.Zero
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        SubcomposeAsyncImage(
            model = imageUrl,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            loading = {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White)
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y,
                ),
        )
    }
}
