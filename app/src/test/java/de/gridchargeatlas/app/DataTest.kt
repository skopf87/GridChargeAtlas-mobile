package de.gridchargeatlas.app

import de.gridchargeatlas.app.data.Clusterer
import de.gridchargeatlas.app.data.CompiledFilter
import de.gridchargeatlas.app.data.KW_BANDS
import de.gridchargeatlas.app.data.Geo
import de.gridchargeatlas.app.data.Nearest
import de.gridchargeatlas.app.data.Parsers
import de.gridchargeatlas.app.data.PowerClass
import de.gridchargeatlas.app.data.StationFilter
import de.gridchargeatlas.app.data.StationStore
import de.gridchargeatlas.app.ui.Fmt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File

/** Tests laufen gegen die echten, mitgelieferten Assets (Registerstand siehe meta.json). */
class DataTest {
    companion object {
        lateinit var store: StationStore
        lateinit var meta: de.gridchargeatlas.app.data.DataMeta
        private val assets = File("src/main/assets")

        @JvmStatic @BeforeClass fun load() {
            val ops = File(assets, "operators.txt").readText().split('\n')
            store = StationStore.parse(File(assets, "stations.bin").readBytes(), ops)
            meta = Parsers.meta(File(assets, "meta.json").readText())
        }
    }

    @Test fun storeMatchesWebDataset() {
        assertEquals(meta.onMap, store.n)
        assertEquals(119_867, store.n)
        assertEquals(meta.stations, store.n + meta.notOnMap)
        // Koordinaten liegen alle in Deutschland und Betreibernamen sind auflösbar
        for (i in 0 until store.n) {
            assertTrue(store.latDeg(i) in 46.0..56.0 && store.lonDeg(i) in 5.0..16.0)
            assertTrue(store.op[i] < store.operators.size)
        }
    }

    @Test fun classCountsMatchWebMapAndGroundTruth() {
        val hpc = CompiledFilter(store, StationFilter(classes = setOf(PowerClass.HPC))).count()
        assertEquals(15_130, hpc) // Webkarte V2: 15.130 (Wahrheit 15.131 inkl. 1 Station ohne Position)
        val all = CompiledFilter(store, StationFilter()).count()
        assertEquals(store.n, all)
        val sum = PowerClass.entries.sumOf { CompiledFilter(store, StationFilter(classes = setOf(it))).count() }
        assertEquals(all, sum)
    }

    @Test fun operatorFilter() {
        fun idx(name: String) = store.operators.indexOf(name)
        val enbw = idx("EnBW"); assertTrue(enbw >= 0)
        val n = CompiledFilter(store, StationFilter(operators = setOf(enbw))).count()
        assertEquals(store.operatorCounts[enbw], n)
        assertTrue("EnBW-Stationen: $n", n in 5000..8000)
        // Mehrere Betreiber = ODER
        val tesla = idx("Tesla")
        assertEquals(n + store.operatorCounts[tesla], CompiledFilter(store, StationFilter(operators = setOf(enbw, tesla))).count())
        assertEquals(store.n, store.operatorCounts.sum())
    }

    @Test fun operatorsAreMergedPerBrand() {
        val names = store.operators
        assertEquals("keine doppelten Namen", names.size, names.map { it.lowercase() }.toSet().size)
        fun brand(b: String) = names.filter { it.equals(b, true) || it.startsWith("$b ", true) || it.startsWith("$b-", true) }
        for (b in listOf("Tesla", "EnBW", "Mercedes-Benz", "Qwello", "Volkswagen", "bp pulse", "Hamburger Energiewerke")) assertEquals(b, 1, brand(b).filterNot { it.contains("car-rent", true) }.size)
        assertTrue(names.none { it.contains("Mercedes", true) && it.contains("Niederlassung", true) })
        val top = store.topOperators(10)
        assertEquals("EnBW", top[0].name)
        assertTrue(top.zipWithNext().all { (a, b) -> a.count >= b.count })
        // Suche: Namensanfang zuerst, größere zuerst
        val r = store.searchOperators("mercedes", 5)
        assertEquals("Mercedes-Benz", r[0].name)
        assertTrue(store.searchOperators("gibt-es-garantiert-nicht-xyz", 5).isEmpty())
    }

    @Test fun kwBandsPartitionAllStationsAndFilterCorrectly() {
        assertEquals(store.n, store.bandCounts.sum())
        var total = 0
        for (i in KW_BANDS.indices) {
            val c = CompiledFilter(store, StationFilter(kwBands = setOf(i))).count()
            assertEquals("Stufe ${KW_BANDS[i].label}", store.bandCounts[i], c)
            total += c
        }
        assertEquals(store.n, total)
        // Referenz aus den Web-Daten (gleiche Stufen): 150–249 kW = 9.368, ab 350 kW = 4.642, 50–99 kW = 6.901
        assertEquals(9368, store.bandCounts[5]); assertEquals(4642, store.bandCounts[7]); assertEquals(6901, store.bandCounts[3])
        // Mehrfachauswahl = ODER; Kombination mit Klasse
        assertEquals(store.bandCounts[5] + store.bandCounts[6], CompiledFilter(store, StationFilter(kwBands = setOf(5, 6))).count())
        assertEquals(0, CompiledFilter(store, StationFilter(classes = setOf(PowerClass.AC), kwBands = setOf(7))).count())
        // alle Stationen der Stufe liegen wirklich in dem Bereich
        val f = CompiledFilter(store, StationFilter(kwBands = setOf(3)))
        for (i in 0 until store.n) if (f.accepts(i)) assertTrue(store.kw[i] in 50..99)
    }

    @Test fun clusteringConservesStationsAndRespectsFilter() {
        val f = CompiledFilter(store, StationFilter())
        // Ganz Deutschland, niedriger Zoom
        val de = Clusterer.cluster(store, f, 47.0, 5.5, 55.5, 15.5, 5.5)
        assertEquals(store.n, de.totalInView)
        assertEquals(store.n, de.clusters.sumOf { it.count })
        assertTrue(de.clusters.size < 600)
        // Berlin-Ausschnitt: Web-API-bbox liefert 6.664
        val berlin = Clusterer.cluster(store, f, 52.3, 13.0, 52.7, 13.8, 11.0)
        assertTrue(berlin.totalInView in 6664..7600) // 6.664 im Ausschnitt + Randpuffer einer Rasterzelle
        // Filter wirkt auch im Cluster
        val hpcBerlin = Clusterer.cluster(store, CompiledFilter(store, StationFilter(classes = setOf(PowerClass.HPC))), 52.3, 13.0, 52.7, 13.8, 11.0)
        assertTrue(hpcBerlin.totalInView in 1 until berlin.totalInView)
    }

    @Test fun classMatchesPowerForEveryStation() {
        // Beschriftung/Farbe hängen an cls – sie muss für jede Station zur Leistung passen (AC < 50 kW, DC 50–249 kW, HPC ab 250 kW).
        // Ausnahme: kW sind gerundet gespeichert. Stationen knapp unter 50 kW (z. B. 49,9) stehen als „50“ und sind korrekt AC (nur 59 Fälle).
        var roundingEdge = 0
        for (i in 0 until store.n) {
            val kw = store.kw[i]
            if (kw == 50 && store.powerClass(i) == PowerClass.AC) { roundingEdge++; continue }
            val expected = if (kw >= 250) PowerClass.HPC else if (kw >= 50) PowerClass.DC else PowerClass.AC
            assertEquals("Station $i ($kw kW)", expected, store.powerClass(i))
        }
        assertTrue("Rundungsrand-Fälle: $roundingEdge", roundingEdge < 100)
    }

    @Test fun clusterClassMaskMatchesMembers() {
        val f = CompiledFilter(store, StationFilter())
        for (box in listOf(doubleArrayOf(47.0, 5.5, 55.5, 15.5, 5.5), doubleArrayOf(52.3, 13.0, 52.7, 13.8, 11.0), doubleArrayOf(53.3630, 7.2040, 53.3660, 7.2080, 18.0))) {
            for (c in Clusterer.cluster(store, f, box[0], box[1], box[2], box[3], box[4]).clusters) {
                val m = c.members ?: continue
                val expected = m.fold(0) { acc, i -> acc or (1 shl store.powerClass(i).ordinal) }
                assertEquals(expected, c.classMask)
            }
        }
        // Mehrere Stationen derselben Klasse am selben Ort → Cluster trägt genau diese Klasse (kein Mischzustand)
        val emden = Clusterer.cluster(store, f, 53.30, 7.10, 53.42, 7.32, 14.0).clusters
        assertTrue(emden.any { it.count > 1 && it.classMask in setOf(1, 2, 4) })
    }

    @Test fun highZoomYieldsSingleStationsWithMembers() {
        val f = CompiledFilter(store, StationFilter())
        // Emden-Bahnhof: bei Zoom 18 einzelne Stationen
        val r = Clusterer.cluster(store, f, 53.3630, 7.2040, 53.3660, 7.2080, 18.0)
        assertTrue(r.totalInView > 0)
        assertTrue(r.clusters.all { it.members != null })
        assertEquals(r.totalInView, r.clusters.sumOf { it.count })
    }

    @Test fun nearestIsSortedAndCorrect() {
        val near = Nearest.find(store, CompiledFilter(store, StationFilter()), 53.3646, 7.2058, 10)
        assertEquals(10, near.size)
        assertTrue(near.zipWithNext().all { (a, b) -> a.distanceKm <= b.distanceKm })
        // Gegenprobe per Brute-Force
        var best = Double.MAX_VALUE
        for (i in 0 until store.n) best = minOf(best, Geo.haversineKm(53.3646, 7.2058, store.latDeg(i), store.lonDeg(i)))
        assertEquals(best, near.first().distanceKm, 1e-9)
        assertTrue(near.first().distanceKm < 1.0)
        // HPC-Suche liefert nur HPC
        val hpc = Nearest.find(store, CompiledFilter(store, StationFilter(classes = setOf(PowerClass.HPC))), 53.3646, 7.2058, 5)
        assertTrue(hpc.all { store.powerClass(it.index) == PowerClass.HPC })
    }

    @Test fun kreiseMatchWebDataset() {
        val kreise = Parsers.kreise(File(assets, "kreise.json").readText())
        assertEquals(401, kreise.size)
        val emden = kreise.first { it.label.startsWith("Emden") }
        assertEquals(116, emden.stations); assertEquals(231, emden.chargePoints)
        assertNotNull(emden.pointsPer100k)
        assertEquals(kreise.sumOf { it.stations }, kreise.sumOf { it.ac + it.dc + it.hpc })
        // Summe der Kreisstationen = Register minus nicht zugeordnete
        assertTrue(kreise.sumOf { it.stations } in (meta.stations - 300)..meta.stations)
    }

    @Test fun formatting() {
        assertEquals("119.867", Fmt.int(119_867))
        assertEquals("1,5", Fmt.dec(1.5)); assertEquals("1.092,2", Fmt.dec(1092.2))
        assertEquals("350 m", Fmt.km(0.35)); assertEquals("2,5 km", Fmt.km(2.5)); assertEquals("40 km", Fmt.km(40.2))
        assertEquals("08.12.2026", Fmt.date("2026-12-08"))
        assertEquals("12k", Fmt.compact(12_345)); assertEquals("1,2k", Fmt.compact(1234)); assertEquals("999", Fmt.compact(999))
    }
}
