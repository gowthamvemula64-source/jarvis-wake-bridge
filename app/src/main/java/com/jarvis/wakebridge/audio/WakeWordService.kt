
package com.jarvis.wakebridge.audio

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.util.Log
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import kotlin.concurrent.thread

class WakeWordService : Service() {

    companion object {
        private const val CHANNEL_ID = "jarvis_wake_channel"
        private const val NOTIFICATION_ID = 101
        private const val TAG = "JARVIS_WAKE"
        private const val SAMPLE_RATE = 16000
    }

    @Volatile
    private var running = false

    private var recorder: AudioRecord? = null
    private var worker: Thread? = null
    private var spotter: KeywordSpotter? = null
    private var stream: com.k2fsa.sherpa.onnx.OnlineStream? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Log.e(TAG, "Microphone permission not granted")
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("JARVIS")
            .setContentText("Listening locally for Hey Jarvis")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .build()

        startForeground(NOTIFICATION_ID, notification)

        if (!running) {
            startWakeListener()
        }

        return START_STICKY
    }

    private fun startWakeListener() {
        try {
            val modelConfig = OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(
                    encoder = "kws/encoder-epoch-12-avg-2-chunk-16-left-64.int8.onnx",
                    decoder = "kws/decoder-epoch-12-avg-2-chunk-16-left-64.int8.onnx",
                    joiner = "kws/joiner-epoch-12-avg-2-chunk-16-left-64.int8.onnx"
                ),
                tokens = "kws/tokens.txt",
                numThreads = 2,
                provider = "cpu",
                modelType = "zipformer2"
            )

            val config = KeywordSpotterConfig(
                featConfig = FeatureConfig(
                    sampleRate = SAMPLE_RATE,
                    featureDim = 80
                ),
                modelConfig = modelConfig,
                keywordsFile = "kws/keywords.txt",
                keywordsScore = 1.5f,
                keywordsThreshold = 0.25f
            )

            spotter = KeywordSpotter(
                assetManager = assets,
                config = config
            )

            stream = spotter!!.createStream()

            val minBuffer = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )

            if (minBuffer <= 0) {
                throw IllegalStateException("Invalid microphone buffer size")
            }

            recorder = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuffer * 2
            )

            if (recorder?.state != AudioRecord.STATE_INITIALIZED) {
                throw IllegalStateException("Microphone initialization failed")
            }

            recorder?.startRecording()
            running = true

            worker = thread(name = "JarvisWakeListener") {
                listenForWakeWord()
            }

            Log.i(TAG, "Wake listener started")

        } catch (e: Exception) {
            Log.e(TAG, "Wake listener failed", e)
            stopSelf()
        }
    }

    private fun listenForWakeWord() {
        val audioBuffer = ShortArray(1600)

        while (running) {
            val count = recorder?.read(
                audioBuffer,
                0,
                audioBuffer.size
            ) ?: -1

            if (count > 0) {
                val samples = FloatArray(count) {
                    audioBuffer[it] / 32768.0f
                }

                val currentStream = stream ?: continue
                val currentSpotter = spotter ?: continue

                currentStream.acceptWaveform(
                    samples,
                    sampleRate = SAMPLE_RATE
                )

                while (currentSpotter.isReady(currentStream)) {
                    currentSpotter.decode(currentStream)

                    val result =
                        currentSpotter.getResult(currentStream).keyword

                    if (result.isNotBlank()) {
                        Log.i(TAG, "Wake word detected: $result")
                        currentSpotter.reset(currentStream)
                    }
                }
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "JARVIS Wake Listener",
                NotificationManager.IMPORTANCE_LOW
            )

            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        running = false

        try {
            recorder?.stop()
        } catch (_: Exception) {
        }

        recorder?.release()
        recorder = null

        worker?.join(500)
        worker = null

        stream?.release()
        stream = null

        spotter?.release()
        spotter = null

        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
