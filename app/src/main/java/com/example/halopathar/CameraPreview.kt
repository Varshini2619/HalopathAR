package com.example.halopathar

import androidx.activity.ComponentActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat

@Composable
fun CameraPreview(onFrame: (ImageProxy, OverlayView) -> Unit) {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            val previewView = androidx.camera.view.PreviewView(ctx)
            val overlay = OverlayView(ctx)

            val container = android.widget.FrameLayout(ctx)
            container.addView(previewView)
            container.addView(overlay)

            val provider = ProcessCameraProvider.getInstance(ctx).get()

            val preview = Preview.Builder().build()
            preview.setSurfaceProvider(previewView.surfaceProvider)

            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()

            analysis.setAnalyzer(ContextCompat.getMainExecutor(ctx)) {
                onFrame(it, overlay)
            }

            provider.bindToLifecycle(
                ctx as ComponentActivity,
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview,
                analysis
            )

            container
        }
    )
}
