package com.example.engine

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.model.AudioTrackSpec
import com.example.model.VideoProject
import java.io.File

class AudioPreviewController(private val context: Context) {

    private var voicePlayer: ExoPlayer? = null
    private var voiceKey: String? = null

    private var musicPlayer: ExoPlayer? = null
    private var musicKey: String? = null

    private var slotPlayer: ExoPlayer? = null
    private var slotKey: String? = null

    fun syncPlayState(project: VideoProject, timeMs: Long, isPlaying: Boolean) {
        syncAudioTrack(
            track = project.voiceoverTrack,
            timeMs = timeMs,
            isPlaying = isPlaying,
            getPlayer = { voicePlayer },
            setPlayer = { voicePlayer = it },
            getKey = { voiceKey },
            setKey = { voiceKey = it }
        )

        syncAudioTrack(
            track = project.musicTrack,
            timeMs = timeMs,
            isPlaying = isPlaying,
            getPlayer = { musicPlayer },
            setPlayer = { musicPlayer = it },
            getKey = { musicKey },
            setKey = { musicKey = it }
        )

        syncActiveSlotAudio(project, timeMs, isPlaying)
    }

    private fun syncAudioTrack(
        track: AudioTrackSpec,
        timeMs: Long,
        isPlaying: Boolean,
        getPlayer: () -> ExoPlayer?,
        setPlayer: (ExoPlayer?) -> Unit,
        getKey: () -> String?,
        setKey: (String?) -> Unit
    ) {
        val path = track.mediaPath
        if (path.isNullOrBlank() || !File(path).exists() || track.isMuted || track.volume <= 0.01f) {
            getPlayer()?.let {
                if (it.isPlaying) it.pause()
            }
            return
        }

        val player = if (getKey() != path || getPlayer() == null) {
            getPlayer()?.release()
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(File(path).toURI().toString()))
                prepare()
            }.also {
                setPlayer(it)
                setKey(path)
            }
        } else {
            getPlayer()!!
        }

        player.volume = track.volume.coerceIn(0f, 1f)
        player.repeatMode = if (track.loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        player.playbackParameters = PlaybackParameters(track.playbackSpeed.coerceIn(0.5f, 2.0f))

        val relMs = ((timeMs - track.startAtMs) * track.playbackSpeed).toLong() + track.trimStartMs
        val sourceDur = track.sourceDurationMs.coerceAtLeast(1000L)
        val inRange = track.loop || (timeMs >= track.startAtMs && relMs < sourceDur)

        if (!inRange) {
            if (player.isPlaying) player.pause()
            return
        }

        val targetPos = if (track.loop && sourceDur > 0) (relMs.coerceAtLeast(0L) % sourceDur) else relMs.coerceAtLeast(0L)
        val drift = kotlin.math.abs(player.currentPosition - targetPos)
        if (!isPlaying || drift > 220L) {
            player.seekTo(targetPos)
        }
        if (isPlaying && !player.isPlaying) {
            player.play()
        } else if (!isPlaying && player.isPlaying) {
            player.pause()
        }
    }

    private fun syncActiveSlotAudio(project: VideoProject, timeMs: Long, isPlaying: Boolean) {
        val scenePair = project.sceneAt(timeMs)
        if (scenePair == null) {
            slotPlayer?.pause()
            return
        }
        val (sceneIdx, sceneLocalMs) = scenePair
        val scene = project.scenes[sceneIdx]
        val activeSlot = scene.slots.firstOrNull { it.hasMedia && !it.isMuted && it.volume > 0.01f && it.mediaType == com.example.model.MediaKind.VIDEO }

        val path = activeSlot?.mediaPath
        if (activeSlot == null || path == null || !File(path).exists()) {
            slotPlayer?.pause()
            return
        }

        val player = if (slotKey != path || slotPlayer == null) {
            slotPlayer?.release()
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(File(path).toURI().toString()))
                prepare()
            }.also {
                slotPlayer = it
                slotKey = path
            }
        } else {
            slotPlayer!!
        }

        player.volume = activeSlot.volume.coerceIn(0f, 1f)
        player.playbackParameters = PlaybackParameters(activeSlot.playbackSpeed.coerceIn(0.5f, 2f))

        val trimStart = activeSlot.trimStartMs.coerceAtLeast(0L)
        val trimSpan = (activeSlot.effectiveTrimEndMs - trimStart).coerceAtLeast(500L)
        val localActive = ((sceneLocalMs - activeSlot.slotStartOffsetMs).coerceAtLeast(0L) * activeSlot.playbackSpeed).toLong()
        val targetPos = trimStart + (localActive % trimSpan)

        val drift = kotlin.math.abs(player.currentPosition - targetPos)
        if (!isPlaying || drift > 240L) {
            player.seekTo(targetPos)
        }
        if (isPlaying && !player.isPlaying) {
            player.play()
        } else if (!isPlaying && player.isPlaying) {
            player.pause()
        }
    }

    fun pauseAll() {
        voicePlayer?.pause()
        musicPlayer?.pause()
        slotPlayer?.pause()
    }

    fun release() {
        voicePlayer?.release()
        musicPlayer?.release()
        slotPlayer?.release()
        voicePlayer = null
        musicPlayer = null
        slotPlayer = null
    }
}
