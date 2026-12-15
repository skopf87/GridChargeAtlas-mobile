package de.gridchargeatlas.app

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.gridchargeatlas.app.data.DataMeta
import de.gridchargeatlas.app.data.Kreis
import de.gridchargeatlas.app.data.Parsers
import de.gridchargeatlas.app.data.StationFilter
import de.gridchargeatlas.app.data.StationStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface DataState {
    data object Loading : DataState
    class Ready(val store: StationStore, val kreise: List<Kreis>, val meta: DataMeta) : DataState
    class Failed(val message: String) : DataState
}

data class Camera(val lat: Double, val lon: Double, val zoom: Double)
class UserLocation(val lat: Double, val lon: Double)

sealed interface Selection {
    class Station(val index: Int) : Selection
    class Group(val members: IntArray) : Selection
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    var data by mutableStateOf<DataState>(DataState.Loading); private set
    var filter by mutableStateOf(StationFilter())
    var selection by mutableStateOf<Selection?>(null)
    var location by mutableStateOf<UserLocation?>(null); private set
    var locating by mutableStateOf(false); private set
    var locationMessage by mutableStateOf<String?>(null)
    var camera by mutableStateOf(Camera(51.1657, 10.4515, 5.8))
    var focus by mutableStateOf<Camera?>(null)
    var tab by mutableIntStateOf(0)

    init {
        viewModelScope.launch {
            data = withContext(Dispatchers.IO) {
                runCatching {
                    val a = getApplication<Application>().assets
                    val operators = a.open("operators.txt").bufferedReader(Charsets.UTF_8).use { it.readText() }.split('\n')
                    val store = StationStore.parse(a.open("stations.bin").use { it.readBytes() }, operators)
                    val kreise = Parsers.kreise(a.open("kreise.json").bufferedReader(Charsets.UTF_8).use { it.readText() })
                    val meta = Parsers.meta(a.open("meta.json").bufferedReader(Charsets.UTF_8).use { it.readText() })
                    DataState.Ready(store, kreise, meta) as DataState
                }.getOrElse { DataState.Failed(it.message ?: it.toString()) }
            }
        }
    }

    fun showOnMap(lat: Double, lon: Double, zoom: Double, station: Int? = null) {
        camera = Camera(lat, lon, zoom)
        selection = station?.let { Selection.Station(it) }
        focus = null
        tab = 0
    }

    /** Standort ermitteln (Berechtigung muss bereits erteilt sein). */
    fun locate(context: Context, centerMap: Boolean) {
        if (locating) return
        locating = true; locationMessage = null
        LocationHelper.request(context) { loc ->
            locating = false
            if (loc == null) {
                locationMessage = "Standort derzeit nicht verfügbar. Bitte Standortdienste einschalten und es erneut versuchen."
            } else {
                location = UserLocation(loc.latitude, loc.longitude)
                if (centerMap) focus = Camera(loc.latitude, loc.longitude, 13.0)
            }
        }
    }
}
