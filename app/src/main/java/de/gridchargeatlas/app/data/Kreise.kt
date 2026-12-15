package de.gridchargeatlas.app.data

import org.json.JSONArray
import org.json.JSONObject

data class Kreis(
    val ags: String, val label: String, val state: String, val population: Int?, val stations: Int, val chargePoints: Int,
    val installedKw: Int, val ac: Int, val dc: Int, val hpc: Int, val fast: Int, val ultra: Int, val always: Int,
    val pointsPer100k: Double?, val kwPer1000: Double?, val inhabitantsPerPoint: Double?, val fastPer100k: Double?,
    val lat: Double, val lon: Double, val topOperators: List<Pair<String, Int>>
)

data class SourceInfo(val name: String, val date: String?, val status: String, val note: String?)

data class DataMeta(val registerDate: String, val stations: Int, val chargePoints: Int, val onMap: Int, val notOnMap: Int, val sources: List<SourceInfo>)

object Parsers {
    private fun JSONObject.dbl(k: String): Double? = if (isNull(k)) null else getDouble(k)

    fun kreise(json: String): List<Kreis> {
        val a = JSONArray(json)
        return List(a.length()) { idx ->
            val o = a.getJSONObject(idx)
            val c = o.getJSONArray("centroid")
            val top = o.optJSONArray("topOperators") ?: JSONArray()
            Kreis(
                o.getString("ags"), o.getString("label"), o.getString("state"),
                if (o.isNull("population")) null else o.getInt("population"),
                o.getInt("stations"), o.getInt("chargePoints"), o.getInt("installedKw"), o.getInt("ac"), o.getInt("dc"), o.getInt("hpc"),
                o.getInt("fast"), o.getInt("ultra"), o.getInt("always"),
                o.dbl("pointsPer100k"), o.dbl("kwPer1000"), o.dbl("inhabitantsPerPoint"), o.dbl("fastPer100k"),
                lat = c.getDouble(1), lon = c.getDouble(0),
                topOperators = List(top.length()) { j -> top.getJSONArray(j).let { it.getString(0) to it.getInt(1) } }
            )
        }
    }

    fun meta(json: String): DataMeta {
        val o = JSONObject(json)
        val s = o.getJSONArray("sources")
        return DataMeta(
            o.getString("registerDate"), o.getInt("stations"), o.getInt("chargePoints"), o.getInt("onMap"), o.getInt("notOnMap"),
            List(s.length()) { i -> s.getJSONObject(i).let { SourceInfo(it.getString("name"), if (it.isNull("sourceDate")) null else it.getString("sourceDate"), it.getString("status"), if (it.isNull("note")) null else it.getString("note")) } }
        )
    }
}
