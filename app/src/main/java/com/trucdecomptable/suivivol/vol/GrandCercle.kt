package com.trucdecomptable.suivivol.vol

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Géométrie du grand cercle entre deux aéroports.
 *
 * Tout est en degrés décimaux et en kilomètres, sans dépendance Android : la
 * carte n'a pas besoin de connaître les projections d'osmdroid pour tracer
 * l'arc, et les calculs restent testables en JUnit.
 *
 * Le rayon terrestre est celui du modèle sphérique usuel (6 371,008 km), le
 * même que [Geo.distanceKm] : les distances affichées restent cohérentes.
 */
object GrandCercle {

    private const val RAYON_KM = 6371.008

    /**
     * Points de l'arc, répartis régulièrement en angle, du départ vers
     * l'arrivée. [segments] points utiles, extrémités comprises.
     *
     * Interpolation sphérique (slerp) et non linéaire en latitude/longitude :
     * sur un long trajet, une interpolation naïve donne un arc qui passe à
     * côté de la route réelle.
     */
    fun points(
        departLat: Double,
        departLon: Double,
        arriveeLat: Double,
        arriveeLon: Double,
        segments: Int = 96,
    ): List<Pair<Double, Double>> {
        val n = segments.coerceIn(2, 720)
        val d = angleCentral(departLat, departLon, arriveeLat, arriveeLon)
        if (d < 1e-9) return listOf(departLat to departLon)

        val sinD = sin(d)
        val phi1 = Math.toRadians(departLat)
        val lambda1 = Math.toRadians(departLon)
        val phi2 = Math.toRadians(arriveeLat)
        val lambda2 = Math.toRadians(arriveeLon)

        return (0..n).map { i ->
            val f = i.toDouble() / n
            val a = sin((1 - f) * d) / sinD
            val b = sin(f * d) / sinD
            val x = a * cos(phi1) * cos(lambda1) + b * cos(phi2) * cos(lambda2)
            val y = a * cos(phi1) * sin(lambda1) + b * cos(phi2) * sin(lambda2)
            val z = a * sin(phi1) + b * sin(phi2)
            val phi = Math.toDegrees(kotlin.math.atan2(z, sqrt(x * x + y * y)))
            val lambda = Math.toDegrees(kotlin.math.atan2(y, x))
            phi to lambda
        }
    }

    /**
     * Part du trajet déjà parcourue, entre 0 et 1.
     *
     * On projette la position sur l'arc : c'est le point de l'arc le plus
     * proche, repéré par son rang. Un simple rapport des distances donnerait
     * un résultat faux dès que l'avion est décalé de la route (vent, attente).
     */
    fun fractionParcourue(
        departLat: Double,
        departLon: Double,
        arriveeLat: Double,
        arriveeLon: Double,
        posLat: Double,
        posLon: Double,
        segments: Int = 720,
    ): Double {
        val arc = points(departLat, departLon, arriveeLat, arriveeLon, segments)
        if (arc.size < 2) return 0.0
        var meilleur = 0
        var distanceMin = Double.MAX_VALUE
        arc.forEachIndexed { index, (lat, lon) ->
            val d = distanceKm(posLat, posLon, lat, lon)
            if (d < distanceMin) {
                distanceMin = d
                meilleur = index
            }
        }
        return meilleur.toDouble() / (arc.size - 1)
    }

    /** Distance en kilomètres le long du grand cercle. */
    fun distanceKm(
        departLat: Double,
        departLon: Double,
        arriveeLat: Double,
        arriveeLon: Double,
    ): Double = angleCentral(departLat, departLon, arriveeLat, arriveeLon) * RAYON_KM

    /** Écart angulaire (radians) entre deux points, formule de haversine. */
    private fun angleCentral(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
        // asin et non acos : avec acos, deux points identiques donnaient un
        // demi-tour du globe (20 000 km au lieu de 0).
        return 2 * kotlin.math.asin(kotlin.math.min(1.0, sqrt(a)))
    }

    /**
     * Décalage horaire approximatif d'un lieu, déduit de sa longitude.
     *
     * Suffisant pour afficher une heure d'arrivée « estimée » sur un vol
     * transatlantique (San Diego : -8 h, correct), mais faux en Europe où les
     * fuseaux suivent les frontières : l'appelant doit toujours annoncer cette
     * heure comme une estimation.
     */
    fun decalageHoraireEstime(longitude: Double): Int =
        Math.round(abs(longitude) / 15.0).toInt() * (if (longitude < 0) -1 else 1)
}
