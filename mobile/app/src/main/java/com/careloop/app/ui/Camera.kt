package com.careloop.app.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.careloop.app.Perf
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.Executors

enum class Look { STRIP, QR }

/** Live camera that reports what it reads. Frames are read on the phone and never saved. */
@androidx.annotation.OptIn(ExperimentalGetImage::class)
@Composable fun LiveReader(look: Look, modifier: Modifier = Modifier, onRead: (String) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val current by rememberUpdatedState(onRead)
    var allowed by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    LaunchedEffect(Unit) { if (!allowed) ask.launch(Manifest.permission.CAMERA) }
    if (!allowed) {
        QuietButton("Allow the camera", { ask.launch(Manifest.permission.CAMERA) }, Modifier.fillMaxWidth())
        return
    }
    val view = remember { PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }
    DisposableEffect(look, owner) {
        val thread = Executors.newSingleThreadExecutor()
        val text = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val codes = BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build())
        val future = ProcessCameraProvider.getInstance(context)
        var open = true
        future.addListener({
            if (!open) return@addListener
            val provider = future.get()
            val preview = Preview.Builder().build().apply { surfaceProvider = view.surfaceProvider }
            val analysis = ImageAnalysis.Builder().setResolutionSelector(ResolutionSelector.Builder().setResolutionStrategy(
                ResolutionStrategy(android.util.Size(1920, 1080), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)).build()).build()
            analysis.setAnalyzer(thread) { frame ->
                val image = frame.image
                if (image == null) { frame.close(); return@setAnalyzer }
                val start = System.nanoTime()
                val input = InputImage.fromMediaImage(image, frame.imageInfo.rotationDegrees)
                if (look == Look.STRIP) text.process(input).addOnSuccessListener { Perf.add(Perf.Stage.CAMERA, start); if (open) current(it.text) }.addOnCompleteListener { frame.close() }
                else codes.process(input).addOnSuccessListener { found -> if (open) found.firstNotNullOfOrNull { it.rawValue }?.let { current(it) } }.addOnCompleteListener { frame.close() }
            }
            runCatching {
                provider.unbindAll()
                val camera = if (provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
                provider.bindToLifecycle(owner, camera, preview, analysis)
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            open = false
            if (future.isDone) runCatching { future.get().unbindAll() }
            thread.shutdown(); text.close(); codes.close()
        }
    }
    AndroidView({ view }, modifier.clip(RoundedCornerShape(18.dp)))
}

/** Reads a strip from a photo the user picked. */
fun readPhoto(context: Context, uri: Uri, onRead: (String) -> Unit) {
    val client = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    val start = System.nanoTime()
    runCatching { InputImage.fromFilePath(context, uri) }.onFailure { onRead("") }.onSuccess { image ->
        client.process(image).addOnSuccessListener { Perf.add(Perf.Stage.CAMERA, start); onRead(it.text) }.addOnFailureListener { onRead("") }.addOnCompleteListener { client.close() }
    }
}
