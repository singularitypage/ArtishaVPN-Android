package com.artisha.vpn.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.artisha.vpn.ui.theme.Artisha
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Full-screen QR scanner. Decoding is performed on-device by ML Kit Barcode Scanning (bundled
 * model, no network); the decoded string goes through the same import pipeline as a pasted link,
 * subscription URL or config.
 */
@Composable
fun QrScannerDialog(
    onDismiss: () -> Unit,
    onDecoded: (String) -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false,
        ),
    ) {
        QrScannerContent(onDismiss = onDismiss, onDecoded = onDecoded)
    }
}

@Composable
private fun QrScannerContent(onDismiss: () -> Unit, onDecoded: (String) -> Unit) {
    val context = LocalContext.current
    val colors = Artisha.colors
    val hasCamera = remember(context) {
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
    }
    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var permissionDenied by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        permissionDenied = !granted
        if (granted) cameraError = null
    }

    BackHandler(onBack = onDismiss)

    Box(Modifier.fillMaxSize().background(colors.background)) {
        when {
            !hasCamera -> QrInfoPanel(
                title = "Камера не найдена",
                message = "На устройстве нет доступной камеры. Вставьте содержимое QR-кода из буфера или файла.",
                primaryLabel = null,
                onPrimary = {},
                onDismiss = onDismiss,
            )
            !hasPermission -> QrInfoPanel(
                title = if (permissionDenied) "Камера недоступна" else "Разрешите доступ к камере",
                message = if (permissionDenied) {
                    "Доступ к камере не выдан. Его можно включить в настройках приложения или попробовать запросить снова."
                } else {
                    "Камера нужна только для чтения QR-кода. Распознавание идёт на устройстве, изображение никуда не отправляется."
                },
                primaryLabel = if (permissionDenied) "Запросить снова" else "Разрешить камеру",
                onPrimary = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                onDismiss = onDismiss,
            )
            cameraError != null -> QrInfoPanel(
                title = "Не удалось открыть камеру",
                message = cameraError ?: "Попробуйте ещё раз или введите содержимое QR-кода вручную.",
                primaryLabel = null,
                onPrimary = {},
                onDismiss = onDismiss,
            )
            else -> {
                CameraPreview(
                    onDecoded = onDecoded,
                    onError = { message -> cameraError = message },
                )
                QrScannerOverlay(onClose = onDismiss)
            }
        }
    }
}

@Composable
private fun CameraPreview(
    onDecoded: (String) -> Unit,
    onError: (String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val scanner = remember { BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .build(),
    ) }
    val onDecodedState = rememberUpdatedState(onDecoded)
    val onErrorState = rememberUpdatedState(onError)
    val acceptResults = remember { AtomicBoolean(true) }
    val previewView = remember(context) {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            acceptResults.set(false)
            runCatching { scanner.close() }
            analysisExecutor.shutdownNow()
        }
    }

    AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())

    DisposableEffect(previewView, lifecycleOwner) {
        var disposed = false
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (disposed) return@addListener
            try {
                val provider = future.get()
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(
                    analysisExecutor,
                    QrCodeAnalyzer(scanner, mainExecutor) { value ->
                        if (acceptResults.get()) onDecodedState.value(value)
                    },
                )
                val selector = when {
                    provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                    provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                    else -> null
                }
                if (selector == null) {
                    onErrorState.value("На устройстве не найдена доступная камера")
                    return@addListener
                }
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
            } catch (e: Exception) {
                onErrorState.value("Не удалось запустить камеру: ${e.message ?: "неизвестная ошибка"}")
            }
        }, mainExecutor)
        onDispose {
            disposed = true
            if (future.isDone) runCatching { future.get().unbindAll() }
        }
    }
}

private class QrCodeAnalyzer(
    private val scanner: BarcodeScanner,
    private val callbackExecutor: Executor,
    private val onDecoded: (String) -> Unit,
) : ImageAnalysis.Analyzer {
    private val delivered = AtomicBoolean(false)

    @androidx.camera.core.ExperimentalGetImage
    override fun analyze(imageProxy: ImageProxy) {
        if (delivered.get()) {
            imageProxy.close()
            return
        }
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }
        val input = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
        scanner.process(input)
            .addOnSuccessListener { barcodes ->
                if (delivered.get()) return@addOnSuccessListener
                val value = barcodes.firstNotNullOfOrNull { barcode -> barcode.rawValue?.trim()?.takeIf { it.isNotEmpty() } }
                if (value != null && delivered.compareAndSet(false, true)) {
                    callbackExecutor.execute { onDecoded(value) }
                }
            }
            .addOnCompleteListener { imageProxy.close() }
    }
}

@Composable
private fun QrInfoPanel(
    title: String,
    message: String,
    primaryLabel: String?,
    onPrimary: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = Artisha.colors
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(colors.background, colors.surface))),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QrRoundIconButton(Icons.Rounded.Close, "Закрыть", onDismiss)
            Spacer(Modifier.width(12.dp))
            Text("QR-код", style = Artisha.type.title.copy(fontSize = 18.sp), color = colors.textPrimary)
        }
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(colors.surfaceHigh)
                    .border(1.dp, colors.outline, RoundedCornerShape(26.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, tint = colors.accentSecondary, modifier = Modifier.size(44.dp))
            }
            Spacer(Modifier.height(22.dp))
            Text(
                title,
                style = Artisha.type.title.copy(fontSize = 23.sp),
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                message,
                style = Artisha.type.bodySmall.copy(fontSize = 14.sp, lineHeight = 20.sp),
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(26.dp))
            if (primaryLabel != null) {
                PrimaryButton(
                    text = primaryLabel,
                    onClick = onPrimary,
                    icon = Icons.Rounded.QrCodeScanner,
                    modifier = Modifier.fillMaxWidth(),
                    height = 52.dp,
                )
                Spacer(Modifier.height(10.dp))
            }
            SecondaryButton(
                text = "Ввести вручную",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                height = 48.dp,
            )
        }
    }
}

/** Chrome drawn over the camera preview: scrim with a cutout, corner brackets and an animated scan line. */
@Composable
fun QrScannerOverlay(onClose: () -> Unit, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "qrScanLine")
    val scanProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "qrScanProgress",
    )
    Box(modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val side = minOf(size.width * 0.72f, size.height * 0.34f)
            val left = (size.width - side) / 2f
            val top = size.height * 0.40f - side / 2f
            val corner = 26.dp.toPx()
            val accent = Color(0xFF65D8FF)
            val scrim = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(Rect(0f, 0f, size.width, size.height))
                addRoundRect(RoundRect(left, top, left + side, top + side, CornerRadius(corner, corner)))
            }
            drawPath(scrim, Color.Black.copy(alpha = 0.58f))
            drawRoundRect(
                color = Color.White.copy(alpha = 0.24f),
                topLeft = Offset(left, top),
                size = Size(side, side),
                cornerRadius = CornerRadius(corner, corner),
                style = Stroke(width = 1.2.dp.toPx()),
            )
            val bracket = 34.dp.toPx()
            val stroke = 4.dp.toPx()
            val inset = 1.dp.toPx()
            fun bracketLine(x1: Float, y1: Float, x2: Float, y2: Float) {
                drawLine(accent, Offset(x1, y1), Offset(x2, y2), strokeWidth = stroke, cap = StrokeCap.Round)
            }
            // top-left
            bracketLine(left + inset, top + inset + bracket, left + inset, top + inset)
            bracketLine(left + inset, top + inset, left + inset + bracket, top + inset)
            // top-right
            bracketLine(left + side - inset, top + inset + bracket, left + side - inset, top + inset)
            bracketLine(left + side - inset, top + inset, left + side - inset - bracket, top + inset)
            // bottom-left
            bracketLine(left + inset, top + side - inset - bracket, left + inset, top + side - inset)
            bracketLine(left + inset, top + side - inset, left + inset + bracket, top + side - inset)
            // bottom-right
            bracketLine(left + side - inset, top + side - inset - bracket, left + side - inset, top + side - inset)
            bracketLine(left + side - inset, top + side - inset, left + side - inset - bracket, top + side - inset)

            val lineY = top + 24.dp.toPx() + scanProgress * (side - 48.dp.toPx())
            drawLine(accent.copy(alpha = 0.16f), Offset(left + 26.dp.toPx(), lineY), Offset(left + side - 26.dp.toPx(), lineY), strokeWidth = 10.dp.toPx(), cap = StrokeCap.Round)
            drawLine(accent.copy(alpha = 0.9f), Offset(left + 26.dp.toPx(), lineY), Offset(left + side - 26.dp.toPx(), lineY), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QrRoundIconButton(Icons.Rounded.Close, "Закрыть сканер", onClose)
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Сканировать QR-код", style = Artisha.type.title.copy(fontSize = 19.sp), color = Color.White)
                Spacer(Modifier.height(2.dp))
                Text("Подписка, ссылка или конфиг", style = Artisha.type.caption.copy(fontSize = 12.sp), color = Color.White.copy(alpha = 0.72f))
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 22.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xCC0A1828))
                .border(1.dp, Color(0x3365D8FF), RoundedCornerShape(24.dp))
                .padding(horizontal = 18.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                "Наведите камеру на QR-код",
                style = Artisha.type.cardTitle.copy(fontSize = 16.sp),
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(5.dp))
            Text(
                "Подойдёт ссылка на подписку, share-ссылка или конфиг. Распознавание идёт на устройстве.",
                style = Artisha.type.bodySmall.copy(fontSize = 12.5.sp, lineHeight = 18.sp),
                color = Color(0xFFB7CEDF),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun QrRoundIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(Color(0x73000000))
            .border(1.dp, Color(0x40FFFFFF), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}
