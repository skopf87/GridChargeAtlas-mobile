package de.gridchargeatlas.app.data

import java.nio.ByteBuffer

enum class PowerClass(val label: String, val short: String) {
    AC("Normalladen (AC, < 50 kW)", "AC"),
    DC("Schnellladen (DC, 50–249 kW)", "DC"),
    HPC("HPC (ab 250 kW)", "HPC")
}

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
    val operatorQuery: String = ""
) {
    val isActive get() = classes.isNotEmpty() || only24h || openAccess || operatorQuery.isNotBlank()
}

class CompiledFilter(private val store: StationStore, f: StationFilter) {
    private val classMask = if (f.classes.isEmpty()) 7 else f.classes.fold(0) { m, c -> m or (1 shl c.ordinal) }
    private val flagsRequired = (if (f.only24h) FLAG_24H else 0) or (if (f.openAccess) FLAG_OPEN else 0)
    private val opMatch: BooleanArray? = f.operatorQuery.trim().takeIf { it.isNotEmpty() }?.let { q ->
        val needle = q.lowercase()
        BooleanArray(store.operators.size) { store.operators[it].lowercase().contains(needle) }
    }

    fun accepts(i: Int): Boolean {
        if ((classMask shr store.cls[i].toInt()) and 1 == 0) return false
        if (flagsRequired != 0 && (store.flags[i].toInt() and flagsRequired) != flagsRequired) return false
        if (opMatch != null && !opMatch.getOrElse(store.op[i]) { false }) return false
        return true
    }

    fun count(): Int { var c = 0; for (i in 0 until store.n) if (accepts(i)) c++; return c }
}
