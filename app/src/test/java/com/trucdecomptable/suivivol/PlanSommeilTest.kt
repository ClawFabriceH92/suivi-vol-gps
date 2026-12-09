package com.trucdecomptable.suivivol

import com.trucdecomptable.suivivol.data.Aeroport
import com.trucdecomptable.suivivol.vol.PlanSommeil
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanSommeilTest {

    private fun aeroport(ville: String, lat: Double, lon: Double, tz: String) =
        Aeroport(
            code = ville.take(3).uppercase(),
            iata = ville.take(3).uppercase(),
            icao = "",
            nom = "$ville Airport",
            lat = lat,
            lon = lon,
            pays = "",
            ville = ville,
            regulier = true,
            tz = tz,
        )

    private val paris = aeroport("Paris", 49.0, 2.55, "Europe/Paris")
    private val newYork = aeroport("New York", 40.64, -73.78, "America/New_York")
    private val tokyo = aeroport("Tokyo", 35.55, 139.78, "Asia/Tokyo")
    private val rome = aeroport("Rome", 41.8, 12.25, "Europe/Rome")

    @Test
    fun `vol de jour vers l ouest - pas de sommeil dans l avion`() {
        val plan = PlanSommeil.calculer(
            paris, newYork,
            LocalDateTime.of(2026, 12, 10, 14, 0),
            LocalDateTime.of(2026, 12, 10, 16, 30),
        )
        assertNotNull(plan)
        assertEquals(-6, plan!!.decalageHeures)
        assertEquals(PlanSommeil.Sens.OUEST, plan.sens)
        assertFalse(plan.dormirEnVol)
        assertTrue(plan.consigneVol.contains("Ne dors pas"))
        assertTrue(plan.consigneArrivee.contains("22h30"))
    }

    @Test
    fun `vol de nuit vers l est - dormir dans l avion`() {
        val plan = PlanSommeil.calculer(
            paris, tokyo,
            LocalDateTime.of(2026, 12, 10, 11, 0),
            LocalDateTime.of(2026, 12, 11, 7, 0),
        )
        assertNotNull(plan)
        assertEquals(8, plan!!.decalageHeures)
        assertEquals(PlanSommeil.Sens.EST, plan.sens)
        assertTrue(plan.dormirEnVol)
        assertTrue(plan.consigneVol.contains("Dors dans l'avion"))
    }

    @Test
    fun `meme fuseau - aucune strategie`() {
        val plan = PlanSommeil.calculer(
            paris, rome,
            LocalDateTime.of(2026, 12, 10, 9, 0),
            LocalDateTime.of(2026, 12, 10, 11, 0),
        )
        assertNotNull(plan)
        assertEquals(0, plan!!.decalageHeures)
        assertEquals(PlanSommeil.Sens.AUCUN, plan.sens)
        assertFalse(plan.dormirEnVol)
        assertTrue(plan.consigneVol.contains("rythme habituel"))
    }

    @Test
    fun `arrivee en pleine nuit - se coucher tout de suite`() {
        val plan = PlanSommeil.calculer(
            paris, newYork,
            LocalDateTime.of(2026, 12, 10, 14, 0),
            LocalDateTime.of(2026, 12, 10, 23, 30),
        )
        assertNotNull(plan)
        assertTrue(plan!!.consigneArrivee.contains("Couche-toi dès l'arrivée"))
    }

    @Test
    fun `heures incoherentes - aucun plan`() {
        val plan = PlanSommeil.calculer(
            paris, newYork,
            LocalDateTime.of(2026, 12, 10, 14, 0),
            // 07:00 à New York = 12:00 UTC, soit une heure avant le décollage.
            LocalDateTime.of(2026, 12, 10, 7, 0),
        )
        assertNull(plan)
    }

    @Test
    fun `fuseau absent - estimation par longitude`() {
        val sansFuseau = aeroport("Sydney", -33.94, 151.18, "")
        val plan = PlanSommeil.calculer(
            paris, sansFuseau,
            LocalDateTime.of(2026, 12, 10, 10, 0),
            LocalDateTime.of(2026, 12, 11, 8, 0),
        )
        assertNotNull(plan)
        assertTrue(plan!!.decalageHeures >= 9)
    }
}
