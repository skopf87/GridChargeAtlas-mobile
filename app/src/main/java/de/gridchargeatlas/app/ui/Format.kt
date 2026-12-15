package de.gridchargeatlas.app.ui

import java.text.NumberFormat
import java.util.Locale

object Fmt {
    private val de = Locale.GERMANY
    fun int(v: Int): String = NumberFormat.getIntegerInstance(de).format(v)
    fun dec(v: Double, digits: Int = 1): String = String.format(de, "%,.${digits}f", v)
    fun km(v: Double): String = if (v < 1.0) "${(v * 1000).toInt()} m" else if (v < 10) "${dec(v)} km" else "${v.toInt()} km"
    fun date(iso: String): String = iso.split("-").takeIf { it.size == 3 }?.let { "${it[2]}.${it[1]}.${it[0]}" } ?: iso
    fun compact(n: Int): String = if (n < 1000) n.toString() else if (n < 10000) String.format(de, "%.1fk", n / 1000.0) else "${n / 1000}k"
}
