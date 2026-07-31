package com.example.footworkai.feature.splitstep

import androidx.camera.core.ImageProxy
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.footworkai.feature.continuoussplit.CueType
import com.example.footworkai.feature.continuoussplit.DrillSoundManager
import kotlinx.coroutines.CoroutineScope
import kotlin.math.roundToInt

/** Split Only MVP. Camera and landmarks come exclusively from the shared ReadyPositionPoseSource. */
@Composable
fun SplitStepScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val readyAnalyzer = remember { ReadyPositionAnalyzer(ReadyPositionThresholds()) }
    val cueConfig = remember { ReactionCueConfig() }
    val cueSound = remember { DrillSoundManager(context.applicationContext) }
    val machine = remember { SplitStepStateMachine(externalCueControl = true, falseStartDetectionEnabled = cueConfig.falseStartDetectionEnabled) }
    val coroutineScope = rememberCoroutineScope()
    var evaluation by remember { mutableStateOf<ReadyPositionFrameEvaluation?>(null) }
    var previous by remember { mutableStateOf<SplitStepSample?>(null) }
    var splitState by remember { mutableStateOf(machine.state) }
    var source by remember { mutableStateOf<ReadyPositionPoseSource?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var attemptId by remember { mutableStateOf(0L) }
    lateinit var cueScheduler: ReactionCueScheduler

    fun consume(pose: ReadyPositionPoseFrame) {
        val next = readyAnalyzer.evaluate(pose)
        evaluation = next
        val sample = SplitStepSampleFactory.create(next, previous)
        machine.onSample(sample, next)
        previous = sample
        splitState = machine.state
    }
    fun noPose(timestamp: Long) {
        val missing = readyAnalyzer.evaluate(emptyMap(), timestampMs = timestamp)
        evaluation = missing
        machine.onSample(SplitStepSampleFactory.create(missing, previous), missing)
        splitState = machine.state
    }
    fun restart() {
        cueScheduler.cancel(); attemptId++; machine.reset(); previous = null; evaluation = null; error = null; splitState = machine.state
    }

    cueScheduler = remember(cueConfig, cueSound) {
        ReactionCueScheduler(
            scope = coroutineScope,
            config = cueConfig,
            monotonicNowMs = { System.nanoTime() / 1_000_000L },
            onCue = { timestamp ->
                // Requested on the same logical cue event as the full-screen green transition.
                if (cueConfig.soundEnabled) cueSound.play(CueType.SPLIT)
                machine.cue(timestamp); splitState = machine.state
            },
            onNoReaction = { timestamp -> machine.noReaction(timestamp); splitState = machine.state }
        )
    }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        try {
            source = ReadyPositionPoseSource(context.applicationContext, ::consume, ::noPose) {
                error = it.message ?: "Pose error"
            }
        } catch (throwable: Throwable) {
            error = throwable.message ?: "Pose initialization failed"
        }
    }
    DisposableEffect(Unit) { onDispose { cueScheduler.cancel(); cueSound.close(); source?.close() } }
    // Scheduling is outside the Composable body; this effect only coordinates lifecycle transitions.
    LaunchedEffect(splitState.phase, attemptId) {
        when (splitState.phase) {
            SplitStepPhase.ARMED -> cueScheduler.arm(attemptId)
            SplitStepPhase.CUE_GIVEN -> Unit // keep no-reaction timeout alive
            else -> cueScheduler.cancel()
        }
    }

    if (splitState.phase == SplitStepPhase.COMPLETED || splitState.phase == SplitStepPhase.INVALID) {
        SplitStepResultContent(SplitStepSession.result(splitState), splitState.phase == SplitStepPhase.INVALID, ::restart, onBack)
        return
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        CameraPreview(
            onFrame = { image: ImageProxy, transform -> source?.process(image, transform) ?: image.close() },
            modifier = Modifier.fillMaxSize(),
            onCameraError = { error = it.message ?: "Camera error" }
        )
        ReactionCueLayer(splitState.visualCueState(), cueConfig, Modifier.fillMaxSize())
        // Proven overlay mapper and full 33-landmark skeleton; no additional coordinate mapping here.
        ReadyPositionOverlay(evaluation, Modifier.fillMaxSize())
        SplitStepStatusPanel(splitState, error, onBack, onTestSound = { cueSound.play(CueType.SPLIT) }, modifier = Modifier.align(Alignment.TopCenter))
        Column(
            Modifier.align(Alignment.BottomCenter).padding(16.dp).fillMaxWidth()
                .clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surface.copy(alpha = .94f)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("Split Only • ระบบจะสุ่มสัญญาณหลังเก็บท่าพร้อม", fontWeight = FontWeight.SemiBold)
            Text("ยืนเต็มตัว หันหน้าเข้ากล้อง → รักษาท่าพร้อม → เมื่อขึ้น “ทำ Split Step” ให้แยกเท้าและกลับสู่ท่าพร้อม", style = MaterialTheme.typography.bodySmall)
            splitState.peakExpansionRatio?.let { Text("ระยะกางเท้าสูงสุด: ${SplitStepSession.ratioText(it)}", color = MaterialTheme.colorScheme.primary) }
        }
    }
}

@Composable
private fun ReactionCueLayer(state: SplitVisualCueState, config: ReactionCueConfig, modifier: Modifier) {
    val color = when (state) {
        SplitVisualCueState.WAITING_RED -> androidx.compose.ui.graphics.Color.Red.copy(alpha = config.waitingOverlayAlpha)
        SplitVisualCueState.CUE_GREEN -> androidx.compose.ui.graphics.Color(0xFF12C96B).copy(alpha = config.cueOverlayAlpha)
        SplitVisualCueState.PREPARING -> androidx.compose.ui.graphics.Color.Black.copy(alpha = .10f)
        SplitVisualCueState.INVALID -> androidx.compose.ui.graphics.Color(0xFFFFB020).copy(alpha = .22f)
        else -> androidx.compose.ui.graphics.Color.Transparent
    }
    if (color.alpha == 0f) return
    Box(modifier.background(color), contentAlignment = Alignment.Center) {
        if (config.showCueText && (state == SplitVisualCueState.WAITING_RED || state == SplitVisualCueState.CUE_GREEN)) {
            Text(
                if (state == SplitVisualCueState.WAITING_RED) config.waitingText else config.cueText,
                style = MaterialTheme.typography.displayLarge,
                fontWeight = FontWeight.Black,
                color = androidx.compose.ui.graphics.Color.White,
                modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(androidx.compose.ui.graphics.Color.Black.copy(alpha = .34f)).padding(horizontal = 26.dp, vertical = 12.dp)
            )
        }
    }
}

@Composable
private fun SplitStepStatusPanel(state: SplitStepState, error: String?, onBack: () -> Unit, onTestSound: () -> Unit, modifier: Modifier) {
    Column(
        modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = .94f)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column { Text("Badminton Split Step", style = MaterialTheme.typography.titleLarge); Text(phaseLabel(state.phase), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) }
            Column(horizontalAlignment = Alignment.End) {
                OutlinedButton(onClick = onTestSound) { Text("Test sound") }
                OutlinedButton(onClick = onBack) { Text("Cancel") }
            }
        }
        Text(state.message)
        state.timeline.cueMs?.let { Text("Cue received • ${timelineText(state)}", style = MaterialTheme.typography.bodySmall) }
        val reaction = state.timeline.cueMs?.let { cue -> state.timeline.splitInitiationMs?.minus(cue) }
        reaction?.let { Text("เวลาเริ่มตอบสนอง $it มิลลิวินาที", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun SplitStepResultContent(result: SplitStepResult, invalid: Boolean, onTryAgain: () -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(if (invalid) "Split Step ยังไม่สมบูรณ์" else "ผลการฝึก Split Step", style = MaterialTheme.typography.headlineMedium)
        Text(result.score?.let { "$it / 100" } ?: "—", style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.primary)
        result.reactionStatus?.let { Text("สถานะ: ${reactionStatusText(it)}", color = MaterialTheme.colorScheme.error) }
        Text("Cue → เริ่มขยับ: ${SplitStepSession.durationText(result.cueToInitiationMs)}")
        result.cueTimestampMs?.let { Text("Cue timestamp: $it ms", style = MaterialTheme.typography.bodySmall) }
        result.movementTimestampMs?.let { Text("Movement timestamp: $it ms", style = MaterialTheme.typography.bodySmall) }
        Text("ระยะกางเท้าสูงสุด: ${SplitStepSession.ratioText(result.peakExpansionRatio)}")
        Text("Landing: ${if (result.estimatedLandingMs == null) "ยังประเมินไม่ได้" else "ประมาณจาก landmark"}")
        Text("Landing → กลับท่าพร้อม: ${SplitStepSession.durationText(result.recoveryMs)}")
        result.feedback.forEach { Text("• $it") }
        Spacer(Modifier.height(24.dp))
        Button(onClick = onTryAgain, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Try Again") }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Done") }
    }
}

private fun phaseLabel(phase: SplitStepPhase): String = when (phase) {
    SplitStepPhase.ACQUIRING_POSE, SplitStepPhase.VALIDATING_READY -> "ตรวจท่าพร้อม"
    SplitStepPhase.CAPTURING_BASELINE -> "กำลังเก็บ baseline"
    SplitStepPhase.ARMED -> "พร้อม รอสัญญาณ"
    SplitStepPhase.CUE_GIVEN -> "ทำ Split Step"
    SplitStepPhase.SPLIT_INITIATION, SplitStepPhase.SPLIT_EXPANSION -> "กำลังตรวจจับ Split"
    SplitStepPhase.ESTIMATED_LANDING -> "ตรวจจังหวะลงเท้า (โดยประมาณ)"
    SplitStepPhase.RECOVERY -> "กลับสู่ท่าพร้อม"
    SplitStepPhase.READY_RESTORED, SplitStepPhase.COMPLETED -> "เสร็จสิ้น"
    SplitStepPhase.DEPARTURE -> "ออกตัว"
    SplitStepPhase.INVALID -> "ติดตามไม่ต่อเนื่อง"
}

private fun timelineText(state: SplitStepState): String = when (state.phase) {
    SplitStepPhase.CUE_GIVEN -> "เริ่มเคลื่อนไหว"
    SplitStepPhase.SPLIT_INITIATION, SplitStepPhase.SPLIT_EXPANSION -> "แยกเท้า"
    SplitStepPhase.ESTIMATED_LANDING, SplitStepPhase.RECOVERY -> "กลับสู่ท่าพร้อม"
    else -> ""
}

private fun reactionStatusText(status: ReactionAttemptStatus) = when (status) {
    ReactionAttemptStatus.VALID -> "ปกติ"
    ReactionAttemptStatus.FALSE_START -> "ออกตัวก่อนสัญญาณ"
    ReactionAttemptStatus.NO_REACTION -> "ไม่พบการตอบสนอง"
    ReactionAttemptStatus.TRACKING_LOST -> "การติดตามขาดหาย"
    ReactionAttemptStatus.INVALID_START_POSE -> "ท่าเริ่มต้นไม่ถูกต้อง"
}
