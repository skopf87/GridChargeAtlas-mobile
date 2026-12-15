package de.gridchargeatlas.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.gridchargeatlas.app.AppViewModel
import de.gridchargeatlas.app.DataState
import de.gridchargeatlas.app.data.CompiledFilter
import de.gridchargeatlas.app.data.FLAG_24H
import de.gridchargeatlas.app.data.Near
import de.gridchargeatlas.app.data.Nearest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun NearbyScreen(vm: AppViewModel, ready: DataState.Ready, onRequestLocation: () -> Unit) {
    val store = ready.store
    val loc = vm.location
    var items by remember { mutableStateOf<List<Near>?>(null) }

    LaunchedEffect(loc, vm.filter, store) {
        items = null
        if (loc != null) items = withContext(Dispatchers.Default) { Nearest.find(store, CompiledFilter(store, vm.filter), loc.lat, loc.lon, 40) }
    }

    Column(Modifier.fillMaxSize()) {
        Text("In der Nähe", Modifier.padding(16.dp, 12.dp, 16.dp, 4.dp), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        FilterBar(vm)
        when {
            loc == null -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Mit deinem Standort zeigt die App die nächstgelegenen Ladestationen – passend zu den gewählten Filtern.")
                Text("Der Standort wird nur auf deinem Gerät ausgewertet und nicht übertragen.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = onRequestLocation, enabled = !vm.locating) { Text(if (vm.locating) "Standort wird ermittelt …" else "Standort verwenden") }
                vm.locationMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
            items == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            items!!.isEmpty() -> Text("Keine Station erfüllt alle Filter. Lockere die Filter oben.", Modifier.padding(16.dp))
            else -> LazyColumn(Modifier.fillMaxSize()) {
                item { Text("Die ${items!!.size} nächsten Stationen (Luftlinie, Stand Register ${Fmt.date(ready.meta.registerDate)}).", Modifier.padding(16.dp, 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(items!!, key = { it.index }) { n ->
                    val i = n.index
                    Row(
                        Modifier.fillMaxWidth().clickable { vm.showOnMap(store.latDeg(i), store.lonDeg(i), 17.0, i) }.padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(store.operatorName(i), maxLines = 1, fontWeight = FontWeight.Medium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                ClassPill(store.powerClass(i), store.kw[i])
                                Text("${store.pts[i]} LP" + if (store.has(i, FLAG_24H)) " · 24/7" else "", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Text(Fmt.km(n.distanceKm), style = MaterialTheme.typography.titleSmall)
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}
