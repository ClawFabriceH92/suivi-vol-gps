package com.trucdecomptable.suivivol.vol

import com.trucdecomptable.suivivol.data.Aeroport
import com.trucdecomptable.suivivol.data.Geo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Estimation unique du vol : une seule vitesse retenue (les points de roulage
 * ne comptent pas) et une heure d'arrivée dans le vrai fuseau de l'aéroport.
 */
class VolSuiviEstimationTest {

    private val cdg = Aeroport(
        "CDG", "CDG", "LFPG", "Charles de Gaulle",
        49.0097, 2.5479, "FR", "Paris", true, "Europe/Paris",
    )
    private val jfk = Aeroport(
        "JFK", "JFK", "KJFK", "John F. Kennedy",
        40.6413, -73.7781, "US", "New York", true, "America/New_York",
    )

    /** 15 janvier 2026, 12:00 UTC (hiver : Paris +1, New York −5). */
    private val midiUtc = 1_768_478_400_000L

    private fun point(lat: Double, lon: Double, vitesseKmh: Double) = PointVol(
        lat = lat,
        lon = lon,
        altitudeM = 10_000.0,
        vitesseSolKmh = vitesseKmh,
        capDeg = 270.0,
        vitesseVerticaleMs = 0.0,
        horodatageMs = midiUtc,
    )

    @Test
    fun `sans arrivee ni point, aucune estimation`() {
        val p = point(jfk.lat, jfk.lon, 800.0)
        assertNull(VolSuivi.estimation(cdg, null, listOf(p), p, midiUtc))
        assertNull(VolSuivi.estimation(cdg, jfk, emptyList(), null, midiUtc))
    }

    @Test
    fun `au sol, aucune heure d'arrivee n'est annoncee`() {
        // 20 km/h au parking : l'ancien calcul annonçait une arrivée absurde.
        val p = point(cdg.lat, cdg.lon, 20.0)
        assertNull(VolSuivi.estimation(cdg, jfk, listOf(p), p, midiUtc))
    }

    @Test
    fun `les points de roulage ne faussent pas la vitesse retenue`() {
        val roulage = point(cdg.lat, cdg.lon, 20.0)
        val enVol = point(cdg.lat, cdg.lon, 800.0)
        val estimation = VolSuivi.estimation(
            cdg, jfk, listOf(roulage, enVol), enVol, midiUtc,
        )
        assertEquals(800.0, estimation!!.vitesseRetenueKmh, 1e-9)
    }

    @Test
    fun `l'heure d'arrivee suit le fuseau IANA de Paris`() {
        // 800 km à 800 km/h → 60 min ; 12:00 UTC + 1 h = 14:00 à Paris.
        // L'ancien calcul par longitude (2,55° E → UTC) affichait 13:00.
        val p = Geo.pointApres(cdg.lat, cdg.lon, 90.0, 800.0)
        val dernier = point(p.first, p.second, 800.0)
        val estimation = VolSuivi.estimation(cdg, cdg, listOf(dernier), dernier, midiUtc)
        assertEquals(60, estimation!!.minutes)
        assertEquals("14:00", estimation.heureArriveeLocale)
    }

    @Test
    fun `l'heure d'arrivee suit le fuseau IANA de New York`() {
        val p = Geo.pointApres(jfk.lat, jfk.lon, 90.0, 800.0)
        val dernier = point(p.first, p.second, 800.0)
        val estimation = VolSuivi.estimation(jfk, jfk, listOf(dernier), dernier, midiUtc)
        assertEquals("08:00", estimation!!.heureArriveeLocale)
    }

    @Test
    fun `sur l'aeroport d'arrivee, zero minute`() {
        // Au sol sur la destination : 0 min, sans exiger une vitesse de vol.
        val p = point(jfk.lat, jfk.lon, 15.0)
        val estimation = VolSuivi.estimation(cdg, jfk, listOf(p), p, midiUtc)!!
        assertEquals(0, estimation.minutes)
        assertEquals(1.0, estimation.progression, 1e-9)
    }

    @Test
    fun `la progression et la distance restante viennent du meme calcul`() {
        val moitie = Geo.distanceKm(cdg.lat, cdg.lon, jfk.lat, jfk.lon) / 2.0
        val cap = Geo.capDeg(cdg.lat, cdg.lon, jfk.lat, jfk.lon)
        val p = Geo.pointApres(cdg.lat, cdg.lon, cap, moitie)
        val dernier = point(p.first, p.second, 850.0)
        val estimation = VolSuivi.estimation(cdg, jfk, listOf(dernier), dernier, midiUtc)!!
        assertEquals(0.5, estimation.progression, 0.01)
        assertEquals(
            VolSuivi.distanceRestanteKm(dernier.lat, dernier.lon, jfk),
            estimation.distanceRestanteKm,
            1e-9,
        )
    }
}
