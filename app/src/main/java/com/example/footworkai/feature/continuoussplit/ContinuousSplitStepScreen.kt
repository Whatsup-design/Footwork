package com.example.footworkai.feature.continuoussplit

import androidx.camera.core.ImageProxy
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.footworkai.camera.CameraPreview
import com.example.footworkai.feature.readyposition.ReadyPositionAnalyzer
import com.example.footworkai.feature.readyposition.ReadyPositionFrameEvaluation
import com.example.footworkai.feature.readyposition.ReadyPositionOverlay
import com.example.footworkai.feature.readyposition.ReadyPositionPoseFrame
import com.example.footworkai.feature.readyposition.ReadyPositionPoseSource
import com.example.footworkai.feature.readyposition.ReadyPositionThresholds
import kotlinx.coroutines.delay

@Composable
fun ContinuousSplitStepScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var durationMs by remember { mutableLongStateOf(30_000L) }
    var tempo by remember { mutableStateOf(ContinuousSplitTempo.NORMAL) }
    val config = remember(durationMs, tempo) { ContinuousSplitConfig(durationMs, tempo) }
    val analyzer = remember(config) { ContinuousSplitAnalyzer(config) }
    val session = remember(config) { ContinuousSplitSession(config) }
    val readyAnalyzer = remember { ReadyPositionAnalyzer(ReadyPositionThresholds()) }
    val sound = remember { DrillSoundManager(context.applicationContext) }
    var source by remember { mutableStateOf<ReadyPositionPoseSource?>(null) }
    var phase by remember { mutableStateOf<ContinuousSplitSessionState>(ContinuousSplitSessionState.Setup) }
    var evaluation by remember { mutableStateOf<ReadyPositionFrameEvaluation?>(null) }
    var splitRecording by remember { mutableStateOf(false) }
    var cue by remember { mutableStateOf(CueType.PREPARE) }
    var repetition by remember { mutableLongStateOf(1L) }
    var startedMs by remember { mutableLongStateOf(0L) }
    var error by remember { mutableStateOf<String?>(null) }
    val scheduler = remember(config) {
        ContinuousCueScheduler(scope, sound, { System.nanoTime() / 1_000_000L },
            onCue = { event -> session.onCue(event); cue = event.cueType; repetition = event.repetitionIndex.toLong() },
            onFinish = { phase = ContinuousSplitSessionState.Finished(session.result()) })
    }

    fun consume(pose: ReadyPositionPoseFrame) {
        val frame = readyAnalyzer.evaluate(pose); evaluation = frame
        val sample = analyzer.sample(frame)
        when (phase) {
            ContinuousSplitSessionState.CalibratingNormal -> if (session.recordCalibration(sample, split = false)) phase = ContinuousSplitSessionState.CalibratingSplit
            ContinuousSplitSessionState.CalibratingSplit -> if (splitRecording && session.recordCalibration(sample, split = true)) {
                session.completeCalibration().onSuccess { phase = ContinuousSplitSessionState.Ready }.onFailure { error = it.message }
            }
            is ContinuousSplitSessionState.Running -> session.calibration?.let { session.onPose(sample, analyzer.classify(sample, it)) }
            else -> Unit
        }
    }
    fun missing(timestamp: Long) {
        val frame = readyAnalyzer.evaluate(emptyMap(), timestampMs = timestamp); evaluation = frame
        if (phase is ContinuousSplitSessionState.Running) session.calibration?.let { session.onPose(analyzer.sample(frame), SplitPoseState.UNKNOWN) }
    }

    LaunchedEffect(Unit) { source = ReadyPositionPoseSource(context.applicationContext, ::consume, ::missing) { error = it.message ?: "Pose error" } }
    DisposableEffect(Unit) { onDispose { scheduler.stop(); sound.close(); source?.close() } }
    LaunchedEffect(startedMs) {
        while (phase is ContinuousSplitSessionState.Running) {
            val remaining = (config.durationMs - (System.nanoTime() / 1_000_000L - startedMs)).coerceAtLeast(0L)
            phase = ContinuousSplitSessionState.Running(remaining, cue, repetition.toInt())
            delay(100L)
        }
    }

    when (val current = phase) {
        ContinuousSplitSessionState.Setup -> ContinuousSetup(durationMs, tempo, { durationMs = it }, { tempo = it }, {
            error = null; analyzer.reset(); session.beginNormalCalibration(System.nanoTime() / 1_000_000L); phase = ContinuousSplitSessionState.CalibratingNormal
        }, onBack)
        ContinuousSplitSessionState.CalibratingNormal, ContinuousSplitSessionState.CalibratingSplit, ContinuousSplitSessionState.Ready, is ContinuousSplitSessionState.Running -> {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                CameraPreview({ image: ImageProxy, transform -> source?.process(image, transform) ?: image.close() }, Modifier.fillMaxSize(), onCameraError = { error = it.message })
                ReadyPositionOverlay(evaluation, Modifier.fillMaxSize())
                Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(16.dp).background(MaterialTheme.colorScheme.surface.copy(alpha = .92f)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Continuous Split Step", style = MaterialTheme.typography.titleLarge)
                    when (current) {
                        ContinuousSplitSessionState.CalibratingNormal -> Text("ยืนในท่าพร้อมตามธรรมชาติ รักษาไว้ 2 วินาที", fontWeight = FontWeight.Bold)
                        ContinuousSplitSessionState.CalibratingSplit -> if (!splitRecording) Button(onClick = { session.beginSplitCalibration(System.nanoTime() / 1_000_000L); splitRecording = true }) { Text("เริ่มบันทึกท่า Split") } else Text("กางเท้าในท่า Split และค้างไว้ 2 วินาที", fontWeight = FontWeight.Bold)
                        ContinuousSplitSessionState.Ready -> Button(onClick = { session.beginTraining(); startedMs = System.nanoTime() / 1_000_000L; cue = CueType.PREPARE; repetition = 1; phase = ContinuousSplitSessionState.Running(config.durationMs, cue, 1); scheduler.start(config) }, modifier = Modifier.fillMaxWidth()) { Text("Start Training") }
                        is ContinuousSplitSessionState.Running -> {
                            Text(cueLabel(current.currentCue), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
                            Text("เหลือ ${(current.remainingTimeMs / 1_000f).toInt()} วินาที • รอบ ${current.repetitionIndex}")
                        }
                        else -> Unit
                    }
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    OutlinedButton(onClick = { scheduler.stop(); phase = ContinuousSplitSessionState.Setup }, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
                }
            }
        }
        is ContinuousSplitSessionState.Finished -> ContinuousResult(current.result, onTryAgain = { scheduler.stop(); phase = ContinuousSplitSessionState.Setup }, onBack = onBack)
        is ContinuousSplitSessionState.Error -> Text(current.message)
    }
}

@Composable
private fun ContinuousSetup(duration: Long, tempo: ContinuousSplitTempo, onDuration: (Long) -> Unit, onTempo: (ContinuousSplitTempo) -> Unit, onCalibration: () -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Continuous Split Step", style = MaterialTheme.typography.headlineMedium)
        Text("เสียงจะบอกจังหวะต่อเนื่อง: READY → SPLIT → RETURN", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Duration", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(15_000L, 30_000L, 45_000L, 60_000L).forEach { value ->
                OutlinedButton(onClick = { onDuration(value) }) { Text("${value / 1_000}s${if (duration == value) " ✓" else ""}") }
            }
        }
        Text("Tempo", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ContinuousSplitTempo.entries.forEach { value ->
                OutlinedButton(onClick = { onTempo(value) }) { Text("${value.label}${if (tempo == value) " ✓" else ""}") }
            }
        }
        Button(onClick = onCalibration, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Start Calibration") }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Back") }
    }
}

@Composable
private fun ContinuousResult(result: ContinuousSplitSessionResult, onTryAgain: () -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Continuous Split Step Result", style = MaterialTheme.typography.headlineMedium)
        Text("Overall score: ${result.score}", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
        Text("Duration: ${result.durationMs / 1_000}s • Tempo: ${result.tempo.label}")
        Text("Total repetitions: ${result.repetitions.size} • Valid: ${result.validRepetitions}")
        Text("Early splits: ${result.earlySplits} • Failed returns: ${result.failedReturns} • Pose lost: ${result.poseLostRepetitions}")
        Text("Average reaction: ${result.averageReactionMs?.let { "$it ms" } ?: "—"}")
        Text("Fastest: ${result.fastestReactionMs?.let { "$it ms" } ?: "—"} • Slowest: ${result.slowestReactionMs?.let { "$it ms" } ?: "—"}")
        Text("Reaction time is shown for progress tracking and is not included in your score.", style = MaterialTheme.typography.bodySmall)
        Button(onClick = onTryAgain, modifier = Modifier.fillMaxWidth()) { Text("Try Again") }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Done") }
    }
}

private fun cueLabel(cue: CueType) = when (cue) { CueType.PREPARE -> "READY"; CueType.SPLIT -> "SPLIT"; CueType.RETURN -> "RETURN" }
