package com.example.footworkai.components

import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

data class BottomItem(val route: String, val label: String, val icon: String)

val bottomItems = listOf(
    BottomItem("home", "Home", "⌂"), BottomItem("sports", "Training", "◈"),
    BottomItem("progress", "Progress", "↗"), BottomItem("profile", "Profile", "◯")
)

@Composable
fun BottomNavigationBar(currentRoute: String?, onNavigate: (String) -> Unit) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
        bottomItems.forEach { item ->
            NavigationBarItem(
                selected = currentRoute == item.route,
                onClick = { onNavigate(item.route) },
                icon = { Text(item.icon) },
                label = { Text(item.label) }
            )
        }
    }
}
