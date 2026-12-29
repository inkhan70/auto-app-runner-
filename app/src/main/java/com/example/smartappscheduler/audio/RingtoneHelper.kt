package com.example.smartappscheduler.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.util.Log

data class RingtoneOption(
    val title: String,
    val uriString: String?,
    val isDefault: Boolean = false
)

object RingtoneHelper {
    private const val TAG = "RingtoneHelper"

    private var previewPlayer: MediaPlayer? = null
    private var previewUri: String? = null

    fun resolveDefaultAlarmUri(context: Context): Uri? {
        return RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM)
    }

    fun resolveTitle(context: Context, uri: Uri?): String {
        if (uri == null) return "Default alarm tone"
        return try {
            RingtoneManager.getRingtone(context, uri)?.getTitle(context)?.takeIf { it.isNotBlank() }
                ?: "Custom ringtone"
        } catch (_: Exception) {
            "Custom ringtone"
        }
    }

    /**
     * Loads real alarm and ringtone options installed on the device.
     */
    fun loadDeviceRingtones(context: Context, maxItems: Int = 25): List<RingtoneOption> {
        val result = mutableListOf<RingtoneOption>()
        val seenUris = mutableSetOf<String>()

        result += RingtoneOption(
            title = "Default alarm tone",
            uriString = null,
            isDefault = true
        )

        val types = listOf(RingtoneManager.TYPE_ALARM, RingtoneManager.TYPE_RINGTONE)
        for (type in types) {
            try {
                val manager = RingtoneManager(context).apply { setType(type) }
                val cursor = manager.cursor ?: continue
                cursor.use {
                    while (it.moveToNext() && result.size < maxItems) {
                        val position = it.position
                        val title = it.getString(RingtoneManager.TITLE_COLUMN_INDEX).orEmpty()
                        val uri = manager.getRingtoneUri(position)?.toString() ?: continue
                        if (title.isBlank() || !seenUris.add(uri)) continue
                        result += RingtoneOption(title = title, uriString = uri)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Unable to query ringtones for type $type", e)
            }
        }
        return result
    }

    fun createAlarmAttributes(): AudioAttributes =
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

    fun togglePreview(context: Context, uriString: String?, onPlayingChanged: (String?) -> Unit) {
        val key = uriString ?: "__default__"
        if (previewPlayer != null && previewUri == key) {
            stopPreview()
            onPlayingChanged(null)
            return
        }
        stopPreview()
        val uri = uriString?.let { runCatching { Uri.parse(it) }.getOrNull() }
            ?: resolveDefaultAlarmUri(context)
        if (uri == null) {
            onPlayingChanged(null)
            return
        }
        try {
            val player = MediaPlayer().apply {
                setAudioAttributes(createAlarmAttributes())
                setDataSource(context.applicationContext, uri)
                isLooping = false
                setOnCompletionListener {
                    stopPreview()
                    onPlayingChanged(null)
                }
                setOnErrorListener { _, _, _ ->
                    stopPreview()
                    onPlayingChanged(null)
                    true
                }
                prepare()
                start()
            }
            previewPlayer = player
            previewUri = key
            onPlayingChanged(key)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to preview ringtone", e)
            stopPreview()
            onPlayingChanged(null)
        }
    }

    fun stopPreview() {
        runCatching {
            previewPlayer?.let {
                if (it.isPlaying) it.stop()
                it.reset()
                it.release()
            }
        }
        previewPlayer = null
        previewUri = null
    }
}
