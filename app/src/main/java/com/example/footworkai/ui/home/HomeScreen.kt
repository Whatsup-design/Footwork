package com.example.footworkai.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.footworkai.components.ScoreCard
import com.example.footworkai.components.ScoreRow

@Composable
fun HomeScreen(onStartTraining: () -> Unit, onCameraTest: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Column {
            Text("Good morning, Athlete", style = MaterialTheme.typography.headlineMedium)
            Text("Beginner  •  Keep building your foundation", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(24.dp)).padding(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("TODAY'S TRAINING", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
            Text("Badminton Footwork", style = MaterialTheme.typography.titleLarge)
            Text("Split Step • Direction Change • Recovery", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("10 minutes", style = MaterialTheme.typography.bodyMedium)
            Button(onClick = onStartTraining, modifier = Modifier.fillMaxWidth()) { Text("Start Training") }
        }
        Text("Your progress", style = MaterialTheme.typography.titleLarge)
        ScoreCard("Footwork Score", "85 / 100", Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth()) {
            ScoreCard("Reaction", "82", Modifier.weight(1f))
            Spacer(Modifier.width(10.dp))
            ScoreCard("Balance", "88", Modifier.weight(1f))
            Spacer(Modifier.width(10.dp))
            ScoreCard("Speed", "84", Modifier.weight(1f))
        }
        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, RoundedCornerShape(20.dp)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Recent activity", style = MaterialTheme.typography.titleMedium)
            ScoreRow("Split Step Training", "+5")
            Text("Yesterday", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(20.dp)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Camera Skeleton Test", style = MaterialTheme.typography.titleMedium)
            Text("Test MediaPipe pose tracking only — no score or training timer.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = onCameraTest, modifier = Modifier.fillMaxWidth()) { Text("Open Camera Test") }
        }
        Spacer(Modifier.height(8.dp))
    }
}
