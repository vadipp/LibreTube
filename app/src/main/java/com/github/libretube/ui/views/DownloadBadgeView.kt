package com.github.libretube.ui.views

import android.content.Context
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatImageView
import androidx.core.view.isVisible
import com.github.libretube.R
import com.github.libretube.helpers.DownloadedVideos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Collection follows attachment, and rebinding immediately clears a recycled video's badge. */
class DownloadBadgeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : AppCompatImageView(context, attrs) {
    private var scope: CoroutineScope? = null
    var videoId: String? = null
        set(value) {
            field = value
            render(value?.let { DownloadedVideos.states.value[it] })
        }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        scope = CoroutineScope(Job() + Dispatchers.Main.immediate).also { attachedScope ->
            attachedScope.launch {
                DownloadedVideos.states.collect { states -> render(videoId?.let { states[it] }) }
            }
        }
    }

    private fun render(state: DownloadedVideos.State?) {
        isVisible = state != null
        when (state) {
            DownloadedVideos.State.COMPLETE -> {
                setImageResource(R.drawable.ic_download_folder)
                contentDescription = context.getString(R.string.downloaded_status)
            }
            DownloadedVideos.State.PENDING -> {
                setImageResource(R.drawable.ic_time_outlined)
                contentDescription = context.getString(R.string.download_pending_status)
            }
            null -> contentDescription = null
        }
    }

    override fun onDetachedFromWindow() {
        scope?.cancel()
        scope = null
        super.onDetachedFromWindow()
    }
}
