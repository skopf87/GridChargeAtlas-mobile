package de.gridchargeatlas.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val ClassAc = Color(0xFF3B8E78)
val ClassDc = Color(0xFFE08A1E)
val ClassHpc = Color(0xFF8E3BA8)

private val Scheme = lightColorScheme(
    primary = Color(0xFF0F6B4F), onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEBDD), onPrimaryContainer = Color(0xFF062E22),
    secondaryContainer = Color(0xFFDDEBE4), surface = Color(0xFFF7FAF8), background = Color(0xFFF7FAF8)
)

@Composable
fun AtlasTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = Scheme, content = content)
