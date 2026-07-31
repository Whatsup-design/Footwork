package com.example.footworkai.ui.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.footworkai.components.ScoreCard

@Composable
fun ProgressScreen(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Text("Progress", style = MaterialTheme.typography.headlineMedium)
        Text("Weekly Progress", style = MaterialTheme.typography.titleLarge)
        Row(Modifier.fillMaxWidth().height(180.dp).background(MaterialTheme.colorScheme.surface, RoundedCornerShape(20.dp)).padding(18.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
            ProgressBar("Mon", 70, Modifier.weight(1f))
            ProgressBar("Wed", 78, Modifier.weight(1f))
            ProgressBar("Fri", 85, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth()) {
            ScoreCard("Average Score", "78", Modifier.weight(1f))
            androidx.compose.foundation.layout.Spacer(Modifier.width(12.dp))
            ScoreCard("Streak", "4 days", Modifier.weight(1f))
        }
        ScoreCard("Total Sessions", "12", Modifier.fillMaxWidth())
    }
}

@Composable
private fun ProgressBar(label: String, value: Int, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
        Text("$value", style = MaterialTheme.typography.labelLarge)
        androidx.compose.foundation.layout.Spacer(Modifier.height(7.dp))
        androidx.compose.foundation.layout.Box(Modifier.width(34.dp).height((value * 1.1f).dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)))
        androidx.compose.foundation.layout.Spacer(Modifier.height(8.dp))
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
