package de.gridchargeatlas.app

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import de.gridchargeatlas.app.ui.AtlasTheme
import de.gridchargeatlas.app.ui.InfoScreen
import de.gridchargeatlas.app.ui.KreiseScreen
import de.gridchargeatlas.app.ui.MapScreen
import de.gridchargeatlas.app.ui.NearbyScreen

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AtlasTheme { AppRoot(vm) } }
    }
}

private val TABS = listOf("Karte", "In der Nähe", "Kreise", "Info")

@Composable
fun AppRoot(vm: AppViewModel) {
    val ctx = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) vm.locate(ctx, centerMap = vm.tab == 0)
        else vm.locationMessage = "Ohne Standortfreigabe kann die App keine Stationen in deiner Nähe anzeigen. Du kannst die Karte trotzdem frei nutzen."
    }
    val requestLocation = {
        if (LocationHelper.hasPermission(ctx)) vm.locate(ctx, centerMap = vm.tab == 0)
        else permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
    Scaffold(
        bottomBar = {
            NavigationBar {
                TABS.forEachIndexed { i, label ->
                    NavigationBarItem(
                        selected = vm.tab == i, onClick = { vm.tab = i }, label = { Text(label) },
                        icon = { Icon(when (i) { 0 -> Icons.Filled.Place; 1 -> Icons.Filled.LocationOn; 2 -> Icons.AutoMirrored.Filled.List; else -> Icons.Filled.Info }, contentDescription = null) }
                    )
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (val d = vm.data) {
                DataState.Loading -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
                    CircularProgressIndicator(); Text("Lade 120.000 Stationen …", Modifier.padding(top = 16.dp))
                }
                is DataState.Failed -> Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
                    Text("Die Daten konnten nicht geladen werden.", style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
                    Text(d.message, Modifier.padding(top = 8.dp))
                }
                is DataState.Ready -> when (vm.tab) {
                    0 -> MapScreen(vm, d, requestLocation)
                    1 -> NearbyScreen(vm, d, requestLocation)
                    2 -> KreiseScreen(vm, d)
                    else -> InfoScreen(d)
                }
            }
        }
    }
}
