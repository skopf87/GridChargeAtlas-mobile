package de.gridchargeatlas.app.data

import kotlin.math.floor
import kotlin.math.pow

/** [classMask]: Bit 0 = AC, 1 = DC, 2 = HPC – welche Leistungsklassen im Cluster vorkommen (unabhängig vom Mitglieder-Limit). */
class Cluster(val lat: Double, val lon: Double, val count: Int, val members: IntArray?, val classMask: Int = 0)

class ClusterResult(val clusters: List<Cluster>, val totalInView: Int)

/**
 * Rasterbasiertes Clustering im sichtbaren Ausschnitt. Läuft in wenigen Millisekunden über alle 120.000 Punkte;
 * pro Zelle wird bis [MEMBER_CAP] Mitglieder mitgeführt, damit Antippen eines Clusters bei Stationen am selben Ort eine Liste zeigen kann.
 */
object Clusterer {
    const val MEMBER_CAP = 30

    private class Acc(var count: Int = 0, var sumLat: Double = 0.0, var sumLon: Double = 0.0, var members: IntArray? = IntArray(4), var mask: Int = 0)

    fun cluster(
        store: StationStore, filter: CompiledFilter,
        south: Double, west: Double, north: Double, east: Double,
        zoom: Double, cellPx: Double = 56.0, cellDeg: Double? = null
    ): ClusterResult {
        // cellDeg (aus der echten Bildschirmgröße berechnet) hat Vorrang; die Zoom-Formel gilt für 256-px-Kacheln.
        val cell = cellDeg ?: (cellPx * 360.0 / (256.0 * 2.0.pow(zoom)))
        val padLat = cell; val padLon = cell
        val s = (south - padLat) * 1e5; val n = (north + padLat) * 1e5
        val w = (west - padLon) * 1e5; val e = (east + padLon) * 1e5
        val cells = HashMap<Long, Acc>()
        var total = 0
        for (i in 0 until store.n) {
            val la = store.lat[i]; val lo = store.lon[i]
            if (la < s || la > n || lo < w || lo > e) continue
            if (!filter.accepts(i)) continue
            total++
            val cy = floor(la / 1e5 / cell).toLong(); val cx = floor(lo / 1e5 / cell).toLong()
            val acc = cells.getOrPut((cx shl 32) xor (cy and 0xFFFFFFFFL)) { Acc() }
            acc.mask = acc.mask or (1 shl store.cls[i].toInt().coerceIn(0, 2))
            acc.sumLat += la / 1e5; acc.sumLon += lo / 1e5
            val m = acc.members
            if (m != null) {
                if (acc.count >= MEMBER_CAP) acc.members = null
                else {
                    val arr = if (acc.count == m.size) m.copyOf(m.size * 2).also { acc.members = it } else m
                    arr[acc.count] = i
                }
            }
            acc.count++
        }
        val list = cells.values.map { Cluster(it.sumLat / it.count, it.sumLon / it.count, it.count, it.members?.copyOf(it.count), it.mask) }
        return ClusterResult(list, total)
    }
}
