package de.gridchargeatlas.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.gridchargeatlas.app.DataState

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
fun InfoScreen(ready: DataState.Ready) {
    val ctx = LocalContext.current
    val m = ready.meta
    val version = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "?"
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Info & Datenstand", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Section("Datenstand in dieser App-Version") {
            Text("Ladesäulenregister der Bundesnetzagentur, Stand ${Fmt.date(m.registerDate)}.")
            Text("${Fmt.int(m.stations)} Stationen mit ${Fmt.int(m.chargePoints)} Ladepunkten im Register; ${Fmt.int(m.onMap)} davon mit plausibler Position in der Karte. ${Fmt.int(m.notOnMap)} Stationen haben unplausible Koordinaten und erscheinen nicht auf der Karte.")
            Text("Die Daten sind fest in der App enthalten (Offline-Betrieb). Sie werden nur mit einem App-Update aktualisiert – die App fragt keine Live-Daten ab. Echtzeit-Belegung und Preise enthält das Register nicht.", style = MaterialTheme.typography.bodySmall)
        }
        Section("Quellen") {
            m.sources.forEach { s ->
                val state = when (s.status) { "not-included" -> "nicht enthalten"; "live" -> "live (nur Web-Version)"; else -> s.date?.let { "Stand ${Fmt.date(it)}" } ?: "eingebunden" }
                Text("• ${s.name} – $state" + (s.note?.let { "\n  $it" } ?: ""), style = MaterialTheme.typography.bodySmall)
            }
        }
        Section("Methodik") {
            Text("Leistungsklassen nach höchster Steckerleistung: AC unter 50 kW, DC 50–249 kW, HPC ab 250 kW.")
            Text("Kreiskennzahlen zeigen das Angebot je Einwohner, nicht den Bedarf. Entfernungen sind Luftlinie.", style = MaterialTheme.typography.bodySmall)
        }
        Section("Datenschutz") {
            Text("Keine Konten, kein Tracking, keine Werbung. Dein Standort wird nur lokal verwendet und nie übertragen.")
            Text("Die Hintergrundkarte lädt Kacheln von tile.openstreetmap.org; dabei wird deine IP-Adresse an die OpenStreetMap Foundation übertragen. © OpenStreetMap-Mitwirkende (ODbL).", style = MaterialTheme.typography.bodySmall)
        }
        Text("GridCharge Atlas für Android · Version $version", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
