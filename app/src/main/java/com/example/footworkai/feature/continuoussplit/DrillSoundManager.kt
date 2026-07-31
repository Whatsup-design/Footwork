package com.example.footworkai.feature.continuoussplit

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.util.Log
import java.util.concurrent.ConcurrentHashMap

/** Reusable short-effect player. Missing optional files are reported, never crash the drill. */
class DrillSoundManager(context: Context) : AutoCloseable {
    private val appContext = context.applicationContext
    private val loadedSamples = ConcurrentHashMap.newKeySet<Int>()
    private val pool = SoundPool.Builder().setMaxStreams(1).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    ).build()
    private val ids = mutableMapOf<CueType, Int>()
    init {
        pool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) { loadedSamples += sampleId; Log.d(TAG, "SoundPool sample loaded: $sampleId") }
            else Log.e(TAG, "SoundPool failed to load sample=$sampleId status=$status")
        }
        CueType.entries.forEach { cue ->
            val resourceName = when (cue) { CueType.PREPARE -> "beep_prepare"; CueType.SPLIT -> "beep_split"; CueType.RETURN -> "beep_return" }
            val id = appContext.resources.getIdentifier(resourceName, "raw", appContext.packageName)
                .takeIf { it != 0 }
                ?: appContext.resources.getIdentifier("beep", "raw", appContext.packageName)
            ids[cue] = if (id == 0) { Log.w(TAG, "Missing res/raw/$resourceName audio file"); 0 } else pool.load(appContext, id, 1)
        }
    }

    /** Returns false until the file is loaded; callers can log or expose a test control safely. */
    fun play(cue: CueType): Boolean {
        val sampleId = ids[cue]?.takeIf { it != 0 } ?: run { Log.w(TAG, "No audio resource for $cue"); return false }
        if (sampleId !in loadedSamples) { Log.w(TAG, "Audio sample is not ready yet: $cue"); return false }
        val streamId = pool.play(sampleId, 1f, 1f, 1, 0, 1f)
        if (streamId == 0) Log.w(TAG, "SoundPool could not start $cue")
        return streamId != 0
    }
    override fun close() { pool.release() }
    private companion object { const val TAG = "ContinuousSplitSound" }
}
