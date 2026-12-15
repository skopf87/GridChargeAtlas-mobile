package de.gridchargeatlas.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.gridchargeatlas.app.AppViewModel
import de.gridchargeatlas.app.data.DataMeta
import de.gridchargeatlas.app.data.FLAG_24H
import de.gridchargeatlas.app.data.FLAG_CUSTOMERS
import de.gridchargeatlas.app.data.FLAG_OPEN
import de.gridchargeatlas.app.data.Geo
import de.gridchargeatlas.app.data.PowerClass
import de.gridchargeatlas.app.data.KW_BANDS
import de.gridchargeatlas.app.data.StationFilter
import de.gridchargeatlas.app.data.StationStore
import de.gridchargeatlas.app.DataState

fun classColor(c: PowerClass) = when (c) { PowerClass.AC -> ClassAc; PowerClass.DC -> ClassDc; PowerClass.HPC -> ClassHpc }

@Composable
fun FilterBar(vm: AppViewModel, modifier: Modifier = Modifier) {
    val f = vm.filter
    val store = (vm.data as? DataState.Ready)?.store
    var operatorDialog by remember { mutableStateOf(false) }
    var kwDialog by remember { mutableStateOf(false) }
    LazyRow(modifier, contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PowerClass.entries.forEach { c ->
            item(c.name) {
                FilterChip(
                    selected = c in f.classes,
                    onClick = { vm.filter = f.copy(classes = if (c in f.classes) f.classes - c else f.classes + c) },
                    label = { Text(c.short) },
                    leadingIcon = { Box(Modifier.padding(start = 4.dp).background(classColor(c), RoundedCornerShape(50)).padding(5.dp)) }
                )
            }
        }
        item("kw") {
            FilterChip(
                selected = f.kwBands.isNotEmpty(), onClick = { kwDialog = true },
                label = { Text(when (f.kwBands.size) { 0 -> "Leistung (kW)"; 1 -> KW_BANDS[f.kwBands.first()].label; else -> "Leistung: ${f.kwBands.size} Stufen" }) }
            )
        }
        item("24") { FilterChip(selected = f.only24h, onClick = { vm.filter = f.copy(only24h = !f.only24h) }, label = { Text("24/7") }) }
        item("open") { FilterChip(selected = f.openAccess, onClick = { vm.filter = f.copy(openAccess = !f.openAccess) }, label = { Text("Frei zugänglich") }) }
        item("op") {
            FilterChip(
                selected = f.operators.isNotEmpty(), onClick = { operatorDialog = true },
                label = {
                    Text(when {
                        f.operators.isEmpty() -> "Betreiber"
                        f.operators.size == 1 -> store?.operators?.getOrNull(f.operators.first()) ?: "Betreiber"
                        else -> "Betreiber: ${f.operators.size}"
                    }, maxLines = 1)
                }
            )
        }
        if (f.isActive) item("reset") { TextButton(onClick = { vm.filter = StationFilter() }) { Text("Zurücksetzen") } }
    }
    if (kwDialog && store != null) KwDialog(store, f.kwBands, onDismiss = { kwDialog = false }) { vm.filter = f.copy(kwBands = it); kwDialog = false }
    if (operatorDialog && store != null) OperatorDialog(store, f.operators, onDismiss = { operatorDialog = false }) { vm.filter = f.copy(operators = it); operatorDialog = false }
}

/** Mehrfachauswahl der Leistungsstufen; hinter jeder Stufe steht die Zahl aller Stationen dieser Stufe. */
@Composable
private fun KwDialog(store: StationStore, selected: Set<Int>, onDismiss: () -> Unit, onApply: (Set<Int>) -> Unit) {
    var sel by remember { mutableStateOf(selected) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ladeleistung") },
        text = {
            Column {
                Text("Höchste Leistung der Station. Mehrere Stufen sind kombinierbar.", style = MaterialTheme.typography.bodySmall)
                KW_BANDS.forEachIndexed { i, b ->
                    Row(Modifier.fillMaxWidth().clickable { sel = if (i in sel) sel - i else sel + i }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(i in sel, { sel = if (i in sel) sel - i else sel + i })
                        Text(b.label, Modifier.weight(1f))
                        Text(Fmt.int(store.bandCounts[i]), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onApply(sel) }) { Text("Anwenden") } },
        dismissButton = { TextButton(onClick = { onApply(emptySet()) }) { Text("Löschen") } }
    )
}

/** Betreiberauswahl: gewählte Betreiber oben, darunter die größten bzw. die Suchtreffer mit Stationszahl. */
@Composable
private fun OperatorDialog(store: StationStore, selected: Set<Int>, onDismiss: () -> Unit, onApply: (Set<Int>) -> Unit) {
    var sel by remember { mutableStateOf(selected) }
    var query by remember { mutableStateOf("") }
    val results = remember(query) { store.searchOperators(query, 40) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Betreiber wählen") },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, singleLine = true, label = { Text("Betreiber suchen, z. B. Stadtwerke") }, modifier = Modifier.fillMaxWidth())
                if (sel.isNotEmpty()) {
                    Text("Ausgewählt", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 8.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        sel.forEach { i -> FilterChip(selected = true, onClick = { sel = sel - i }, label = { Text("${store.operators[i]} ✕", maxLines = 1) }) }
                    }
                }
                Text(if (query.isBlank()) "Größte Betreiber (nach Stationen)" else "${results.size} Treffer", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
                if (results.isEmpty()) Text("Kein Betreiber mit „$query“.", style = MaterialTheme.typography.bodyMedium)
                LazyColumn(Modifier.heightIn(max = 300.dp)) {
                    items(results, key = { it.index }) { o ->
                        Row(Modifier.fillMaxWidth().clickable { sel = if (o.index in sel) sel - o.index else sel + o.index }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(o.index in sel, { sel = if (o.index in sel) sel - o.index else sel + o.index })
                            Text(o.name, Modifier.weight(1f), maxLines = 2)
                            Text(Fmt.int(o.count), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onApply(sel) }) { Text("Anwenden") } },
        dismissButton = { TextButton(onClick = { onApply(emptySet()) }) { Text("Löschen") } }
    )
}

@Composable
fun ClassPill(c: PowerClass, kw: Int) {
    Text(
        "${c.short} · ${Fmt.int(kw)} kW", color = Color.White, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.background(classColor(c), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp),
        style = MaterialTheme.typography.labelLarge
    )
}

fun stationDescription(store: StationStore, i: Int) = "${store.operatorName(i)} – ${store.powerClass(i).short} ${store.kw[i]} kW, ${store.pts[i]} Ladepunkte"

fun openRoute(ctx: Context, store: StationStore, i: Int) {
    val q = "${store.latDeg(i)},${store.lonDeg(i)}"
    val uri = Uri.parse("geo:$q?q=$q(${Uri.encode("Ladestation " + store.operatorName(i))})")
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { Toast.makeText(ctx, "Keine Karten-App gefunden.", Toast.LENGTH_SHORT).show() }
}

fun shareStation(ctx: Context, store: StationStore, i: Int) {
    val text = stationDescription(store, i) + "\nhttps://www.openstreetmap.org/?mlat=${store.latDeg(i)}&mlon=${store.lonDeg(i)}#map=18/${store.latDeg(i)}/${store.lonDeg(i)}"
    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Station teilen").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
fun StationDetails(store: StationStore, meta: DataMeta, i: Int, from: Pair<Double, Double>?, modifier: Modifier = Modifier, onClose: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    Column(modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            ClassPill(store.powerClass(i), store.kw[i])
            if (onClose != null) TextButton(onClick = onClose) { Text("Schließen") }
        }
        Text(store.operatorName(i), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        val access = when {
            store.has(i, FLAG_CUSTOMERS) -> "Nur für Kunden"
            store.has(i, FLAG_OPEN) -> "Frei zugänglich"
            else -> "Zugang laut Register unbekannt"
        }
        Text(
            "${store.pts[i]} Ladepunkt${if (store.pts[i] == 1) "" else "e"} · $access" + if (store.has(i, FLAG_24H)) " · 24/7" else "",
            style = MaterialTheme.typography.bodyMedium
        )
        if (from != null) Text("Entfernung: ${Fmt.km(Geo.haversineKm(from.first, from.second, store.latDeg(i), store.lonDeg(i)))} (Luftlinie)", style = MaterialTheme.typography.bodyMedium)
        Text("Quelle: Bundesnetzagentur-Ladesäulenregister, Stand ${Fmt.date(meta.registerDate)}. Details wie Preise oder Echtzeit-Belegung sind darin nicht enthalten.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { openRoute(ctx, store, i) }) { Text("Route") }
            OutlinedButton(onClick = { shareStation(ctx, store, i) }) { Text("Teilen") }
        }
    }
}
