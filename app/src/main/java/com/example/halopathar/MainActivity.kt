package com.example.halopathar

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.*
import android.os.*
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import org.tensorflow.lite.Interpreter
import java.io.*
import java.nio.*
import java.nio.channels.FileChannel
import java.util.*

class MainActivity : ComponentActivity() {

    private var currentLanguage = AppLanguage.ENGLISH

    private fun setLanguage(language: AppLanguage) {
        currentLanguage = language
        tts.language = language.locale
    }

    private fun translateSpeech(
        label: String,
        distance: String,
        direction: String
    ): String {

        return when (currentLanguage) {

            AppLanguage.ENGLISH ->
                "$label $distance $direction"

            AppLanguage.TAMIL ->
                when (label) {
                    "person" -> "மனிதர்"
                    "chair" -> "நாற்காலி"
                    "tv" -> "தொலைக்காட்சி"
                    "bed" -> "படுக்கை"
                    else -> label
                } + " " + when (distance) {
                    "very close" -> "மிக அருகில்"
                    "near" -> "அருகில்"
                    "ahead" -> "முன்னால்"
                    else -> "தூரத்தில்"
                } + " " + when (direction) {
                    "on your left" -> "இடப்புறம்"
                    "on your right" -> "வலப்புறம்"
                    else -> "முன்னால்"
                }

            AppLanguage.HINDI ->
                when (label) {
                    "person" -> "व्यक्ति"
                    "chair" -> "कुर्सी"
                    "tv" -> "टीवी"
                    "bed" -> "बिस्तर"
                    else -> label
                } + " " + when (distance) {
                    "very close" -> "बहुत पास"
                    "near" -> "पास"
                    "ahead" -> "आगे"
                    else -> "दूर"
                } + " " + when (direction) {
                    "on your left" -> "बाईं ओर"
                    "on your right" -> "दाईं ओर"
                    else -> "आगे"
                }

            AppLanguage.TELUGU ->
                when (label) {
                    "person" -> "వ్యక్తి"
                    "chair" -> "కుర్చీ"
                    "tv" -> "టీవీ"
                    "bed" -> "మంచం"
                    else -> label
                } + " " + when (distance) {
                    "very close" -> "చాలా దగ్గర"
                    "near" -> "దగ్గర"
                    "ahead" -> "ముందు"
                    else -> "దూరంలో"
                } + " " + when (direction) {
                    "on your left" -> "ఎడమవైపు"
                    "on your right" -> "కుడివైపు"
                    else -> "ముందు"
                }
        }
    }

    // 🔊 TTS
    private lateinit var tts: TextToSpeech
    private var lastSpokenTime = 0L

    // 📳 Vibrator
    private lateinit var vibrator: Vibrator

    // 🤖 TFLite
    private lateinit var tflite: Interpreter
    private lateinit var labels: List<String>

    // SSD Outputs
    private val outputLocations = Array(1) { Array(10) { FloatArray(4) } }
    private val outputClasses = Array(1) { FloatArray(10) }
    private val outputScores = Array(1) { FloatArray(10) }
    private val numDetections = FloatArray(1)

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            if (it) startCamera()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        vibrator = getSystemService(VIBRATOR_SERVICE) as Vibrator

        tts = TextToSpeech(this) {
            if (it == TextToSpeech.SUCCESS) {
                tts.language = Locale.US
            }
        }

        tflite = Interpreter(loadModel("detect.tflite"))
        labels = assets.open("labels.txt").bufferedReader().readLines()

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        } else startCamera()
    }

    private fun startCamera() {
        setContent {

            androidx.compose.foundation.layout.Column(
                modifier = Modifier.fillMaxSize()
            ) {

                // 🔽 Language Selector
                LanguageSpinner {
                    setLanguage(it)
                }

                // 📷 Camera Preview
                CameraPreview { imageProxy, overlay ->
                    runModel(imageProxy, overlay)
                }
            }
        }
    }


    // ================= DETECTION =================

    private fun runModel(imageProxy: ImageProxy, overlay: OverlayView) {

        val bitmap = imageProxyToBitmap(imageProxy)
        val input = preprocess(bitmap)

        val outputs = mapOf(
            0 to outputLocations,
            1 to outputClasses,
            2 to outputScores,
            3 to numDetections
        )

        tflite.runForMultipleInputsOutputs(arrayOf(input), outputs)

        val results = mutableListOf<OverlayView.Result>()
        var nearest: OverlayView.Result? = null
        var nearestMeters = Float.MAX_VALUE

        for (i in 0 until numDetections[0].toInt()) {

            val confidence = outputScores[0][i]
            if (confidence < 0.45f) continue

            val classId = outputClasses[0][i].toInt() - 1
            val label = labels.getOrNull(classId) ?: continue

            val allowed = setOf("person", "chair", "tv", "bed", "couch", "dining table")
            if (label !in allowed) continue

            val box = outputLocations[0][i]

            val rect = RectF(
                box[1] * overlay.width,
                box[0] * overlay.height,
                box[3] * overlay.width,
                box[2] * overlay.height
            )

            val (distanceText, meters) = estimateDistance(box)
            val direction = detectDirection(box)

            val result = OverlayView.Result(rect, label, confidence)
            results.add(result)

            if (meters < nearestMeters) {
                nearestMeters = meters
                nearest = result
            }

            val translated = translateSpeech(label, distanceText, direction)
            speak(translated)

        }

        nearest?.isNearest = true

        when {
            nearestMeters < 1.0f -> vibrate(true)
            nearestMeters < 2.5f -> vibrate(false)
        }

        overlay.setResults(results)
        imageProxy.close()
    }

    // ================= HELPERS =================

    private fun estimateDistance(box: FloatArray): Pair<String, Float> {
        val h = box[2] - box[0]
        val meters = (1f / h).coerceIn(0.5f, 6f)

        val label = when {
            meters < 1 -> "very close"
            meters < 2 -> "near"
            meters < 4 -> "ahead"
            else -> "far"
        }
        return label to meters
    }

    private fun detectDirection(box: FloatArray): String {
        val centerX = (box[1] + box[3]) / 2
        return when {
            centerX < 0.33f -> "on your left"
            centerX < 0.66f -> "ahead"
            else -> "on your right"
        }
    }

    private fun speak(text: String) {
        val now = System.currentTimeMillis()
        if (now - lastSpokenTime > 2000) {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, null)
            lastSpokenTime = now
        }
    }

    private fun vibrate(strong: Boolean) {
        if (!vibrator.hasVibrator()) return
        val duration = if (strong) 500L else 200L
        if (Build.VERSION.SDK_INT >= 26) {
            vibrator.vibrate(VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE))
        } else vibrator.vibrate(duration)
    }

    // ================= UTIL =================

    private fun loadModel(name: String): MappedByteBuffer {
        val fd = assets.openFd(name)
        val input = FileInputStream(fd.fileDescriptor)
        return input.channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
    }

    private fun preprocess(bitmap: Bitmap): ByteBuffer {
        val resized = Bitmap.createScaledBitmap(bitmap, 300, 300, true)
        val buffer = ByteBuffer.allocateDirect(300 * 300 * 3)
        buffer.order(ByteOrder.nativeOrder())

        for (y in 0 until 300)
            for (x in 0 until 300) {
                val p = resized.getPixel(x, y)
                buffer.put(((p shr 16) and 0xFF).toByte())
                buffer.put(((p shr 8) and 0xFF).toByte())
                buffer.put((p and 0xFF).toByte())
            }

        return buffer
    }

    private fun imageProxyToBitmap(image: ImageProxy): Bitmap {
        val y = image.planes[0].buffer
        val u = image.planes[1].buffer
        val v = image.planes[2].buffer

        val nv21 = ByteArray(y.remaining() + u.remaining() + v.remaining())
        y.get(nv21, 0, y.remaining())
        v.get(nv21, y.remaining(), v.remaining())
        u.get(nv21, y.remaining() + v.remaining(), u.remaining())

        val yuv = YuvImage(nv21, ImageFormat.NV21, image.width, image.height, null)
        val out = ByteArrayOutputStream()
        yuv.compressToJpeg(Rect(0, 0, image.width, image.height), 90, out)

        return BitmapFactory.decodeByteArray(out.toByteArray(), 0, out.size())
    }

    override fun onDestroy() {
        super.onDestroy()
        tts.shutdown()
    }
}

@Composable
fun LanguageSpinner(onChange: (AppLanguage) -> Unit) {
    AndroidView(factory = { ctx ->
        android.widget.Spinner(ctx).apply {
            adapter = android.widget.ArrayAdapter(
                ctx,
                android.R.layout.simple_spinner_dropdown_item,
                AppLanguage.values().map { it.name }
            )

            onItemSelectedListener =
                object : android.widget.AdapterView.OnItemSelectedListener {
                    override fun onItemSelected(
                        parent: android.widget.AdapterView<*>?,
                        view: android.view.View?,
                        position: Int,
                        id: Long
                    ) {
                        onChange(AppLanguage.values()[position])
                    }

                    override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
                }
        }
    })
}
