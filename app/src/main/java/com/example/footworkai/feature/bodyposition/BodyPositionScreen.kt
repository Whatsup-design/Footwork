package com.example.footworkai.feature.bodyposition

import android.app.Activity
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.footworkai.camera.CameraPreview
import com.example.footworkai.pose.PoseDetector
import com.example.footworkai.pose.PoseOverlay
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import kotlinx.coroutines.delay

@Composable
fun BodyPositionScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val viewModel = remember { BodyPositionViewModel() }
    val state = viewModel.state
    var detector by remember { mutableStateOf<PoseDetector?>(null) }

    // Camera mode owns the whole display; restore system bars when leaving it.
    DisposableEffect(Unit) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }

    LaunchedEffect(Unit) {
        try {
            detector = PoseDetector(
                context = context,
                onLandmarks = viewModel::onPose,
                onNoPose = viewModel::onNoPose,
                onError = { error -> viewModel.setError(error.message ?: "Pose detection error") }
            )
        } catch (_: Throwable) { /* The visible state reports a missing model or setup issue. */ }
    }
    // The detector is screen-scoped. Using detector as the key closed the new instance when
    // initialization changed state from null to ready.
    DisposableEffect(Unit) { onDispose { detector?.close() } }
    LaunchedEffect(state.phase) {
        when (state.phase) {
            BodyPositionPhase.COUNTDOWN -> {
                repeat(3) { delay(1_000); viewModel.nextCountdown() }
                viewModel.beginMeasurement()
            }
            BodyPositionPhase.MEASURING -> {
                repeat(20) { delay(1_000); viewModel.tickMeasurement() }
                viewModel.finish()
            }
            else -> Unit
        }
    }

    if (state.phase == BodyPositionPhase.FINISHED) {
        ResultContent(state.score ?: ReadyPositionScore(0, 0, 0, 0, 0, 0), state.feedback, onBack)
    } else {
        CameraContent(state, detector, viewModel, onBack)
    }
}

@Composable
private fun CameraContent(state: BodyPositionUiState, detector: PoseDetector?, viewModel: BodyPositionViewModel, onBack: () -> Unit) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        CameraPreview(
            onFrame = { image: ImageProxy, transform ->
                val activeDetector = detector
                if (activeDetector != null && transform != null) {
                    activeDetector.process(image, transform)
                } else {
                    image.close()
                }
            },
            modifier = Modifier.fillMaxSize()
        )
        // This comes after CameraPreview, so the Compose canvas stays above the preview surface.
        PoseOverlay(state.landmarks, Modifier.fillMaxSize())

        Row(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(16.dp)
                .clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surface.copy(alpha = .92f)).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(onClick = onBack) { Text("Back") }
            Text("Ready Position", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(start = 12.dp))
            Spacer(Modifier.weight(1f))
            Text(
                if (state.phase == BodyPositionPhase.MEASURING) "00:${state.remainingSeconds.toString().padStart(2, '0')}" else "LIVE",
            color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
        }

        Text(
            if (state.landmarks == null) "Move your full body into view" else "Tracking 8 body landmarks",
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 82.dp)
                .clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface.copy(alpha = .90f)).padding(horizontal = 10.dp, vertical = 6.dp)
        )

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(16.dp)
                .clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.background.copy(alpha = .88f)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Live Metrics", style = MaterialTheme.typography.titleMedium)
            MetricsGrid(state.metrics)
            if (state.error != null) Text(state.error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            Text(
                when {
                    state.phase == BodyPositionPhase.MEASURING -> "Hold your position"
                    state.landmarks == null -> "Wait until your full body is detected"
                    else -> "Ready when you are"
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = viewModel::startCountdown,
                enabled = state.phase == BodyPositionPhase.READY && state.landmarks != null,
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) { Text("Start") }
        }

        if (state.phase == BodyPositionPhase.COUNTDOWN) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background.copy(alpha = .55f)), contentAlignment = Alignment.Center) {
                Text(if (state.remainingSeconds > 0) "${state.remainingSeconds}" else "GO", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun MetricsGrid(metrics: BodyPositionMetrics?) {
    val values = metrics?.values.orEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        values.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { MetricCard(it, Modifier.weight(1f)) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        if (values.isEmpty()) Text("Move into frame to detect your posture.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MetricCard(metric: MetricValue, modifier: Modifier) {
    Column(modifier.background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp)).padding(12.dp)) {
        Text(metric.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(metric.value, style = MaterialTheme.typography.titleMedium, color = metric.status.color())
        Text(metric.status.name, style = MaterialTheme.typography.labelSmall, color = metric.status.color())
    }
}

@Composable
private fun ResultContent(score: ReadyPositionScore, feedback: List<String>, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.size(24.dp))
        Text("Ready Position Result", style = MaterialTheme.typography.headlineMedium)
        Text("${score.overallScore} / 10", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.primary)
        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, RoundedCornerShape(20.dp)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ResultRow("Knee Position", score.kneeScore)
            ResultRow("Balance", score.balanceScore)
            ResultRow("Hip Height", score.hipScore)
            ResultRow("Body Lean", score.leanScore)
            ResultRow("Consistency", score.consistencyScore)
        }
        feedback.forEach { Text("• $it", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Spacer(Modifier.weight(1f))
        Button(onClick = onBack, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Done") }
    }
}

@Composable
private fun ResultRow(name: String, score: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(name); Text("$score / 10", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) }
}
