package com.impactflowlabs.cardkeeper.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.home_close_image_viewer
import kards.shared.generated.resources.home_image_of
import kards.shared.generated.resources.home_next_image
import kards.shared.generated.resources.home_page_counter
import kards.shared.generated.resources.home_previous_image
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
fun FullScreenImageViewer(
    images: List<String>,
    initialImage: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val filteredImages = images.mapNotNull { it.takeIf { path -> path.isNotBlank() } }.distinct()
    if (filteredImages.isEmpty()) return

    val initialPage = initialImage?.let { filteredImages.indexOf(it) }?.takeIf { it >= 0 } ?: 0
    val pagerState = rememberPagerState(initialPage = initialPage) { filteredImages.size }
    val coroutineScope = rememberCoroutineScope()
    val platformContext = LocalPlatformContext.current

    // Zoom and pan state per image or global across viewer session
    var scale by remember(pagerState.currentPage) { mutableFloatStateOf(1f) }
    var offsetX by remember(pagerState.currentPage) { mutableFloatStateOf(0f) }
    var offsetY by remember(pagerState.currentPage) { mutableFloatStateOf(0f) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = scale <= 1.05f,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 5f)
                            if (scale <= 1f) {
                                offsetX = 0f
                                offsetY = 0f
                            } else {
                                offsetX += pan.x
                                offsetY += pan.y
                            }
                        }
                    }
            ) { page ->
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(platformContext)
                            .data(filteredImages[page])
                            .crossfade(true)
                            .build(),
                        contentDescription = stringResource(
                            Res.string.home_image_of,
                            page + 1,
                            filteredImages.size
                        ),
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offsetX,
                                translationY = offsetY
                            )
                            .clickable(enabled = scale <= 1f) { onDismiss() },
                        contentScale = ContentScale.Fit
                    )
                }
            }

            // Top bar controls: Zoom In / Zoom Out and Close
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        scale = (scale + 0.5f).coerceIn(1f, 5f)
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ZoomIn,
                        contentDescription = "Zoom In",
                        tint = Color.White
                    )
                }
                IconButton(
                    onClick = {
                        scale = (scale - 0.5f).coerceIn(1f, 5f)
                        if (scale <= 1f) {
                            offsetX = 0f
                            offsetY = 0f
                        }
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ZoomOut,
                        contentDescription = "Zoom Out",
                        tint = Color.White
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(Res.string.home_close_image_viewer),
                        tint = Color.White
                    )
                }
            }

            if (filteredImages.size > 1) {
                val previousPage = adjacentImagePage(pagerState.currentPage, filteredImages.size, -1)
                val nextPage = adjacentImagePage(pagerState.currentPage, filteredImages.size, 1)

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 24.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            previousPage?.let { page ->
                                coroutineScope.launch { pagerState.animateScrollToPage(page) }
                            }
                        },
                        enabled = previousPage != null,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = stringResource(Res.string.home_previous_image),
                            tint = if (previousPage != null) Color.White else Color.White.copy(alpha = 0.38f)
                        )
                    }

                    Text(
                        text = stringResource(
                            Res.string.home_page_counter,
                            pagerState.currentPage + 1,
                            filteredImages.size
                        ),
                        color = Color.White
                    )

                    IconButton(
                        onClick = {
                            nextPage?.let { page ->
                                coroutineScope.launch { pagerState.animateScrollToPage(page) }
                            }
                        },
                        enabled = nextPage != null,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = stringResource(Res.string.home_next_image),
                            tint = if (nextPage != null) Color.White else Color.White.copy(alpha = 0.38f)
                        )
                    }
                }
            }
        }
    }
}

internal fun adjacentImagePage(currentPage: Int, pageCount: Int, direction: Int): Int? {
    if (pageCount <= 1 || currentPage !in 0 until pageCount || direction !in -1..1 || direction == 0) {
        return null
    }

    return (currentPage + direction).takeIf { it in 0 until pageCount }
}
