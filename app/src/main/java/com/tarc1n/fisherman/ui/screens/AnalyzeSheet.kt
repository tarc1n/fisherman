package com.tarc1n.fisherman.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.os.SystemClock
import android.view.MotionEvent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.tarc1n.fisherman.data.EngineVariant
import com.tarc1n.fisherman.data.EvaluationMode
import com.tarc1n.fisherman.engine.DeviceBenchmarkResult
import com.tarc1n.fisherman.ui.AnalyzeSheetMode
import com.tarc1n.fisherman.ui.components.AppIcons
import com.tarc1n.fisherman.ui.components.SmoothBottomSheet
import com.tarc1n.fisherman.ui.components.confirm
import com.tarc1n.fisherman.ui.components.tap
import com.tarc1n.fisherman.ui.i18n.LocalAppStrings
import com.tarc1n.fisherman.vision.DeviceMotionTracker
import com.tarc1n.fisherman.vision.LiveScanUiStatus
import com.tarc1n.fisherman.vision.MultiAngleFusion
import com.tarc1n.fisherman.vision.UnifiedVisionPipeline
import com.tarc1n.fisherman.vision.VisionBoardResult
import com.tarc1n.fisherman.vision.VisionSourceMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min

private val LockGreen = Color(0xFF22C55E)
private val UncertainAmber = Color(0xFFF59E0B)
private const val CAMERA_WARMUP_MS = 750L

/**
 * Single expanding bottom sheet opened by the Home "Analyze" button:
 * - CHOOSER: 2 cards ("Scan" and "Import") with concise descriptions
 * - IMPORT: expands in place to host PGN/FEN import and engine accuracy controls
 * - SCAN: expands in place to host an offline viewfinder for 3D boards and 2D diagrams
 */
@Composable
fun AnalyzeSheet(
    mode: AnalyzeSheetMode,
    draftPgn: String,
    initialDepth: Int,
    recommendedDepth: Int?,
    engineVariant: EngineVariant,
    initialEvaluationMode: EvaluationMode,
    initialUseCustomEngine: Boolean,
    benchmarkNps: Long?,
    benchmarkRunning: Boolean,
    benchmarkResult: DeviceBenchmarkResult?,
    benchmarkError: String?,
    hasApiKey: Boolean,
    errorMessage: String?,
    visionScanning: Boolean,
    visionError: String?,
    onModeChange: (AnalyzeSheetMode) -> Unit,
    onDraftChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onAddApiKey: () -> Unit,
    onRunBenchmark: () -> Unit,
    onOpenBoardEditor: () -> Unit,
    onManualAnalysis: (fen: String, depth: Int, evaluationMode: EvaluationMode, useCustomEngine: Boolean) -> Unit,
    onAnalyze: (pgn: String, depth: Int, evaluationMode: EvaluationMode, useCustomEngine: Boolean, includeAi: Boolean) -> Unit,
    onBoardScanned: (VisionBoardResult) -> Unit,
    onAnalyzeImageUri: (Uri) -> Unit,
    onCaptureUnifiedBitmap: (Bitmap) -> Unit,
    onCancelVisionScan: () -> Unit,
    onClearVisionError: () -> Unit
) {
    val scrollState = rememberScrollState()

    SmoothBottomSheet(
        onDismiss = onDismiss,
        scrollState = scrollState
    ) { dismiss ->
        LaunchedEffect(mode) {
            scrollState.scrollTo(0)
        }
        BackHandler(enabled = mode != AnalyzeSheetMode.CHOOSER) {
            onClearVisionError()
            onModeChange(AnalyzeSheetMode.CHOOSER)
        }
        Column(
            modifier = Modifier.fillMaxWidth()
        ) {
            AnimatedContent(
                targetState = mode,
                transitionSpec = {
                    val enter = fadeIn(animationSpec = tween(durationMillis = 150, delayMillis = 60))
                    val exit = fadeOut(animationSpec = tween(durationMillis = 60, easing = FastOutSlowInEasing))
                    (enter togetherWith exit).using(
                        SizeTransform(
                            clip = true,
                            sizeAnimationSpec = { _, _ ->
                                spring(
                                    dampingRatio = 0.95f,
                                    stiffness = 900f
                                )
                            }
                        )
                    )
                },
                label = "analyzeSheetMode"
            ) { currentMode ->
                when (currentMode) {
                    AnalyzeSheetMode.CHOOSER -> ChooserContent(
                        onSelectScan = { onModeChange(AnalyzeSheetMode.SCAN) },
                        onSelectImport = { onModeChange(AnalyzeSheetMode.IMPORT) }
                    )

                    AnalyzeSheetMode.IMPORT -> ImportGameSheetContent(
                        draftPgn = draftPgn,
                        initialDepth = initialDepth,
                        recommendedDepth = recommendedDepth,
                        engineVariant = engineVariant,
                        initialEvaluationMode = initialEvaluationMode,
                        initialUseCustomEngine = initialUseCustomEngine,
                        benchmarkNps = benchmarkNps,
                        benchmarkRunning = benchmarkRunning,
                        benchmarkResult = benchmarkResult,
                        benchmarkError = benchmarkError,
                        hasApiKey = hasApiKey,
                        errorMessage = errorMessage,
                        onDraftChange = onDraftChange,
                        onCancelClick = dismiss,
                        onBackToChooser = { onModeChange(AnalyzeSheetMode.CHOOSER) },
                        onAddApiKey = onAddApiKey,
                        onRunBenchmark = onRunBenchmark,
                        onOpenBoardEditor = onOpenBoardEditor,
                        onManualAnalysis = onManualAnalysis,
                        onAnalyze = onAnalyze,
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(scrollState)
                            .padding(horizontal = 20.dp)
                            .navigationBarsPadding()
                            .padding(bottom = 20.dp)
                    )

                    AnalyzeSheetMode.SCAN -> ScanContent(
                        isActive = (mode == AnalyzeSheetMode.SCAN),
                        visionScanning = visionScanning,
                        visionError = visionError,
                        onBackToChooser = {
                            onClearVisionError()
                            onModeChange(AnalyzeSheetMode.CHOOSER)
                        },
                        onBoardScanned = onBoardScanned,
                        onAnalyzeImageUri = onAnalyzeImageUri,
                        onCaptureUnifiedBitmap = onCaptureUnifiedBitmap,
                        onCancelVisionScan = onCancelVisionScan,
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(scrollState)
                            .padding(horizontal = 20.dp)
                            .navigationBarsPadding()
                            .padding(bottom = 20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ChooserContent(
    onSelectScan: () -> Unit,
    onSelectImport: () -> Unit
) {
    val strings = LocalAppStrings.current
    val vs = strings.vision
    val haptic = LocalHapticFeedback.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .navigationBarsPadding()
            .padding(top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = vs.analyzeSheetTitle,
            style = MaterialTheme.typography.headlineMedium
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AnalyzeOptionCard(
                icon = AppIcons.CameraAlt,
                title = vs.scanOptionTitle,
                description = vs.scanOptionDesc,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                onClick = {
                    haptic.confirm()
                    onSelectScan()
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
            AnalyzeOptionCard(
                icon = AppIcons.ContentPaste,
                title = vs.importOptionTitle,
                description = vs.importOptionDesc,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                onClick = {
                    haptic.confirm()
                    onSelectImport()
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
        }
    }
}

@Composable
private fun AnalyzeOptionCard(
    icon: ImageVector,
    title: String,
    description: String,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = contentColor.copy(alpha = 0.12f),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.8f),
                minLines = 2,
                maxLines = 3
            )
        }
    }
}

@Composable
private fun ScanContent(
    isActive: Boolean,
    visionScanning: Boolean,
    visionError: String?,
    onBackToChooser: () -> Unit,
    onBoardScanned: (VisionBoardResult) -> Unit,
    onAnalyzeImageUri: (Uri) -> Unit,
    onCaptureUnifiedBitmap: (Bitmap) -> Unit,
    onCancelVisionScan: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val vs = strings.vision
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var cameraReadyToBind by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(180L)
        cameraReadyToBind = true
    }
    var requestedPermissionOnce by remember { mutableStateOf(false) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var hasFlashUnit by remember { mutableStateOf(false) }
    var flashEnabled by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onAnalyzeImageUri(uri)
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission && !requestedPermissionOnce) {
            requestedPermissionOnce = true
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val fusion = remember { MultiAngleFusion() }
    val motionTracker = remember(context) { DeviceMotionTracker(context) }
    DisposableEffect(motionTracker, isActive) {
        if (isActive) motionTracker.start()
        onDispose { motionTracker.stop() }
    }
    var liveStatus by remember {
        mutableStateOf(
            LiveScanUiStatus(
                hasBoardLock = false,
                source = VisionSourceMode.THREE_D,
                fusedConfidence = 0f,
                angleDiversity = 0f,
                progress = 0f,
                frameCount = 0,
                overlayCenters = emptyList(),
                lowConfidenceCount = 64,
                readyToCapture = false
            )
        )
    }
    val autoCaptured = remember { AtomicBoolean(false) }
    val previewViewRef = remember { mutableStateOf<PreviewView?>(null) }

    val currentVisionScanning by rememberUpdatedState(visionScanning)
    val currentOnBoardScanned by rememberUpdatedState(onBoardScanned)

    val pipeline = remember(context) { UnifiedVisionPipeline(context) }
    DisposableEffect(pipeline) {
        val pipelineDisposed = AtomicBoolean(false)
        onDispose {
            if (pipelineDisposed.compareAndSet(false, true)) {
                autoCaptured.set(true)
                Thread({ pipeline.close() }, "vision-pipeline-close").start()
            }
        }
    }

    LaunchedEffect(isActive, pipeline) {
        if (isActive) {
            fusion.reset()
            pipeline.resetLiveState()
            autoCaptured.set(false)
            liveStatus = liveStatus.copy(
                hasBoardLock = false,
                source = VisionSourceMode.THREE_D,
                fusedConfidence = 0f,
                angleDiversity = 0f,
                progress = 0f,
                frameCount = 0,
                overlayCenters = emptyList(),
                readyToCapture = false,
                isSteepOverhead = false
            )
        } else {
            flashEnabled = false
            runCatching { boundCamera?.cameraControl?.enableTorch(false) }
        }
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(onClick = {
                haptic.tap()
                onBackToChooser()
            }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.back)
            }
            Text(
                text = vs.scanTitle,
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.weight(1f)
            )
        }

        // Rounded square unified viewfinder matching board proportions
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .aspectRatio(1f)
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            if (!hasCameraPermission) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = AppIcons.CameraAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = vs.cameraPermissionTitle,
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = vs.cameraPermissionDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = {
                            haptic.tap()
                            permissionLauncher.launch(Manifest.permission.CAMERA)
                        },
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(vs.allowCameraBtn)
                    }
                }
            } else if (isActive) {
                val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
                val busyAnalyzing = remember { AtomicBoolean(false) }

                DisposableEffect(Unit) {
                    onDispose { analysisExecutor.shutdown() }
                }

                if (cameraReadyToBind) {
                    DisposableEffect(Unit) {
                        onDispose { previewViewRef.value = null }
                    }

                    AndroidView(
                        factory = { ctx ->
                            PreviewView(ctx).apply {
                                // COMPATIBLE (TextureView) clips cleanly inside RoundedCornerShape & SmoothBottomSheet.
                                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                scaleType = PreviewView.ScaleType.FILL_CENTER
                                previewViewRef.value = this
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    val activePreview = previewViewRef.value
                    DisposableEffect(lifecycleOwner, activePreview, pipeline) {
                        if (activePreview == null) {
                            return@DisposableEffect onDispose {}
                        }
                        var disposed = false
                        var boundProvider: ProcessCameraProvider? = null
                        val cameraBoundAtMs = AtomicLong(0L)
                        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                        val mainExecutor = ContextCompat.getMainExecutor(context)
                        cameraProviderFuture.addListener({
                            if (disposed) return@addListener
                            runCatching {
                                val provider = cameraProviderFuture.get()
                                if (disposed) return@runCatching
                                boundProvider = provider
                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = activePreview.surfaceProvider
                                }
                                val analysis = ImageAnalysis.Builder()
                                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                    .build()
                                    .also { useCase ->
                                        useCase.setAnalyzer(analysisExecutor) { proxy ->
                                            val boundAt = cameraBoundAtMs.get()
                                            val warmingUp = boundAt == 0L ||
                                                (SystemClock.elapsedRealtime() - boundAt) < CAMERA_WARMUP_MS
                                            if (currentVisionScanning ||
                                                warmingUp ||
                                                autoCaptured.get() ||
                                                !busyAnalyzing.compareAndSet(false, true)
                                            ) {
                                                proxy.close()
                                                return@setAnalyzer
                                            }
                                            try {
                                                val sqBmp = proxyToSquareBitmap(proxy)
                                                val motionSnap = motionTracker.snapshot()
                                                val outcome = runBlocking(Dispatchers.Default) {
                                                    pipeline.analyzeLiveFrame(sqBmp, fusion, motionSnap)
                                                }
                                                sqBmp.recycle()
                                                mainExecutor.execute {
                                                    if (disposed) return@execute
                                                    liveStatus = outcome.status
                                                    val finalResult = outcome.auto2DResult
                                                        ?: if (outcome.status.readyToCapture) {
                                                            fusion.finalizeResult()
                                                        } else null
                                                    if (finalResult != null && autoCaptured.compareAndSet(false, true)) {
                                                        haptic.confirm()
                                                        currentOnBoardScanned(finalResult)
                                                    }
                                                }
                                            } catch (_: Throwable) {
                                                // Ignore transient camera frame errors.
                                            } finally {
                                                busyAnalyzing.set(false)
                                                proxy.close()
                                            }
                                        }
                                    }
                                provider.unbindAll()
                                val camera = provider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    analysis
                                )
                                boundCamera = camera
                                hasFlashUnit = camera.cameraInfo.hasFlashUnit()
                                if (flashEnabled && camera.cameraInfo.hasFlashUnit()) {
                                    runCatching { camera.cameraControl.enableTorch(true) }
                                }
                                cameraBoundAtMs.set(SystemClock.elapsedRealtime())
                                activePreview.post {
                                    if (disposed) return@post
                                    runCatching {
                                        if (activePreview.width > 0 && activePreview.height > 0) {
                                            val pt = activePreview.meteringPointFactory.createPoint(
                                                activePreview.width / 2f,
                                                activePreview.height / 2f
                                            )
                                            val action = FocusMeteringAction.Builder(pt)
                                                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                                .build()
                                            camera.cameraControl.startFocusAndMetering(action)
                                        }
                                    }
                                }
                                activePreview.setOnTouchListener { v, event ->
                                    if (event.action == MotionEvent.ACTION_UP) {
                                        v.performClick()
                                        runCatching {
                                            val pt = activePreview.meteringPointFactory.createPoint(event.x, event.y)
                                            val action = FocusMeteringAction.Builder(pt)
                                                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                                .build()
                                            camera.cameraControl.startFocusAndMetering(action)
                                        }
                                    }
                                    true
                                }
                            }
                        }, mainExecutor)

                        onDispose {
                            disposed = true
                            activePreview.setOnTouchListener(null)
                            runCatching { boundCamera?.cameraControl?.enableTorch(false) }
                            boundCamera = null
                            flashEnabled = false
                            runCatching { boundProvider?.unbindAll() }
                        }
                    }
                }

                // Live AR dots for locked chess boards
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (liveStatus.hasBoardLock &&
                        liveStatus.overlayCenters.size == 64
                    ) {
                        for (c in liveStatus.overlayCenters) {
                            if (!c.x.isFinite() || !c.y.isFinite()) continue
                            if (c.x !in 0f..1f || c.y !in 0f..1f) continue
                            val color = if (c.uncertainty < MultiAngleFusion.MAX_MED_UNC) {
                                LockGreen
                            } else {
                                UncertainAmber
                            }
                            drawCircle(
                                color = color.copy(alpha = 0.85f),
                                radius = 5.dp.toPx(),
                                center = Offset(c.x * size.width, c.y * size.height)
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.62f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val label = when {
                            liveStatus.source == VisionSourceMode.TWO_D -> vs.diagramDetectedHint
                            liveStatus.isSteepOverhead -> vs.tiltSlightlyHint
                            liveStatus.hasBoardLock -> vs.moveAroundBoardHint
                            else -> vs.scanHintUnified
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            maxLines = 1
                        )
                        if (liveStatus.hasBoardLock) {
                            val smoothProgress by animateFloatAsState(
                                targetValue = liveStatus.progress.coerceIn(0f, 1f),
                                animationSpec = tween(durationMillis = 180),
                                label = "scanProgress"
                            )
                            LinearWavyProgressIndicator(
                                progress = { smoothProgress },
                                color = LockGreen,
                                trackColor = Color.White.copy(alpha = 0.25f),
                                modifier = Modifier.width(180.dp)
                            )
                        }
                    }
                }
            }

            if (visionScanning) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.62f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(color = Color.White)
                        Text(
                            text = vs.scanningImageLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White
                        )
                        TextButton(onClick = {
                            haptic.tap()
                            onCancelVisionScan()
                        }) {
                            Text(strings.cancel, color = Color.White)
                        }
                    }
                }
            }
        }

        if (!visionError.isNullOrBlank()) {
            Text(
                text = visionError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Action row: Gallery + primary Capture / Use Now + Flash toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = {
                    haptic.tap()
                    galleryPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                enabled = !visionScanning,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.height(50.dp)
            ) {
                Icon(AppIcons.PhotoLibrary, null, Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(vs.pickFromGalleryBtn)
            }

            Button(
                onClick = {
                    val existing = fusion.finalizeResult()
                    if (existing != null && autoCaptured.compareAndSet(false, true)) {
                        haptic.confirm()
                        onBoardScanned(existing)
                    } else {
                        val snap = runCatching { previewViewRef.value?.bitmap }.getOrNull()
                        if (snap != null) {
                            haptic.confirm()
                            onCaptureUnifiedBitmap(snap)
                        }
                    }
                },
                enabled = hasCameraPermission && !visionScanning,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
            ) {
                Text(if (liveStatus.hasBoardLock) vs.useNowBtn else vs.captureBtn)
            }

            if (hasCameraPermission && hasFlashUnit) {
                FilledTonalIconToggleButton(
                    checked = flashEnabled,
                    enabled = !visionScanning,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.size(50.dp),
                    onCheckedChange = { enabled ->
                        haptic.tap()
                        flashEnabled = enabled
                        runCatching { boundCamera?.cameraControl?.enableTorch(enabled) }
                    }
                ) {
                    Icon(
                        imageVector = if (flashEnabled) AppIcons.FlashOn else AppIcons.FlashOff,
                        contentDescription = if (flashEnabled) vs.turnOffFlashDesc else vs.turnOnFlashDesc
                    )
                }
            }
        }
    }
}

private fun proxyToSquareBitmap(proxy: ImageProxy): Bitmap {
    val raw = proxy.toBitmap()
    val rotation = proxy.imageInfo.rotationDegrees
    val rotated = if (rotation != 0) {
        val m = Matrix().apply { postRotate(rotation.toFloat()) }
        Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true).also {
            if (it !== raw) raw.recycle()
        }
    } else raw

    val side = min(rotated.width, rotated.height)
    val x0 = (rotated.width - side) / 2
    val y0 = (rotated.height - side) / 2
    val sq = if (rotated.width != rotated.height) {
        Bitmap.createBitmap(rotated, x0, y0, side, side).also {
            if (it !== rotated) rotated.recycle()
        }
    } else rotated

    return if (side > 640) {
        Bitmap.createScaledBitmap(sq, 640, 640, true).also {
            if (it !== sq) sq.recycle()
        }
    } else sq
}
