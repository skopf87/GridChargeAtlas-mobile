package de.gridchargeatlas.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.gridchargeatlas.app.AppViewModel
import de.gridchargeatlas.app.DataState
import de.gridchargeatlas.app.data.Kreis

enum class KreisSort(val label: String, val unit: String, val value: (Kreis) -> Double?, val descending: Boolean) {
    POINTS("Ladepunkte je 100.000 EW", "LP je 100.000 EW", { it.pointsPer100k }, true),
    KW("kW je 1.000 EW", "kW je 1.000 EW", { it.kwPer1000 }, true),
    FAST("Schnelllader je 100.000 EW", "Schnelllader je 100.000 EW", { it.fastPer100k }, true),
    INHAB("Einwohner je Ladepunkt (weniger = besser)", "EW je Ladepunkt", { it.inhabitantsPerPoint }, false),
    STATIONS("Stationen gesamt", "Stationen", { it.stations.toDouble() }, true)
}

@Composable
fun KreiseScreen(vm: AppViewModel, ready: DataState.Ready) {
    var sort by rememberSaveable { mutableStateOf(KreisSort.POINTS) }
    var query by rememberSaveable { mutableStateOf("") }
    var open by remember { mutableStateOf<Kreis?>(null) }

    val rows = remember(sort, query, ready) {
        val q = query.trim().lowercase()
        val base = ready.kreise.filter { q.isEmpty() || it.label.lowercase().contains(q) || it.state.lowercase().contains(q) }
            .mapNotNull { k -> sort.value(k)?.let { k to it } }
        if (sort.descending) base.sortedByDescending { it.second } else base.sortedBy { it.second }
    }

    Column(Modifier.fillMaxSize()) {
        Text("Kreise im Vergleich", Modifier.padding(16.dp, 12.dp, 16.dp, 4.dp), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), singleLine = true, label = { Text("Kreis oder Bundesland suchen") })
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(KreisSort.entries) { s -> FilterChip(selected = s == sort, onClick = { sort = s }, label = { Text(s.label) }) }
        }
        Text("Angebot je Einwohner, nicht Bedarf. Einwohner: Destatis, Register: ${Fmt.date(ready.meta.registerDate)}.", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (rows.isEmpty()) Text("Kein Kreis gefunden.", Modifier.padding(16.dp))
        LazyColumn(Modifier.fillMaxSize()) {
            items(rows.size, key = { rows[it].first.ags }) { idx ->
                val (k, v) = rows[idx]
                Row(Modifier.fillMaxWidth().clickable { open = k }.padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${idx + 1}", Modifier.padding(end = 4.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(Modifier.weight(1f)) {
                        Text(k.label, fontWeight = FontWeight.Medium, maxLines = 1)
                        Text("${k.state} · ${Fmt.int(k.stations)} Stationen", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(if (sort == KreisSort.STATIONS) Fmt.int(k.stations) else Fmt.dec(v), style = MaterialTheme.typography.titleSmall)
                        Text(sort.unit, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                HorizontalDivider()
            }
        }
    }

    open?.let { k ->
        AlertDialog(
            onDismissRequest = { open = null },
            title = { Text(k.label) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(k.state, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Einwohner: ${k.population?.let { Fmt.int(it) } ?: "–"}")
                    Text("Stationen: ${Fmt.int(k.stations)} · Ladepunkte: ${Fmt.int(k.chargePoints)}")
                    Text("AC ${Fmt.int(k.ac)} · DC ${Fmt.int(k.dc)} · HPC ${Fmt.int(k.hpc)} · 24/7 ${Fmt.int(k.always)}")
                    Text("Installierte Leistung: ${Fmt.int(k.installedKw)} kW")
                    Text("Ladepunkte je 100.000 EW: ${k.pointsPer100k?.let { Fmt.dec(it) } ?: "–"}")
                    Text("kW je 1.000 EW: ${k.kwPer1000?.let { Fmt.dec(it) } ?: "–"}")
                    Text("Einwohner je Ladepunkt: ${k.inhabitantsPerPoint?.let { Fmt.dec(it) } ?: "–"}")
                    if (k.topOperators.isNotEmpty()) Text("Größte Betreiber: " + k.topOperators.take(3).joinToString { "${it.first} (${it.second})" }, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { vm.showOnMap(k.lat, k.lon, 10.0); open = null }) { Text("Auf der Karte") } },
            dismissButton = { TextButton(onClick = { open = null }) { Text("Schließen") } }
        )
    }
}
