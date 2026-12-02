package com.example.voice

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import android.content.Context
import android.util.Log
import java.nio.FloatBuffer

/**
 * On-device openWakeWord pipeline running melspectrogram -> embedding_model -> hey_jarvis_v0.1.onnx.
 * Zero network calls, zero paid API keys.
 */
class OpenWakeWordEngine(context: Context) {
    companion object {
        private const val TAG = "OpenWakeWordEngine"
        const val SAMPLE_RATE = 16000
        const val CHUNK_SAMPLES = 1280 // 80ms @ 16kHz
        private const val MEL_BINS = 32
        private const val MEL_WINDOW_FRAMES = 76
        private const val MEL_STEP_FRAMES = 8
        private const val EMBEDDING_DIM = 96
        private const val EMBEDDING_HISTORY = 16
        private const val DETECTION_THRESHOLD = 0.45f
        private const val COOLDOWN_MS = 3000L
    }

    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
    private val melSession: OrtSession
    private val embeddingSession: OrtSession
    private val wakeWordSession: OrtSession

    private val melBuffer = ArrayList<FloatArray>(128)
    private val embeddingBuffer = ArrayList<FloatArray>(32)
    private var framesSinceLastEmbedding = 0
    private var lastDetectionTimeMs = 0L

    init {
        val opts = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(2)
        }
        melSession = loadSession(context, "wakeword/melspectrogram.onnx", opts)
        embeddingSession = loadSession(context, "wakeword/embedding_model.onnx", opts)
        wakeWordSession = loadSession(context, "wakeword/hey_jarvis_v0.1.onnx", opts)
        Log.d(TAG, "openWakeWord ONNX sessions loaded cleanly.")
    }

    private fun loadSession(
        context: Context,
        assetPath: String,
        opts: OrtSession.SessionOptions
    ): OrtSession {
        val bytes = context.assets.open(assetPath).use { it.readBytes() }
        return env.createSession(bytes, opts)
    }

    fun resetBuffers() {
        melBuffer.clear()
        embeddingBuffer.clear()
        framesSinceLastEmbedding = 0
    }

    /**
     * Feeds 1280 16-bit PCM mono samples (80ms at 16kHz) and returns true if "Hey Jarvis" triggered.
     */
    fun processAudioChunk(pcm16: ShortArray): Boolean {
        if (pcm16.size != CHUNK_SAMPLES) return false

        val audioFloats = FloatArray(CHUNK_SAMPLES) { i -> pcm16[i].toFloat() }
        val melInputName = melSession.inputNames.first()
        val melTensor = OnnxTensor.createTensor(
            env,
            FloatBuffer.wrap(audioFloats),
            longArrayOf(1L, CHUNK_SAMPLES.toLong())
        )

        val melFramesFlat: FloatArray = melTensor.use { tensor ->
            melSession.run(mapOf(melInputName to tensor)).use { results ->
                flattenFloatOutput(results[0].value)
            }
        }

        val frameCount = melFramesFlat.size / MEL_BINS
        for (f in 0 until frameCount) {
            val frame = FloatArray(MEL_BINS) { b ->
                (melFramesFlat[f * MEL_BINS + b] / 10.0f) + 2.0f
            }
            melBuffer.add(frame)
            framesSinceLastEmbedding++
        }

        while (melBuffer.size > 160) {
            melBuffer.removeAt(0)
        }

        var detected = false
        while (melBuffer.size >= MEL_WINDOW_FRAMES && framesSinceLastEmbedding >= MEL_STEP_FRAMES) {
            framesSinceLastEmbedding -= MEL_STEP_FRAMES
            val startIdx = melBuffer.size - MEL_WINDOW_FRAMES
            val flatWindow = FloatArray(MEL_WINDOW_FRAMES * MEL_BINS)
            var outPos = 0
            for (i in 0 until MEL_WINDOW_FRAMES) {
                System.arraycopy(melBuffer[startIdx + i], 0, flatWindow, outPos, MEL_BINS)
                outPos += MEL_BINS
            }

            val embInputName = embeddingSession.inputNames.first()
            val embShape = resolveShape(embeddingSession, embInputName, longArrayOf(1L, MEL_WINDOW_FRAMES.toLong(), MEL_BINS.toLong(), 1L))
            val embTensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(flatWindow), embShape)
            val embeddingVec = embTensor.use { tensor ->
                embeddingSession.run(mapOf(embInputName to tensor)).use { results ->
                    flattenFloatOutput(results[0].value)
                }
            }

            if (embeddingVec.size >= EMBEDDING_DIM) {
                embeddingBuffer.add(embeddingVec.copyOf(EMBEDDING_DIM))
                while (embeddingBuffer.size > EMBEDDING_HISTORY) {
                    embeddingBuffer.removeAt(0)
                }

                if (embeddingBuffer.size == EMBEDDING_HISTORY) {
                    val flatEmb = FloatArray(EMBEDDING_HISTORY * EMBEDDING_DIM)
                    var pos = 0
                    for (v in embeddingBuffer) {
                        System.arraycopy(v, 0, flatEmb, pos, EMBEDDING_DIM)
                        pos += EMBEDDING_DIM
                    }
                    val wakeInputName = wakeWordSession.inputNames.first()
                    val wakeShape = resolveShape(wakeWordSession, wakeInputName, longArrayOf(1L, EMBEDDING_HISTORY.toLong(), EMBEDDING_DIM.toLong()))
                    val wakeTensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(flatEmb), wakeShape)
                    val scoreOut = wakeTensor.use { tensor ->
                        wakeWordSession.run(mapOf(wakeInputName to tensor)).use { results ->
                            flattenFloatOutput(results[0].value)
                        }
                    }
                    val score = scoreOut.firstOrNull() ?: 0f
                    val now = System.currentTimeMillis()
                    if (score >= DETECTION_THRESHOLD && (now - lastDetectionTimeMs) > COOLDOWN_MS) {
                        lastDetectionTimeMs = now
                        detected = true
                        Log.i(TAG, "Hey Jarvis wake word detected! score=$score")
                    }
                }
            }
        }
        return detected
    }

    private fun resolveShape(session: OrtSession, inputName: String, fallback: LongArray): LongArray {
        val info = session.inputInfo[inputName]?.info as? TensorInfo ?: return fallback
        val shape = info.shape
        if (shape.isEmpty()) return fallback
        return LongArray(shape.size) { idx ->
            if (shape[idx] > 0) shape[idx] else fallback.getOrElse(idx) { 1L }
        }
    }

    private fun flattenFloatOutput(value: Any?): FloatArray {
        val out = ArrayList<Float>()
        fun collect(node: Any?) {
            when (node) {
                is FloatArray -> node.forEach { out.add(it) }
                is Array<*> -> node.forEach { collect(it) }
                is Float -> out.add(node)
            }
        }
        collect(value)
        return out.toFloatArray()
    }

    fun close() {
        try {
            melSession.close()
            embeddingSession.close()
            wakeWordSession.close()
        } catch (_: Exception) {
        }
    }
}
