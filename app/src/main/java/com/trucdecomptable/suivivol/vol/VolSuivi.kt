package com.trucdecomptable.suivivol.vol

import com.trucdecomptable.suivivol.data.Aeroport
import com.trucdecomptable.suivivol.data.Geo
import java.time.Instant
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * Calculs d'avancement du vol, purs et sans Android : distance et durée
 * restantes, progression du trajet, heure d'arrivée et résumé lisible. Tout est
 * testable en JUnit avec des valeurs de référence (le grand cercle est dans
 * [Geo]).
 */
object VolSuivi {

    /**
     * Vitesse au-dessus de laquelle un point compte comme « en vol ». En
     * dessous (roulage, approche finale), le point ne doit ni entrer dans la
     * vitesse moyenne ni servir à annoncer une heure d'arrivée : à 20 km/h au
     * parking, l'ETA annoncée était absurde.
     */
    const val VITESSE_EN_VOL_KMH = 150.0

    private val HEURE = DateTimeFormatter.ofPattern("HH:mm")

    /**
     * Estimation unique du vol, partagée par le bandeau et la vue trajet :
     * distance restante, vitesse retenue, durée restante et heure d'arrivée
     * locale. Un seul calcul, donc un seul chiffre à l'écran.
     */
    data class Estimation(
        val distanceRestanteKm: Double,
        val vitesseRetenueKmh: Double,
        val minutes: Int,
        val progression: Double,
        /** Heure locale de l'aéroport d'arrivée (fuseau IANA), « 14:05 ». */
        val heureArriveeLocale: String,
    )

    /**
     * Estime le vol en cours. Renvoie `null` tant qu'on ne peut rien affirmer
     * honnêtement : pas de destination, pas de point GPS, ou aucune vitesse de
     * vol (appareil encore au sol). La vitesse retenue est la moyenne des points
     * en vol (≥ [VITESSE_EN_VOL_KMH]) ; la vitesse instantanée ne sert que si
     * aucun point n'a encore atteint ce seuil.
     */
    fun estimation(
        depart: Aeroport?,
        arrivee: Aeroport?,
        points: List<PointVol>,
        dernier: PointVol?,
        maintenantMs: Long = System.currentTimeMillis(),
    ): Estimation? {
        if (arrivee == null || dernier == null) return null
        val distance = distanceRestanteKm(dernier.lat, dernier.lon, arrivee)
        // Déjà sur l'aéroport : zéro minute, quelle que soit la vitesse (au sol,
        // elle est trop faible pour servir de base à une estimation).
        if (distance <= 0.0) {
            return Estimation(
                distanceRestanteKm = 0.0,
                vitesseRetenueKmh = 0.0,
                minutes = 0,
                progression = 1.0,
                heureArriveeLocale = heureLocale(Instant.ofEpochMilli(maintenantMs), arrivee),
            )
        }
        val vitesses = points.map { it.vitesseSolKmh }.filter { it >= VITESSE_EN_VOL_KMH }
        val vitesse = when {
            vitesses.isNotEmpty() -> vitesses.average()
            dernier.vitesseSolKmh >= VITESSE_EN_VOL_KMH -> dernier.vitesseSolKmh
            else -> return null
        }
        val minutes = dureeRestanteMin(distance, vitesse, null) ?: return null
        val instant = Instant.ofEpochMilli(maintenantMs).plusSeconds(minutes * 60L)
        return Estimation(
            distanceRestanteKm = distance,
            vitesseRetenueKmh = vitesse,
            minutes = minutes,
            progression = progression(depart, arrivee, dernier.lat, dernier.lon),
            heureArriveeLocale = heureLocale(instant, arrivee),
        )
    }

    /**
     * Heure locale d'un instant dans le fuseau IANA de l'aéroport (avec le
     * repli par longitude de [PlanSommeil.fuseau] quand la base l'ignore).
     */
    fun heureLocale(instant: Instant, arrivee: Aeroport): String =
        LocalTime.ofInstant(instant, PlanSommeil.fuseau(arrivee)).format(HEURE)

    /**
     * Distance grand-cercle restante (en km) entre la position courante et
     * l'aéroport d'arrivée.
     */
    fun distanceRestanteKm(lat: Double, lon: Double, arrivee: Aeroport): Double =
        Geo.distanceKm(lat, lon, arrivee.lat, arrivee.lon)

    /**
     * Durée restante estimée, en minutes entières.
     *
     * - distance nulle → `0` (déjà arrivé, quelle que soit la vitesse) ;
     * - sinon, vitesse de référence = la vitesse moyenne si elle est fournie et
     *   exploitable (> 0), sinon la vitesse sol instantanée ;
     * - aucune vitesse exploitable (nulle ou absente) → `null` : on ne peut
     *   rien affirmer (appareil au sol ou GPS perdu).
     */
    fun dureeRestanteMin(distanceKm: Double, vitesseSolKmh: Double, vitesseMoyenneKmh: Double?): Int? {
        if (distanceKm <= 0.0) return 0
        val vitesse = when {
            vitesseMoyenneKmh != null && vitesseMoyenneKmh > 0.0 -> vitesseMoyenneKmh
            vitesseSolKmh > 0.0 -> vitesseSolKmh
            else -> return null
        }
        return (distanceKm / vitesse * 60.0).roundToInt()
    }

    /**
     * Part du trajet déjà parcourue, entre 0 et 1 : `1 − distance restante /
     * distance totale`. Sans départ ni arrivée, on ne peut pas calculer → 0 ;
     * un trajet de longueur nulle (départ = arrivée) est considéré comme
     * terminé → 1. La valeur est bornée : une position « au-delà » de
     * l'arrivée ne peut pas donner une progression négative.
     */
    fun progression(depart: Aeroport?, arrivee: Aeroport?, lat: Double, lon: Double): Double {
        if (depart == null || arrivee == null) return 0.0
        val totale = Geo.distanceKm(depart.lat, depart.lon, arrivee.lat, arrivee.lon)
        if (totale <= 0.0) return 1.0
        val restante = Geo.distanceKm(lat, lon, arrivee.lat, arrivee.lon)
        return (1.0 - restante / totale).coerceIn(0.0, 1.0)
    }

    /**
     * Résumé lisible en une ligne, du type « 412 km · 38 min · 640 km/h ».
     */
    fun resume(distanceKm: Double, minutes: Int, vitesseKmh: Double): String =
        "${distanceKm.roundToInt()} km · $minutes min · ${vitesseKmh.roundToInt()} km/h"
}
