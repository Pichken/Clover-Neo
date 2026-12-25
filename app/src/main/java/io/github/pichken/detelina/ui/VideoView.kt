package io.github.pichken.detelina.ui

import android.content.Context
import android.util.AttributeSet
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView

/**
 * A player view that has the right shape from the start. The normal one only gets it from the video
 * itself, and until then the first frame is stretched over the whole screen.
 */
@OptIn(UnstableApi::class)
class VideoView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : PlayerView(context, attrs) {
    /** Width divided by height, 0 if it is not known. */
    var expectedRatio = 0f
        set(value) {
            field = value
            // A new player doesn't ask for the shape before its first frame, so it is set here already
            findViewById<AspectRatioFrameLayout>(androidx.media3.ui.R.id.exo_content_frame)?.setAspectRatio(value)
        }

    override fun onContentAspectRatioChanged(contentFrame: AspectRatioFrameLayout?, aspectRatio: Float) {
        super.onContentAspectRatioChanged(contentFrame, if (aspectRatio > 0f) aspectRatio else expectedRatio)
    }
}
