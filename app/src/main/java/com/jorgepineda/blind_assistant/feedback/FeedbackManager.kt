package com.jorgepineda.blind_assistant.feedback

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors


/**
 * Thread 3: Multisensorial Feedback with spatial priority
 * Environment rotation and haptic patterns by urgency
 */
class FeedbackManager(
    context: Context,
    private val criticalCooldownMs: Long = 3500L,
    private val normalCooldownMs: Long = 4500L,
    private val minGlobalGapMs: Long = 900L
) : TextToSpeech.OnInitListener {

    private val appContext = context.applicationContext
    private val feedbackExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    private var tts: TextToSpeech? = TextToSpeech(appContext, this)
    @Volatile
    private var isTtsReady = false

    //History of latest "objeto_ZONA" announce for the environment rotation
    private val lastAnnouncedByKey = mutableMapOf<String, Long>()
    private var lastGlobalSpeakMs: Long = 0L

    private val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
        manager.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        appContext.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val engine = tts ?: return
            val mxResult = engine.setLanguage(Locale.forLanguageTag("es-MX"))
            if (mxResult == TextToSpeech.LANG_MISSING_DATA || mxResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.forLanguageTag("es-ES"))
            }
            engine.setSpeechRate(1.15f)
            isTtsReady = true
        } else {
            Log.e("FeedbackManager", "Error al inicializar TTS: $status")
        }
    }

    /**
     * Announce obstacle by priority checking TTS status and cooldown
     */
    fun announce(obstacles: List<FilteredObstacle>) {
        if (obstacles.isEmpty()) return

        feedbackExecutor.execute {
            val engine = tts ?: return@execute
            if (!isTtsReady || engine.isSpeaking) return@execute

            val now = System.currentTimeMillis()
            if (now - lastGlobalSpeakMs < minGlobalGapMs) return@execute

            //Clean older enters (>15s) to clean memory
            lastAnnouncedByKey.entries.removeIf { now - it.value > 15_000L }

            val chosen = selectObstacleToAnnounce(obstacles, now) ?: return@execute
            val key = "${chosen.spanishName}_${chosen.zone.name}"

            lastAnnouncedByKey[key] = now
            lastGlobalSpeakMs = now

            vibrateByUrgency(chosen.proximity)

            val phrase = "${chosen.spanishName} ${chosen.zone.phrase}, ${chosen.proximity.phrase}"
            engine.speak(
                phrase,
                TextToSpeech.QUEUE_FLUSH,
                null,
                "obs_$now"
            )
        }
    }

    /**
     * Context and security
     * High priority to closer and ahead which cooldown expired
     * If it was recently announced, rotates to the next available obstacle
     */
    private fun selectObstacleToAnnounce(
        obstacles: List<FilteredObstacle>,
        now: Long
    ): FilteredObstacle? {
        val criticalFront = obstacles.firstOrNull { obs ->
            obs.proximity == ProximityLevel.VERY_CLOSE &&
                    obs.zone == SpatialZone.CENTER &&
                    (now - (lastAnnouncedByKey["${obs.spanishName}_${obs.zone.name}"] ?: 0L)) >= criticalCooldownMs
        }
        if (criticalFront != null) return criticalFront

        return obstacles.firstOrNull { obs ->
            val key = "${obs.spanishName}_${obs.zone.name}"
            val lastTime = lastAnnouncedByKey[key] ?: 0L
            (now - lastTime) >= normalCooldownMs
        }
    }

    private fun vibrateByUrgency(proximity: ProximityLevel) {
        if (!vibrator.hasVibrator()) return

        when (proximity) {
            ProximityLevel.VERY_CLOSE -> {
                //Pulse twice quickly to alert
                val pattern = longArrayOf(0, 120, 80, 120)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(pattern, -1)
                }
            }
            ProximityLevel.NEAR -> {
                //Moderate pulse
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(100L, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(100L)
                }
            }
            ProximityLevel.FAR -> {
                //Just voice
            }
        }
    }
    fun shutdown() {
        feedbackExecutor.execute {
            tts?.stop()
            tts?.shutdown()
            tts = null
            isTtsReady = false
        }
        feedbackExecutor.shutdown()
    }
}
