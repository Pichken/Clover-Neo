package io.github.pichken.detelina.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp

/** How long a file takes to grow out of its thumbnail, or to go back into it. */
const val ZOOM_MS = 170

/** The thumbnails that are in the list right now, by the number of the post. */
class Thumbs {
    private val places = HashMap<Long, LayoutCoordinates>()

    /** Where the thumbnail is now, null if it can't be seen on a screen of this size. */
    fun find(no: Long, screen: Size): Rect? {
        val place = places[no]?.takeIf { it.isAttached } ?: return null
        return Rect(place.positionInRoot(), place.size.toSize())
            .takeIf { it.width > 0f && it.height > 0f && it.overlaps(Rect(Offset.Zero, screen)) }
    }

    @Composable
    fun track(no: Long): Modifier {
        val mine = remember(no) { arrayOfNulls<LayoutCoordinates>(1) }
        DisposableEffect(no) { onDispose { if (places[no] === mine[0]) places.remove(no) } }
        return Modifier.onPlaced {
            mine[0] = it
            places[no] = it
        }
    }
}

/**
 * Draws a page of the viewer between its place (0) and its [thumb] (1). Thumbnails are cropped, so
 * the part of the page that is shown shrinks as well. [ratio] is the shape of the file, [pulled] how
 * far the page is dragged down.
 */
fun GraphicsLayerScope.zoom(part: Float, thumb: Rect?, ratio: Float, pulled: Float) {
    val shrink = 1f - (pulled / size.height).coerceIn(0f, 1f) * 0.35f
    val end = if (thumb == null) shrink * 0.9f else {
        val width = minOf(size.width, size.height * ratio)
        maxOf(thumb.width / width, thumb.height / (width / ratio))
    }
    val scale = lerp(shrink, end, part)
    scaleX = scale
    scaleY = scale
    translationY = pulled
    if (thumb == null) {
        alpha = 1f - part
    } else if (part > 0f) {
        translationX = lerp(0f, thumb.center.x - size.width / 2, part)
        translationY = lerp(pulled, thumb.center.y - size.height / 2, part)
        clip = true
        shape = Middle(
            Size(lerp(size.width, thumb.width / end, part), lerp(size.height, thumb.height / end, part)),
            6.dp.toPx() * part / scale,
        )
    }
}

/** A rounded rectangle of a fixed size in the middle. */
private class Middle(private val part: Size, private val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val corner = Offset((size.width - part.width) / 2, (size.height - part.height) / 2)
        return Outline.Rounded(RoundRect(Rect(corner, part), CornerRadius(radius)))
    }
}
