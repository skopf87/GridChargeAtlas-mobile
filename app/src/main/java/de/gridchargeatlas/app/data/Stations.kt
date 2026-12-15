package de.gridchargeatlas.app.data

import java.nio.ByteBuffer

enum class PowerClass(val label: String, val short: String) {
    AC("Normalladen (AC, < 50 kW)", "AC"),
    DC("Schnellladen (DC, 50–249 kW)", "DC"),
    HPC("HPC (ab 250 kW)", "HPC")
}

/** Leistungsstufen für den kW-Filter (höchste Leistung der Station, Grenzen inklusive) – identisch zur Web-Version (KW_BANDS). */
class KwBand(val min: Int, val max: Int, val label: String)
val KW_BANDS = listOf(
    KwBand(0, 11, "bis 11 kW"), KwBand(12, 22, "12–22 kW"), KwBand(23, 49, "23–49 kW"), KwBand(50, 99, "50–99 kW"),
    KwBand(100, 149, "100–149 kW"), KwBand(150, 249, "150–249 kW"), KwBand(250, 349, "250–349 kW"), KwBand(350, Int.MAX_VALUE, "ab 350 kW")
)
fun kwBandIndex(kw: Int) = KW_BANDS.indexOfFirst { kw >= it.min && kw <= it.max }

class OperatorCount(val index: Int, val name: String, val count: Int)

const val FLAG_24H = 1
const val FLAG_OPEN = 2
const val FLAG_CUSTOMERS = 4

/** Alle Stationen spaltenorientiert (120.000 Objekte wären auf dem Gerät unnötig teuer). Index i = Station i. */
class StationStore(
    val n: Int,
    val lat: IntArray, // Grad × 1e5
    val lon: IntArray,
    val id: IntArray,
    val kw: IntArray,
    val op: IntArray,
    val cls: ByteArray,
    val pts: IntArray,
    val flags: ByteArray,
    val operators: List<String>
) {
    fun latDeg(i: Int) = lat[i] / 1e5
    fun lonDeg(i: Int) = lon[i] / 1e5
    fun powerClass(i: Int) = PowerClass.entries[cls[i].toInt().coerceIn(0, 2)]
    fun operatorName(i: Int) = operators.getOrElse(op[i]) { "Unbekannter Betreiber" }
    fun has(i: Int, flag: Int) = flags[i].toInt() and flag != 0

    /** Stationen je Betreiber (Betreiber sind in den Daten bereits zu Marken zusammengefasst) und je kW-Stufe, einmal berechnet. */
    val operatorCounts: IntArray by lazy { IntArray(operators.size).also { c -> for (i in 0 until n) c[op[i]]++ } }
    val bandOf: ByteArray by lazy { ByteArray(n) { kwBandIndex(kw[it]).toByte() } }
    val bandCounts: IntArray by lazy { IntArray(KW_BANDS.size).also { c -> for (i in 0 until n) c[bandOf[i].toInt()]++ } }
    private val operatorsBySize: List<OperatorCount> by lazy { operators.indices.map { OperatorCount(it, operators[it], operatorCounts[it]) }.sortedWith(compareByDescending<OperatorCount> { it.count }.thenBy { it.name }) }

    /** Die größten Betreiber nach Stationszahl. */
    fun topOperators(limit: Int): List<OperatorCount> = operatorsBySize.take(limit)

    /** Betreiber, deren Name [query] enthält; Namensanfang zuerst, dann nach Größe. Leere Suche = größte Betreiber. */
    fun searchOperators(query: String, limit: Int): List<OperatorCount> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return topOperators(limit)
        return operatorsBySize.filter { it.name.lowercase().contains(q) }
            .sortedWith(compareByDescending<OperatorCount> { it.name.lowercase().startsWith(q) }.thenByDescending { it.count }).take(limit)
    }

    companion object {
        /** Format siehe tools/build-assets.mjs. */
        fun parse(bytes: ByteArray, operators: List<String>): StationStore {
            val b = ByteBuffer.wrap(bytes) // big-endian
            val magic = ByteArray(4).also { b.get(it) }.toString(Charsets.US_ASCII)
            require(magic == "GCA1") { "Unbekanntes Datenformat ($magic)" }
            val n = b.getInt()
            val lat = IntArray(n) { b.getInt() }
            val lon = IntArray(n) { b.getInt() }
            val id = IntArray(n) { b.getInt() }
            val kw = IntArray(n) { b.getShort().toInt() and 0xFFFF }
            val op = IntArray(n) { b.getShort().toInt() and 0xFFFF }
            val cls = ByteArray(n).also { b.get(it) }
            val pts = IntArray(n) { b.get().toInt() and 0xFF }
            val flags = ByteArray(n).also { b.get(it) }
            return StationStore(n, lat, lon, id, kw, op, cls, pts, flags, operators)
        }
    }
}

/** Filter, einmal gegen den Store "kompiliert", damit accepts() pro Station nur Bitoperationen braucht. */
data class StationFilter(
    val classes: Set<PowerClass> = emptySet(),
    val only24h: Boolean = false,
    val openAccess: Boolean = false,
    /** Indizes in [StationStore.operators]; mehrere = ODER */
    val operators: Set<Int> = emptySet(),
    /** Indizes in [KW_BANDS]; mehrere = ODER */
    val kwBands: Set<Int> = emptySet()
) {
    val isActive get() = classes.isNotEmpty() || only24h || openAccess || operators.isNotEmpty() || kwBands.isNotEmpty()
}

class CompiledFilter(private val store: StationStore, f: StationFilter) {
    private val classMask = if (f.classes.isEmpty()) 7 else f.classes.fold(0) { m, c -> m or (1 shl c.ordinal) }
    private val flagsRequired = (if (f.only24h) FLAG_24H else 0) or (if (f.openAccess) FLAG_OPEN else 0)
    private val opMatch: BooleanArray? = f.operators.takeIf { it.isNotEmpty() }?.let { sel -> BooleanArray(store.operators.size) { it in sel } }
    private val bandMask: Int = f.kwBands.fold(0) { m, b -> m or (1 shl b) }

    fun accepts(i: Int): Boolean {
        if ((classMask shr store.cls[i].toInt()) and 1 == 0) return false
        if (flagsRequired != 0 && (store.flags[i].toInt() and flagsRequired) != flagsRequired) return false
        if (bandMask != 0 && (bandMask shr store.bandOf[i].toInt()) and 1 == 0) return false
        if (opMatch != null && !opMatch.getOrElse(store.op[i]) { false }) return false
        return true
    }

    fun count(): Int { var c = 0; for (i in 0 until store.n) if (accepts(i)) c++; return c }
}
