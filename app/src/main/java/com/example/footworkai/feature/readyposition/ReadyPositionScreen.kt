package com.example.footworkai.feature.readyposition

import android.os.SystemClock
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.footworkai.camera.CameraPreview
import kotlinx.coroutines.delay

@Composable
fun ReadyPositionScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val thresholds = remember { ReadyPositionThresholds() }
    val analyzer = remember { ReadyPositionAnalyzer(thresholds) }
    val session = remember { ReadyPositionSession(thresholds) }
    var source by remember { mutableStateOf<ReadyPositionPoseSource?>(null) }
    var phase by remember { mutableStateOf(ReadyPositionPhase.INSTRUCTION) }
    var evaluation by remember { mutableStateOf<ReadyPositionFrameEvaluation?>(null) }
    var stableSince by remember { mutableStateOf<Long?>(null) }
    var lostSince by remember { mutableStateOf<Long?>(null) }
    var remainingSeconds by remember { mutableIntStateOf((thresholds.assessmentDurationMs / 1_000).toInt()) }
    var countdownSecond by remember { mutableIntStateOf(3) }
    var result by remember { mutableStateOf<ReadyPositionResult?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    fun consumePose(pose: ReadyPositionPoseFrame) {
        val next = analyzer.evaluate(pose)
        evaluation = next
        if (next.poseQualityValid) {
            lostSince = null
            when (phase) {
                ReadyPositionPhase.INSTRUCTION -> {
                    val start = stableSince ?: pose.timestampMs.also { stableSince = it }
                    if (pose.timestampMs - start >= thresholds.preparationStableMs) phase = ReadyPositionPhase.COUNTDOWN
                }
                ReadyPositionPhase.ASSESSING -> session.record(next, pose.timestampMs)
                ReadyPositionPhase.PAUSED -> phase = ReadyPositionPhase.ASSESSING
                else -> Unit
            }
        } else {
            stableSince = null
            if (phase == ReadyPositionPhase.ASSESSING) session.record(null, pose.timestampMs)
        }
    }
    fun poseLost(timestamp: Long) {
        evaluation = analyzer.evaluate(emptyMap(), timestampMs = timestamp)
        stableSince = null
        if (phase == ReadyPositionPhase.ASSESSING) {
            session.record(null, timestamp)
            val start = lostSince ?: timestamp.also { lostSince = it }
            if (timestamp - start >= thresholds.poseLossPauseMs) phase = ReadyPositionPhase.PAUSED
        }
    }

    LaunchedEffect(Unit) {
        try {
            source = ReadyPositionPoseSource(context.applicationContext, ::consumePose, ::poseLost) { error = it.message ?: "Pose error" }
        } catch (throwable: Throwable) { error = throwable.message ?: "Pose initialization failed" }
    }
    DisposableEffect(Unit) { onDispose { source?.close() } }
    LaunchedEffect(phase) {
        if (phase == ReadyPositionPhase.COUNTDOWN) {
            for (value in 3 downTo 1) { countdownSecond = value; delay(1_000) }
            session.reset(); remainingSeconds = (thresholds.assessmentDurationMs / 1_000).toInt(); phase = ReadyPositionPhase.ASSESSING
        }
        if (phase == ReadyPositionPhase.ASSESSING) {
            while (phase == ReadyPositionPhase.ASSESSING && remainingSeconds > 0) {
                delay(1_000)
                remainingSeconds--
            }
            if (phase == ReadyPositionPhase.ASSESSING && remainingSeconds <= 0) {
                result = session.result(); phase = ReadyPositionPhase.RESULT
            }
        }
    }

    if (phase == ReadyPositionPhase.RESULT) {
        ReadyPositionResultContent(result ?: session.result(), onTryAgain = {
            session.reset(); result = null; evaluation = null; stableSince = null; phase = ReadyPositionPhase.INSTRUCTION
        }, onBack = onBack)
        return
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        CameraPreview(
            onFrame = { image: ImageProxy, transform -> source?.process(image, transform) ?: image.close() },
            modifier = Modifier.fillMaxSize(),
            onCameraError = { error = it.message ?: "Camera error" }
        )
        ReadyPositionOverlay(evaluation, Modifier.fillMaxSize())
        Column(
            Modifier.align(Alignment.TopCenter).padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = .92f)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("ตั้งท่าพื้นฐานให้ถูกต้อง", style = MaterialTheme.typography.titleLarge)
                Button(onClick = onBack) { Text("Cancel") }
            }
            Text(phaseText(phase, remainingSeconds), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            Text(setupOrFeedback(evaluation), color = MaterialTheme.colorScheme.onSurface)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        if (phase == ReadyPositionPhase.COUNTDOWN) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background.copy(alpha = .45f)), contentAlignment = Alignment.Center) {
                Text("$countdownSecond", style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.Bold)
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = .92f)).padding(14.dp)
        ) {
            Text("ยืนให้เห็นร่างกายครบทั้งตัว • หันหน้าเข้าหากล้อง • กางเท้าและงอเข่าเล็กน้อย • รักษาลำตัวให้สมดุล", style = MaterialTheme.typography.bodySmall)
            if (phase == ReadyPositionPhase.PAUSED) Button(onClick = { poseLost(SystemClock.uptimeMillis()) }, modifier = Modifier.fillMaxWidth()) { Text("กลับเข้ากล้องเพื่อทำต่อ") }
        }
    }
}

@Composable
private fun ReadyPositionResultContent(result: ReadyPositionResult, onTryAgain: () -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("ผลการตั้งท่าพื้นฐาน", style = MaterialTheme.typography.headlineMedium)
        Text(result.score?.let { "$it / 100" } ?: "—", style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.primary)
        Text("Valid tracking: ${result.validTrackingPercent}%")
        result.metricScores.forEach { (name, score) -> Text("$name: $score%") }
        result.feedback.forEach { Text("• $it") }
        Spacer(Modifier.weight(1f))
        Button(onClick = onTryAgain, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Try Again") }
        Button(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Done") }
    }
}

private fun phaseText(phase: ReadyPositionPhase, seconds: Int) = when (phase) {
    ReadyPositionPhase.INSTRUCTION -> "จัดท่าให้กล้องเห็นครบ ระบบจะเริ่มนับถอยหลังอัตโนมัติ"
    ReadyPositionPhase.COUNTDOWN -> "3  2  1  เริ่ม"
    ReadyPositionPhase.ASSESSING -> "ประเมินท่า: 00:${seconds.toString().padStart(2, '0')}"
    ReadyPositionPhase.PAUSED -> "หยุดชั่วคราว: กลับเข้ากล้องเพื่อทำต่อ"
    ReadyPositionPhase.RESULT -> ""
}

private fun setupOrFeedback(evaluation: ReadyPositionFrameEvaluation?): String {
    evaluation?.setupMessage?.let { return it }
    val data = evaluation ?: return "ยืนให้เห็นร่างกายครบทั้งตัว"
    fun active(metric: MetricEvaluation) = metric.status != ReadyMetricStatus.GOOD && metric.status != ReadyMetricStatus.UNAVAILABLE
    return when {
        active(data.balance) -> "ลงน้ำหนักให้อยู่กึ่งกลางระหว่างเท้าทั้งสองข้าง"
        data.stanceWidth.status == ReadyMetricStatus.TOO_LOW -> "กางเท้าเพิ่มอีกเล็กน้อย"
        data.stanceWidth.status == ReadyMetricStatus.TOO_HIGH -> "หุบเท้าเข้ามาเล็กน้อย"
        data.leftKnee.status == ReadyMetricStatus.TOO_HIGH -> "งอเข่าซ้ายเพิ่มเล็กน้อย"
        data.leftKnee.status == ReadyMetricStatus.TOO_LOW -> "ยืดเข่าซ้ายขึ้นเล็กน้อย"
        data.rightKnee.status == ReadyMetricStatus.TOO_HIGH -> "งอเข่าขวาเพิ่มเล็กน้อย"
        data.rightKnee.status == ReadyMetricStatus.TOO_LOW -> "ยืดเข่าขวาขึ้นเล็กน้อย"
        active(data.kneeSymmetry) -> "ปรับระดับการงอเข่าซ้ายและขวาให้ใกล้เคียงกัน"
        data.bodyLean.status == ReadyMetricStatus.TOO_LOW -> "ปรับลำตัวกลับมาทางขวา"
        data.bodyLean.status == ReadyMetricStatus.TOO_HIGH -> "ปรับลำตัวกลับมาทางซ้าย"
        else -> "ท่าพร้อมดี รักษาตำแหน่งนี้ไว้"
    }
}
