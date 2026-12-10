package com.trucdecomptable.suivivol.vol

import com.trucdecomptable.suivivol.data.Aeroport
import com.trucdecomptable.suivivol.data.Aeroports

/**
 * Déduction de l'aéroport de départ depuis une position au sol.
 *
 * Une seule règle, partagée par l'écran de préparation ([com.trucdecomptable.suivivol.ui.VolViewModel])
 * et par [DevinetteVol] : un rayon unique de [RAYON_KM] kilomètres, et le même
 * arbitrage entre terrains (service régulier privilégié, via
 * [Aeroports.plusProche]). Auparavant, l'écran cherchait à 40 km sans pénalité
 * et la devinette à 15 km, ce qui pouvait désigner deux aéroports différents
 * pour la même position.
 */
object Depart {

    /** Rayon de déduction du départ, en kilomètres. */
    const val RAYON_KM = 15.0

    /**
     * Aéroport de départ le plus plausible autour de `(lat, lon)`, avec sa
     * distance réelle en kilomètres, ou `null` si aucun terrain n'est dans le
     * rayon.
     */
    fun lePlusProche(
        aeroports: List<Aeroport>,
        lat: Double,
        lon: Double,
    ): Pair<Aeroport, Double>? = Aeroports.plusProche(aeroports, lat, lon, RAYON_KM)
}
