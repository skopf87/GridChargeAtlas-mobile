package de.gridchargeatlas.app.ui

import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import de.gridchargeatlas.app.AppViewModel
import de.gridchargeatlas.app.Camera
import de.gridchargeatlas.app.DataState
import de.gridchargeatlas.app.Selection
import de.gridchargeatlas.app.data.Clusterer
import de.gridchargeatlas.app.data.CompiledFilter
import de.gridchargeatlas.app.map.ClusterOverlay
import de.gridchargeatlas.app.map.LocationOverlay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import java.io.File

private fun configureOsmdroid(ctx: android.content.Context) {
    val c = Configuration.getInstance()
    c.userAgentValue = "${ctx.packageName}/2.0 (GridCharge Atlas Android)"
    val base = File(ctx.cacheDir, "osmdroid").apply { mkdirs() }
    c.osmdroidBasePath = base
    c.osmdroidTileCache = File(base, "tiles").apply { mkdirs() }
}

@Composable
fun MapScreen(vm: AppViewModel, ready: DataState.Ready, onRequestLocation: () -> Unit) {
    val ctx = LocalContext.current
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    val store = ready.store

    val compiled = remember(store, vm.filter) { CompiledFilter(store, vm.filter) }
    val compiledState = rememberUpdatedState(compiled)
    val mapHolder = remember { arrayOfNulls<MapView>(1) }
    val jobHolder = remember { arrayOfNulls<Job>(1) }
    val inView = remember { mutableIntStateOf(0) }
    val overlay = remember { ClusterOverlay(density, store) }
    val locationOverlay = remember { LocationOverlay(density) }

    val recompute = remember {
        {
            val mv = mapHolder[0]
            if (mv != null && mv.width > 0) {
                val bb = mv.boundingBox; val zoom = mv.zoomLevelDouble; val f = compiledState.value
                // Rasterzelle = 52 dp, unabhängig von Bildschirmdichte und Kachelskalierung
                val cellDeg = (bb.lonEast - bb.lonWest) / mv.width * 52.0 * density
                jobHolder[0]?.cancel()
                jobHolder[0] = scope.launch {
                    delay(30)
                    val r = withContext(Dispatchers.Default) { Clusterer.cluster(store, f, bb.latSouth, bb.lonWest, bb.latNorth, bb.lonEast, zoom, cellDeg = cellDeg) }
                    overlay.clusters = r.clusters
                    inView.intValue = r.totalInView
                    mv.invalidate()
                }
            }
        }
    }

    LaunchedEffect(compiled) { recompute() }
    LaunchedEffect(vm.location) {
        locationOverlay.location = vm.location?.let { GeoPoint(it.lat, it.lon) }
        mapHolder[0]?.invalidate()
    }
    LaunchedEffect(vm.selection) {
        overlay.highlighted = (vm.selection as? Selection.Station)?.index ?: -1
        mapHolder[0]?.invalidate()
    }
    LaunchedEffect(vm.focus) {
        val f = vm.focus ?: return@LaunchedEffect
        mapHolder[0]?.controller?.animateTo(GeoPoint(f.lat, f.lon), f.zoom, 400L)
        vm.focus = null
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, e ->
            when (e) { Lifecycle.Event.ON_RESUME -> mapHolder[0]?.onResume(); Lifecycle.Event.ON_PAUSE -> mapHolder[0]?.onPause(); else -> Unit }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(Unit) {
        onDispose {
            mapHolder[0]?.let { mv ->
                vm.camera = Camera(mv.mapCenter.latitude, mv.mapCenter.longitude, mv.zoomLevelDouble)
                mv.onDetach()
            }
            mapHolder[0] = null
            jobHolder[0]?.cancel()
        }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { c ->
                configureOsmdroid(c)
                MapView(c).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    setTileSource(TileSourceFactory.MAPNIK)
                    setMultiTouchControls(true)
                    zoomController.setVisibility(CustomZoomButtonsController.Visibility.SHOW_AND_FADEOUT)
                    minZoomLevel = 4.5; maxZoomLevel = 19.0
                    isTilesScaledToDpi = true
                    controller.setZoom(vm.camera.zoom)
                    controller.setCenter(GeoPoint(vm.camera.lat, vm.camera.lon))
                    overlays.add(overlay); overlays.add(locationOverlay)
                    overlay.onTap = { cl, mv ->
                        if (cl.count == 1 && cl.members != null) vm.selection = Selection.Station(cl.members[0])
                        else if (mv.zoomLevelDouble < 17.0) mv.controller.animateTo(GeoPoint(cl.lat, cl.lon), (mv.zoomLevelDouble + 2.0).coerceAtMost(19.0), 350L)
                        else if (cl.members != null) vm.selection = Selection.Group(cl.members)
                        else mv.controller.animateTo(GeoPoint(cl.lat, cl.lon), 19.0, 350L)
                    }
                    overlay.onTapEmpty = { vm.selection = null }
                    addMapListener(object : org.osmdroid.events.MapListener {
                        override fun onScroll(event: org.osmdroid.events.ScrollEvent?): Boolean { recompute(); return false }
                        override fun onZoom(event: org.osmdroid.events.ZoomEvent?): Boolean { recompute(); return false }
                    })
                    addOnFirstLayoutListener { _, _, _, _, _ -> recompute() }
                    mapHolder[0] = this
                }
            }
        )

        Column(Modifier.align(Alignment.TopStart).fillMaxWidth()) {
            Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f), shadowElevation = 2.dp) {
                Column(Modifier.padding(vertical = 6.dp)) {
                    FilterBar(vm)
                    Text(
                        "${Fmt.int(inView.intValue)} Stationen im Ausschnitt · Register ${Fmt.date(ready.meta.registerDate)}",
                        Modifier.padding(horizontal = 16.dp, vertical = 2.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Text(
            "© OpenStreetMap-Mitwirkende", style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.align(Alignment.BottomStart).padding(4.dp).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.8f), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp)
        )

        val sel = vm.selection
        Box(Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = if (sel == null) 28.dp else 16.dp + 0.dp)) {
            if (sel == null) FloatingActionButton(onClick = onRequestLocation) {
                if (vm.locating) CircularProgressIndicator(Modifier.padding(12.dp), strokeWidth = 2.dp) else Icon(Icons.Filled.LocationOn, contentDescription = "Meinen Standort anzeigen")
            }
        }
        vm.locationMessage?.let { msg ->
            Card(Modifier.align(Alignment.BottomCenter).padding(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(msg, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { vm.locationMessage = null }) { Text("OK") }
                }
            }
        }
        when (sel) {
            is Selection.Station -> Card(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(8.dp)) {
                StationDetails(store, ready.meta, sel.index, vm.location?.let { it.lat to it.lon }, onClose = { vm.selection = null })
            }
            is Selection.Group -> Card(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(8.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${sel.members.size} Stationen an diesem Ort", style = MaterialTheme.typography.titleSmall)
                        TextButton(onClick = { vm.selection = null }) { Text("Schließen") }
                    }
                    LazyColumn(Modifier.heightIn(max = 260.dp)) {
                        items(sel.members.toList()) { i ->
                            Row(Modifier.fillMaxWidth().clickable { vm.selection = Selection.Station(i) }.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                ClassPill(store.powerClass(i), store.kw[i])
                                Text(store.operatorName(i), Modifier.weight(1f), maxLines = 1, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
            null -> Unit
        }
    }
}
