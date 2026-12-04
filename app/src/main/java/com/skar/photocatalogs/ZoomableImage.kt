package com.skar.photocatalogs

import android.net.Uri
import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

private const val MAX_ZOOM = 6f
private const val DOUBLE_TAP_ZOOM = 3f

// Decode near full resolution so zooming in actually reveals detail (serial numbers etc.),
// capped so very large photos still fit in a GPU texture.
private const val MAX_DECODE_PX = 4096

/**
 * Photo that supports pinch-zoom, pan while zoomed, and double-tap zoom.
 * At 1x, single-finger drags are left alone so the surrounding pager can swipe.
 */
@Composable
fun ZoomableImage(
    uri: Uri,
    isCurrentPage: Boolean,
    onZoomedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var imageSize by remember { mutableStateOf(Size.Unspecified) }

    /** Size of the photo as drawn at 1x (ContentScale.Fit inside the container). */
    fun fittedSize(): Size {
        val c = Size(containerSize.width.toFloat(), containerSize.height.toFloat())
        if (imageSize == Size.Unspecified || imageSize.width <= 0f || imageSize.height <= 0f) return c
        val f = min(c.width / imageSize.width, c.height / imageSize.height)
        return Size(imageSize.width * f, imageSize.height * f)
    }

    /** Keep the photo covering the screen: no panning past its edges. */
    fun clamp(o: Offset, s: Float): Offset {
        val fit = fittedSize()
        val maxX = max(0f, (fit.width * s - containerSize.width) / 2f)
        val maxY = max(0f, (fit.height * s - containerSize.height) / 2f)
        return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
    }

    /** New offset so that the point under [focus] stays under it when going from scale s to s2. */
    fun zoomAround(focus: Offset, s: Float, s2: Float, o: Offset): Offset {
        val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
        val d = focus - center
        return d - (d - o) * (s2 / s)
    }

    fun update(newScale: Float, newOffset: Offset) {
        val wasZoomed = scale > 1f
        scale = newScale
        offset = clamp(newOffset, newScale)
        if ((newScale > 1f) != wasZoomed) onZoomedChange(newScale > 1f)
    }

    // Leaving the page resets zoom so it's at 1x when you come back.
    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage && scale != 1f) update(1f, Offset.Zero)
    }

    AsyncImage(
        model = ImageRequest.Builder(context)
            .data(uri)
            .size(MAX_DECODE_PX, MAX_DECODE_PX)
            .build(),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        onSuccess = { imageSize = it.painter.intrinsicSize },
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { tap ->
                        val from = scale
                        val fromOffset = offset
                        val to = if (from > 1f) 1f else DOUBLE_TAP_ZOOM
                        val toOffset = if (to == 1f) Offset.Zero else clamp(zoomAround(tap, from, to, fromOffset), to)
                        scope.launch {
                            animate(0f, 1f) { t, _ ->
                                update(
                                    from + (to - from) * t,
                                    fromOffset + (toOffset - fromOffset) * t,
                                )
                            }
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val fingers = event.changes.count { it.pressed }
                        if (fingers > 1 || scale > 1f) {
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            val newScale = (scale * zoom).coerceIn(1f, MAX_ZOOM)
                            val zoomed = if (fingers > 1) {
                                zoomAround(event.calculateCentroid(), scale, newScale, offset)
                            } else {
                                offset
                            }
                            update(newScale, zoomed + pan)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            },
    )
}
