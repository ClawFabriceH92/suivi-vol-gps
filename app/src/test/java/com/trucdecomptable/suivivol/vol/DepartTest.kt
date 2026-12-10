package com.trucdecomptable.suivivol.vol

import com.trucdecomptable.suivivol.data.Aeroport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Règle unique de déduction du départ : un rayon de 15 km et le même arbitrage
 * que l'écran de préparation (service régulier privilégié). C'est ce qui évite
 * que l'écran affiche un aéroport et la devinette un autre.
 */
class DepartTest {

    private val lat = 49.0
    private val lon = 2.5

    /** 1° de latitude vaut environ 111,19 km. */
    private fun aeroportA(code: String, distanceKm: Double, regulier: Boolean) = Aeroport(
        code = code,
        iata = code,
        icao = "",
        nom = "Aéroport $code",
        lat = lat + distanceKm / 111.19,
        lon = lon,
        pays = "FR",
        ville = "Test",
        regulier = regulier,
    )

    @Test
    fun `un aeroport dans le rayon est retenu avec sa distance`() {
        val trouve = Depart.lePlusProche(listOf(aeroportA("REG", 12.0, true)), lat, lon)
        assertEquals("REG", trouve!!.first.code)
        assertEquals(12.0, trouve.second, 0.1)
    }

    @Test
    fun `un aeroport au-dela du rayon est ignore`() {
        assertNull(Depart.lePlusProche(listOf(aeroportA("LOIN", 20.0, true)), lat, lon))
    }

    @Test
    fun `un service regulier passe devant un terrain prive plus proche`() {
        val prive = aeroportA("PRIVE", 2.0, false)
        val regulier = aeroportA("REG", 10.0, true)
        val trouve = Depart.lePlusProche(listOf(prive, regulier), lat, lon)
        assertEquals("REG", trouve!!.first.code)
    }

    @Test
    fun `le rayon est celui de la devinette et de l'ecran`() {
        assertEquals(15.0, Depart.RAYON_KM, 0.0)
    }
}
