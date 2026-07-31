package com.example.footworkai.ui.training

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun SportSelectionScreen(onBadmintonSelected: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Choose Your Training", style = MaterialTheme.typography.headlineMedium)
        Text("Pick a sport and sharpen the moves that matter.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        SportCard("🏸", "Badminton", "Split Step • Direction Change • Recovery", false, onBadmintonSelected)
        SportCard("🏀", "Basketball", "Foot speed and court agility", true, {})
        SportCard("🏐", "Volleyball", "Explosive position movement", true, {})
        SportCard("⚽", "Football", "Fast changes of direction", true, {})
    }
}

@Composable
private fun SportCard(icon: String, title: String, detail: String, comingSoon: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, RoundedCornerShape(20.dp)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(icon, style = MaterialTheme.typography.headlineMedium)
            Column(Modifier.padding(start = 14.dp).weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (comingSoon) OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) { Text("Coming Soon") }
        else Button(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text("Start") }
    }
}
