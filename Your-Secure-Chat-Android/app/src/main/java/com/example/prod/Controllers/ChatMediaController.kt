package com.example.prod.Controllers

import android.media.MediaPlayer
import android.widget.VideoView
import android.view.View

object ChatMediaController {
    private var mediaPlayer: MediaPlayer? = null
    private var activeVideoView: VideoView? = null
    var currentlyPlayingId: String? = null
        private set

    fun stopAll(onUpdateUI: () -> Unit) {
        mediaPlayer?.stop()
        mediaPlayer?.release()
        mediaPlayer = null

        activeVideoView?.stopPlayback()
        activeVideoView?.visibility = View.GONE
        activeVideoView = null

        currentlyPlayingId = null
        onUpdateUI()
    }

    fun playAudio(id: String, path: String, playerSetup: (MediaPlayer) -> Unit, onComplete: () -> Unit) {
        mediaPlayer = MediaPlayer().apply {
            setDataSource(path)
            prepare()
            playerSetup(this)
            start()
            setOnCompletionListener {
                stopAll(onComplete)
            }
        }
        currentlyPlayingId = id
    }

    fun playVideo(id: String, videoView: VideoView, path: String, onPrepared: () -> Unit, onComplete: () -> Unit) {
        activeVideoView = videoView
        currentlyPlayingId = id

        videoView.setVideoPath(path)
        videoView.setOnPreparedListener {
            it.start()
            onPrepared()
        }
        videoView.setOnCompletionListener {
            stopAll(onComplete)
        }
        videoView.setOnErrorListener { _, _, _ ->
            stopAll(onComplete)
            true
        }
    }

    fun isThisPlaying(id: String): Boolean = currentlyPlayingId == id
}