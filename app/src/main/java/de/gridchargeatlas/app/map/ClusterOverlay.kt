package de.gridchargeatlas.app.map

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Point
import android.view.MotionEvent
import de.gridchargeatlas.app.data.Cluster
import de.gridchargeatlas.app.data.PowerClass
import de.gridchargeatlas.app.data.StationStore
import de.gridchargeatlas.app.ui.Fmt
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.Overlay
import kotlin.math.log10

/** Zeichnet Cluster und Einzelstationen direkt auf den Canvas; das Clustering selbst passiert außerhalb (siehe Clusterer). */
class ClusterOverlay(private val density: Float, private val store: StationStore) : Overlay() {
    @Volatile var clusters: List<Cluster> = emptyList()
    @Volatile var highlighted: Int = -1
    var onTap: (Cluster, MapView) -> Unit = { _, _ -> }
    var onTapEmpty: () -> Unit = {}

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.WHITE; strokeWidth = 2f * density }
    private val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.parseColor("#0F6B4F"); strokeWidth = 3f * density }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textAlign = Paint.Align.CENTER; textSize = 12f * density; isFakeBoldText = true }
    private val pt = Point()

    private fun colorOf(c: PowerClass) = when (c) { PowerClass.AC -> 0xFF2F7FB5.toInt(); PowerClass.DC -> 0xFFF08C00.toInt(); PowerClass.HPC -> 0xFFA21CAF.toInt() }

    override fun draw(canvas: Canvas, projection: Projection) {
        for (c in clusters) {
            projection.toPixels(GeoPoint(c.lat, c.lon), pt)
            if (c.count == 1 && c.members != null) {
                val i = c.members[0]
                fill.color = colorOf(store.powerClass(i))
                canvas.drawCircle(pt.x.toFloat(), pt.y.toFloat(), 8f * density, fill)
                canvas.drawCircle(pt.x.toFloat(), pt.y.toFloat(), 8f * density, ring)
                if (i == highlighted) canvas.drawCircle(pt.x.toFloat(), pt.y.toFloat(), 12f * density, halo)
            } else {
                val r = (11f + 3f * log10(c.count.toFloat())).coerceAtMost(23f) * density
                // Reine Cluster tragen die Farbe ihrer Leistungsklasse (wie Einzelmarker); gemischte Cluster sind grün (Farben wie in der Web-Version).
                // Bewusst keine Klassenfarbe für gemischte Cluster – sonst wirkt z. B. ein DC-Cluster wie AC.
                fill.color = when (c.classMask) {
                    1 -> colorOf(PowerClass.AC); 2 -> colorOf(PowerClass.DC); 4 -> colorOf(PowerClass.HPC)
                    else -> if (c.count < 100) 0xFF2F8C66.toInt() else if (c.count < 1000) 0xFF0B6B4F.toInt() else 0xFF08432F.toInt()
                }
                canvas.drawCircle(pt.x.toFloat(), pt.y.toFloat(), r, fill)
                canvas.drawCircle(pt.x.toFloat(), pt.y.toFloat(), r, ring)
                canvas.drawText(Fmt.compact(c.count), pt.x.toFloat(), pt.y + text.textSize / 3f, text)
            }
        }
    }

    override fun onSingleTapConfirmed(e: MotionEvent, mapView: MapView): Boolean {
        val proj = mapView.projection
        var best: Cluster? = null
        var bestD = (28f * density).let { it * it }
        val p = Point()
        for (c in clusters) {
            proj.toPixels(GeoPoint(c.lat, c.lon), p)
            val dx = p.x - e.x; val dy = p.y - e.y
            val d = dx * dx + dy * dy
            if (d < bestD) { bestD = d; best = c }
        }
        if (best != null) { onTap(best, mapView); return true }
        onTapEmpty()
        return false
    }
}

/** Blauer Punkt für den eigenen Standort. */
class LocationOverlay(private val density: Float) : Overlay() {
    @Volatile var location: GeoPoint? = null
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1A73E8") }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 3f * density }
    private val pt = Point()
    override fun draw(canvas: Canvas, projection: Projection) {
        val l = location ?: return
        projection.toPixels(l, pt)
        canvas.drawCircle(pt.x.toFloat(), pt.y.toFloat(), 8f * density, dot)
        canvas.drawCircle(pt.x.toFloat(), pt.y.toFloat(), 8f * density, edge)
    }
}
