package com.trucdecomptable.suivivol.vol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Géométrie du grand cercle utilisée par la vue trajet. */
class GrandCercleTest {

    private val cdgLat = 49.0097
    private val cdgLon = 2.5479
    private val sanLat = 32.7338
    private val sanLon = -117.1933

    @Test
    fun `l arc commence au depart et finit a l arrivee`() {
        val arc = GrandCercle.points(cdgLat, cdgLon, sanLat, sanLon, 32)
        assertEquals(33, arc.size)
        assertEquals(cdgLat, arc.first().first, 1e-6)
        assertEquals(cdgLon, arc.first().second, 1e-6)
        assertEquals(sanLat, arc.last().first, 1e-6)
        assertEquals(sanLon, arc.last().second, 1e-6)
    }

    @Test
    fun `un trajet nul donne un seul point`() {
        val arc = GrandCercle.points(cdgLat, cdgLon, cdgLat, cdgLon, 32)
        assertEquals(1, arc.size)
    }

    @Test
    fun `la distance Paris San Diego est proche de la realite`() {
        // Référence : environ 9 150 km en grand cercle entre CDG et SAN.
        val d = GrandCercle.distanceKm(cdgLat, cdgLon, sanLat, sanLon)
        assertEquals(9148.0, d, 120.0)
    }

    @Test
    fun `la fraction vaut zero au depart et un a l arrivee`() {
        assertEquals(
            0.0,
            GrandCercle.fractionParcourue(cdgLat, cdgLon, sanLat, sanLon, cdgLat, cdgLon),
            1e-6,
        )
        assertEquals(
            1.0,
            GrandCercle.fractionParcourue(cdgLat, cdgLon, sanLat, sanLon, sanLat, sanLon),
            1e-6,
        )
    }

    @Test
    fun `le milieu de l arc donne une fraction de la moitie`() {
        val arc = GrandCercle.points(cdgLat, cdgLon, sanLat, sanLon, 100)
        val milieu = arc[arc.size / 2]
        val f = GrandCercle.fractionParcourue(
            cdgLat, cdgLon, sanLat, sanLon, milieu.first, milieu.second,
        )
        assertEquals(0.5, f, 0.02)
    }

    @Test
    fun `un point legerement decale de la route garde une fraction coherente`() {
        val arc = GrandCercle.points(cdgLat, cdgLon, sanLat, sanLon, 100)
        val quart = arc[25]
        // 40 km au nord de l'arc : la projection doit rester au quart du trajet.
        val f = GrandCercle.fractionParcourue(
            cdgLat, cdgLon, sanLat, sanLon, quart.first + 0.36, quart.second,
        )
        assertEquals(0.25, f, 0.03)
    }

    @Test
    fun `le decalage horaire estime suit la longitude`() {
        assertEquals(-8, GrandCercle.decalageHoraireEstime(-117.19))
        assertEquals(0, GrandCercle.decalageHoraireEstime(2.55))
        assertEquals(5, GrandCercle.decalageHoraireEstime(77.1))
        assertTrue(GrandCercle.decalageHoraireEstime(-0.5) <= 0)
    }
}
