package com.trucdecomptable.suivivol.vol

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Position du soleil, calculée localement (algorithme NOAA simplifié).
 *
 * Précision de l'ordre de 0,5° : largement suffisant pour savoir s'il fait
 * jour sur un point du globe, et sans réseau ni dépendance.
 */
data class PositionSoleil(
    /** Déclinaison, en degrés : +23,4 au solstice d'été, -23,4 en hiver. */
    val declinaison: Double,
    /** Longitude du point où le soleil est au zénith, en degrés. */
    val longitudeSousSolaire: Double,
)

object Soleil {

    /** Azimut du soleil sous l'horizon retenu pour « il fait nuit » (réfraction incluse). */
    const val HAUTEUR_NUIT = -0.833

    fun position(ms: Long): PositionSoleil {
        val joursJulien = ms / 86_400_000.0 + 2_440_587.5
        val n = joursJulien - 2_451_545.0

        val longitudeMoyenne = (280.460 + 0.9856474 * n) % 360.0
        val anomalieMoyenne = Math.toRadians((357.528 + 0.9856003 * n) % 360.0)
        val longitudeEcliptique = Math.toRadians(
            longitudeMoyenne +
                1.915 * sin(anomalieMoyenne) +
                0.020 * sin(2 * anomalieMoyenne),
        )
        val obliquite = Math.toRadians(23.439 - 0.0000004 * n)

        val declinaison = Math.toDegrees(
            asin(sin(obliquite) * sin(longitudeEcliptique)),
        )
        val ascensionDroite = Math.toDegrees(
            atan2(cos(obliquite) * sin(longitudeEcliptique), cos(longitudeEcliptique)),
        )
        val tempsSideralGreenwich = (18.697374558 + 24.06570982441908 * n) % 24.0
        val longitude = normaliser(ascensionDroite - tempsSideralGreenwich * 15.0)

        return PositionSoleil(declinaison, longitude)
    }

    /** Hauteur du soleil au-dessus de l'horizon, en degrés (négative la nuit). */
    fun hauteur(lat: Double, lon: Double, ms: Long): Double {
        val soleil = position(ms)
        return hauteur(lat, lon, soleil)
    }

    fun hauteur(lat: Double, lon: Double, soleil: PositionSoleil): Double {
        val phi = Math.toRadians(lat)
        val delta = Math.toRadians(soleil.declinaison)
        val ecart = Math.toRadians(normaliser(lon - soleil.longitudeSousSolaire))
        val sinus = sin(phi) * sin(delta) + cos(phi) * cos(delta) * cos(ecart)
        return Math.toDegrees(asin(sinus.coerceIn(-1.0, 1.0)))
    }

    fun estNuit(lat: Double, lon: Double, ms: Long): Boolean =
        hauteur(lat, lon, ms) < HAUTEUR_NUIT

    /**
     * Trajectoire de la nuit sur une carte Mercator : latitude du terminateur
     * pour chaque longitude, puis fermeture par le pôle plongé dans l'obscurité.
     *
     * Sert à remplir la zone de nuit côté fond de carte. [pasDegres] règle la
     * finesse du tracé (2° suffit très largement à l'écran).
     */
    fun terminateur(ms: Long, pasDegres: Int = 2): List<Pair<Double, Double>> {
        val soleil = position(ms)
        val tangente = kotlin.math.tan(Math.toRadians(soleil.declinaison))
        val points = mutableListOf<Pair<Double, Double>>()
        var lon = -180
        while (lon <= 180) {
            val heure = Math.toRadians(lon - soleil.longitudeSousSolaire)
            val lat = if (abs(tangente) < 1e-6) {
                if (cos(heure) > 0) -89.5 else 89.5
            } else {
                Math.toDegrees(kotlin.math.atan(-cos(heure) / tangente))
            }
            points.add(lat.coerceIn(-89.5, 89.5) to lon.toDouble())
            lon += pasDegres
        }
        // Fermeture par le pôle de nuit : un coin à chaque bord de la carte,
        // sinon le polygone referme par une diagonale en travers du monde.
        val poleNuit = if (soleil.declinaison > 0) -89.5 else 89.5
        points.add(poleNuit to 180.0)
        points.add(poleNuit to -180.0)
        return points
    }

    /**
     * Bilan de lumière sur un trajet : part du vol dans l'obscurité, et
     * état du soleil au départ comme à l'arrivée.
     */
    fun bilanVol(
        latDepart: Double,
        lonDepart: Double,
        latArrivee: Double,
        lonArrivee: Double,
        debutMs: Long,
        finMs: Long,
        echantillons: Int = 90,
    ): LumiereVol {
        val duree = (finMs - debutMs).coerceAtLeast(1L)
        val points = GrandCercle.points(latDepart, lonDepart, latArrivee, lonArrivee, echantillons)
        var nuit = 0
        var jour = 0
        var premierChangement: Int? = null
        var etaitNuit: Boolean? = null
        val denominateur = (points.size - 1).coerceAtLeast(1)
        points.forEachIndexed { i, (lat, lon) ->
            val instant = debutMs + duree * i / denominateur
            val nuitIci = estNuit(lat, lon, instant)
            if (premierChangement == null && etaitNuit != null && etaitNuit != nuitIci) {
                premierChangement = i
            }
            etaitNuit = nuitIci
            if (nuitIci) nuit++ else jour++
        }
        val total = (nuit + jour).coerceAtLeast(1)
        val minutes = (duree / 60_000L).toInt()
        return LumiereVol(
            minutesNuit = (minutes * nuit.toDouble() / total).toInt(),
            minutesJour = (minutes * jour.toDouble() / total).toInt(),
            nuitAuDepart = estNuit(latDepart, lonDepart, debutMs),
            nuitALArrivee = estNuit(latArrivee, lonArrivee, finMs),
            premierChangement = premierChangement,
        )
    }

    private fun normaliser(degres: Double): Double {
        var valeur = degres % 360.0
        if (valeur > 180.0) valeur -= 360.0
        if (valeur < -180.0) valeur += 360.0
        return valeur
    }
}

/**
 * Contour de la nuit visible sur un globe centré en (lat0, lon0), en
 * coordonnées disque : x vers l'est, y vers le nord, rayon 1.
 *
 * Le terminateur est un grand cercle : un morceau de son ellipse suffit à
 * border la nuit, complété par un morceau du limbe. Tout point renvoyé
 * appartient à l'hémisphère de nuit (vérifié par les tests), ce qui évite de
 * remplir le mauvais côté.
 */
data class NuitGlobe(
    /** Contour fermé à remplir, [] si rien à remplir. */
    val contour: List<Pair<Double, Double>> = emptyList(),
    /** Partie du terminateur, pour le liseré. */
    val terminateur: List<Pair<Double, Double>> = emptyList(),
    /** Vrai quand tout le disque visible est dans la nuit. */
    val toutNuit: Boolean = false,
    /** Faux quand tout le disque visible est au jour. */
    val nuitVisible: Boolean = false,
)

fun nuitGlobe(lat0: Double, lon0: Double, ms: Long): NuitGlobe {
    val soleil = Soleil.position(ms)
    val s = vecteur(soleil.declinaison, soleil.longitudeSousSolaire)
    val up = vecteur(lat0, lon0)
    val lambda0 = Math.toRadians(lon0)
    val phi0 = Math.toRadians(lat0)
    val est = doubleArrayOf(-sin(lambda0), cos(lambda0), 0.0)
    val nord = doubleArrayOf(-sin(phi0) * cos(lambda0), -sin(phi0) * sin(lambda0), cos(phi0))

    val sUp = produit(s, up)
    if (sUp > 0.9995) return NuitGlobe(nuitVisible = false)
    if (sUp < -0.9995) return NuitGlobe(toutNuit = true, nuitVisible = true)

    var a = produitVectoriel(s, up)
    if (norme(a) < 1e-6) a = produitVectoriel(s, est)
    a = normaliser(a)
    val b = normaliser(produitVectoriel(s, a))

    data class Echantillon(val x: Double, val y: Double, val up: Double)

    val brut = (0 until 360 step 2).map { degres ->
        val t = Math.toRadians(degres.toDouble())
        val q = doubleArrayOf(
            a[0] * cos(t) + b[0] * sin(t),
            a[1] * cos(t) + b[1] * sin(t),
            a[2] * cos(t) + b[2] * sin(t),
        )
        Echantillon(produit(q, est), produit(q, nord), produit(q, up))
    }
    val coupure = brut.indexOfFirst { it.up <= 0.0 }
    if (coupure < 0) return NuitGlobe(nuitVisible = false)
    // On repart juste après la coupure : le premier point de la liste décalée
    // est de nuit, c'est le suivant qui ouvre la bande visible.
    val visibles = (brut.drop(coupure) + brut.take(coupure))
        .dropWhile { it.up <= 0.0 }
        .takeWhile { it.up > 0.0 }
    if (visibles.size < 2) return NuitGlobe(nuitVisible = false)

    val sEst = produit(s, est)
    val sNord = produit(s, nord)
    val terminateur = visibles.map { it.x to it.y }
    val contour = terminateur.toMutableList()

    // Fermeture par le limbe, en passant du côté opposé au soleil.
    val angleDernier = atan2(visibles.last().y, visibles.last().x)
    val anglePremier = atan2(visibles.first().y, visibles.first().x)
    var delta = anglePremier - angleDernier
    while (delta <= -Math.PI) delta += 2 * Math.PI
    while (delta > Math.PI) delta -= 2 * Math.PI
    val milieu = angleDernier + delta / 2
    val milieuEstJour = cos(milieu) * sEst + sin(milieu) * sNord > 0
    val parcours = if (milieuEstJour) {
        delta - 2 * Math.PI * if (delta > 0) 1 else -1
    } else {
        delta
    }
    val etapes = 72
    for (i in 1..etapes) {
        val angle = angleDernier + parcours * i / etapes
        contour.add(cos(angle) to sin(angle))
    }
    return NuitGlobe(contour = contour, terminateur = terminateur, nuitVisible = true)
}

private fun vecteur(lat: Double, lon: Double): DoubleArray {
    val phi = Math.toRadians(lat)
    val lambda = Math.toRadians(lon)
    return doubleArrayOf(cos(phi) * cos(lambda), cos(phi) * sin(lambda), sin(phi))
}

private fun produit(a: DoubleArray, b: DoubleArray): Double =
    a[0] * b[0] + a[1] * b[1] + a[2] * b[2]

private fun produitVectoriel(a: DoubleArray, b: DoubleArray): DoubleArray = doubleArrayOf(
    a[1] * b[2] - a[2] * b[1],
    a[2] * b[0] - a[0] * b[2],
    a[0] * b[1] - a[1] * b[0],
)

private fun norme(a: DoubleArray): Double = sqrt(produit(a, a))

private fun normaliser(a: DoubleArray): DoubleArray {
    val n = norme(a)
    if (n < 1e-9) return doubleArrayOf(0.0, 0.0, 0.0)
    return doubleArrayOf(a[0] / n, a[1] / n, a[2] / n)
}

/** Ce que le vol donnera côté lumière. */
data class LumiereVol(
    val minutesNuit: Int,
    val minutesJour: Int,
    val nuitAuDepart: Boolean,
    val nuitALArrivee: Boolean,
    val premierChangement: Int? = null,
) {
    val toutJour: Boolean get() = minutesNuit == 0
    val toutNuit: Boolean get() = minutesJour == 0

    /** Phrase courte pour le bandeau du trajet. */
    fun resume(): String = when {
        toutJour -> "Vol de jour de bout en bout"
        toutNuit -> "Vol de nuit de bout en bout"
        nuitAuDepart && nuitALArrivee -> "Vol de nuit, avec du jour entre les deux"
        !nuitAuDepart && !nuitALArrivee -> "Vol de jour, avec de la nuit entre les deux"
        nuitAuDepart -> "Décollage de nuit, atterrissage de jour"
        else -> "Décollage de jour, atterrissage de nuit"
    }

    /** Détail : « 3 h 20 de nuit sur 11 h 15 ». */
    fun detail(): String {
        val total = minutesNuit + minutesJour
        if (total <= 0) return ""
        return quandTexte(minutesNuit) + " de nuit sur " + quandTexte(total)
    }

    private fun quandTexte(minutes: Int): String {
        if (minutes < 60) return "$minutes min"
        val heures = minutes / 60
        val reste = minutes % 60
        return if (reste == 0) "$heures h" else "$heures h ${reste.toString().padStart(2, '0')}"
    }
}
