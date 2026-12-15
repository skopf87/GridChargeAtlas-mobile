package de.gridchargeatlas.app.data

import java.util.PriorityQueue

class Near(val index: Int, val distanceKm: Double)

object Nearest {
    /** Die k nächsten Stationen, die dem Filter entsprechen, aufsteigend nach Entfernung (Luftlinie). */
    fun find(store: StationStore, filter: CompiledFilter, lat: Double, lon: Double, k: Int): List<Near> {
        val heap = PriorityQueue<Near>(k + 1, compareByDescending { it.distanceKm })
        for (i in 0 until store.n) {
            if (!filter.accepts(i)) continue
            val d = Geo.haversineKm(lat, lon, store.latDeg(i), store.lonDeg(i))
            if (heap.size < k) heap.add(Near(i, d))
            else if (d < heap.peek()!!.distanceKm) { heap.poll(); heap.add(Near(i, d)) }
        }
        return heap.sortedBy { it.distanceKm }
    }
}
