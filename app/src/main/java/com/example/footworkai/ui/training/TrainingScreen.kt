package com.example.footworkai.ui.training

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.footworkai.components.TrainingCard
import com.example.footworkai.model.badmintonTrainings

@Composable
fun TrainingScreen(onBodyPosition: () -> Unit = {}, onSplitStep: () -> Unit = {}, onContinuousSplit: () -> Unit = {}, modifier: Modifier = Modifier) {
    val grouped = badmintonTrainings.groupBy { it.difficulty }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Badminton Training", style = MaterialTheme.typography.headlineMedium)
        Text("Build fast, controlled court movement.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = onBodyPosition, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Body Position") }
        Button(onClick = onSplitStep, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Split Step Assessment") }
        Button(onClick = onContinuousSplit, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Continuous Split Step") }
        listOf("Beginner", "Intermediate", "Advanced").forEach { level ->
            Text(level, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
            grouped[level].orEmpty().forEach { training ->
                TrainingCard(training, onStart = when (training.title) {
                    "Ready Position" -> onBodyPosition
                    "Split Step Basics" -> onSplitStep
                    else -> ({})
                })
            }
        }
    }
}
