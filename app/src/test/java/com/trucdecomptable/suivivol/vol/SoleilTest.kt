package com.trucdecomptable.suivivol.vol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import kotlin.math.cos
import kotlin.math.sin

/**
 * Le calcul solaire est vérifié contre des repères connus (solstices, midi
 * solaire à Paris), pas contre lui-même : une erreur de signe ou de méridien
 * se verrait tout de suite.
 */
class SoleilTest {

    private fun instant(texte: String): Long = Instant.parse(texte).toEpochMilli()

    @Test
    fun au_solstice_de_juin_le_soleil_est_au_dessus_du_tropique_du_cancer() {
        val position = Soleil.position(instant("2026-06-21T12:00:00Z"))
        assertEquals(23.44, position.declinaison, 0.15)
        // À midi UTC, le soleil est au zénith vers le méridien de Greenwich.
        assertEquals(0.0, position.longitudeSousSolaire, 1.0)
    }

    @Test
    fun au_solstice_de_decembre_le_soleil_est_au_dessus_du_tropique_du_capricorne() {
        val position = Soleil.position(instant("2026-12-21T12:00:00Z"))
        assertEquals(-23.44, position.declinaison, 0.15)
        assertEquals(0.0, position.longitudeSousSolaire, 1.0)
    }

    @Test
    fun la_hauteur_du_soleil_a_paris_un_3_decembre_est_celle_d_hiver() {
        // Midi solaire parisien : environ 19° au-dessus de l'horizon début décembre.
        val hauteur = Soleil.hauteur(48.85, 2.35, instant("2026-12-03T12:00:00Z"))
        assertEquals(18.9, hauteur, 0.8)
    }

    @Test
    fun le_point_sous_solaire_est_au_zenith_et_son_antipode_dans_la_nuit() {
        val ms = instant("2026-12-03T12:00:00Z")
        val position = Soleil.position(ms)
        val zenith = Soleil.hauteur(position.declinaison, position.longitudeSousSolaire, ms)
        assertEquals(90.0, zenith, 0.2)

        val antipode = Soleil.hauteur(
            -position.declinaison,
            position.longitudeSousSolaire + 180.0,
            ms,
        )
        assertEquals(-90.0, antipode, 0.2)
    }

    @Test
    fun un_decollage_de_cdg_a_6h55_en_decembre_est_de_nuit() {
        // 06:55 heure de Paris = 05:55 UTC : le soleil n'est pas encore levé.
        val ms = instant("2026-12-03T05:55:00Z")
        assertTrue(Soleil.estNuit(49.0097, 2.5479, ms))
        assertFalse(Soleil.estNuit(49.0097, 2.5479, instant("2026-12-03T12:00:00Z")))
    }

    @Test
    fun le_terminateur_passe_par_les_deux_poles_en_equinoxe_et_reste_borne() {
        var ms = instant("2026-03-20T12:00:00Z")
        var min = 91.0
        var max = -91.0
        Soleil.terminateur(ms).forEach { (lat, lon) ->
            assertTrue("latitude bornée en $lon", lat in -90.0..90.0)
            min = minOf(min, lat)
            max = maxOf(max, lat)
        }
        // Équinoxe : le terminateur est proche d'un méridien, donc il balaie
        // toute la plage de latitudes.
        assertTrue(max - min > 120.0)

        ms = instant("2026-12-21T12:00:00Z")
        val hiver = Soleil.terminateur(ms)
        assertTrue("la nuit englobe le pôle nord en hiver", hiver.last().first > 80.0)
    }

    @Test
    fun un_vol_cdg_san_de_decembre_decolle_de_nuit_et_atterrit_de_jour() {
        val depart = instant("2026-12-03T05:55:00Z")
        val arrivee = instant("2026-12-03T20:10:00Z")
        val bilan = Soleil.bilanVol(
            latDepart = 49.0097,
            lonDepart = 2.5479,
            latArrivee = 32.7338,
            lonArrivee = -117.1933,
            debutMs = depart,
            finMs = arrivee,
        )
        assertTrue("départ de nuit", bilan.nuitAuDepart)
        assertFalse("arrivée de jour", bilan.nuitALArrivee)
        assertTrue("une partie du vol est de nuit", bilan.minutesNuit > 0)
        assertTrue("une partie du vol est de jour", bilan.minutesJour > 0)
        assertEquals(
            "Décollage de nuit, atterrissage de jour",
            bilan.resume(),
        )
        val total = bilan.minutesNuit + bilan.minutesJour
        assertEquals(855.0, total.toDouble(), 2.0)
    }

    @Test
    fun un_vol_de_jour_ne_signale_aucune_nuit() {
        val bilan = Soleil.bilanVol(
            latDepart = 48.85,
            lonDepart = 2.35,
            latArrivee = 43.60,
            lonArrivee = 1.44,
            debutMs = instant("2026-06-21T08:00:00Z"),
            finMs = instant("2026-06-21T09:20:00Z"),
        )
        assertTrue(bilan.toutJour)
        assertEquals("Vol de jour de bout en bout", bilan.resume())
    }

    // ------------------------------------------------------------ nuit du globe

    /** Projette un point du globe sur le disque centré en (lat0, lon0). */
    private fun projeter(lat: Double, lon: Double, lat0: Double, lon0: Double): Pair<Double, Double> {
        val phi = Math.toRadians(lat)
        val lambda = Math.toRadians(lon)
        val p = doubleArrayOf(cos(phi) * cos(lambda), cos(phi) * sin(lambda), sin(phi))
        val phi0 = Math.toRadians(lat0)
        val lambda0 = Math.toRadians(lon0)
        val up = doubleArrayOf(cos(phi0) * cos(lambda0), cos(phi0) * sin(lambda0), sin(phi0))
        val est = doubleArrayOf(-sin(lambda0), cos(lambda0), 0.0)
        val nord = doubleArrayOf(
            -sin(phi0) * cos(lambda0),
            -sin(phi0) * sin(lambda0),
            cos(phi0),
        )
        fun dot(a: DoubleArray, b: DoubleArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
        return dot(p, est) to dot(p, nord)
    }

    private fun dansPolygone(point: Pair<Double, Double>, contour: List<Pair<Double, Double>>): Boolean {
        var dedans = false
        var j = contour.size - 1
        for (i in contour.indices) {
            val (xi, yi) = contour[i]
            val (xj, yj) = contour[j]
            if ((yi > point.second) != (yj > point.second)) {
                val x = (xj - xi) * (point.second - yi) / (yj - yi) + xi
                if (point.first < x) dedans = !dedans
            }
            j = i
        }
        return dedans
    }

    private val centreLat = 41.0
    private val centreLon = -57.0

    @Test
    fun tous_les_points_du_contour_de_nuit_sont_vraiment_dans_la_nuit() {
        // 23 h 30 UTC : il fait nuit sur l'Europe vue depuis l'Atlantique nord.
        val ms = instant("2026-12-03T23:30:00Z")
        val nuit = nuitGlobe(centreLat, centreLon, ms)
        assertTrue(nuit.nuitVisible)
        assertTrue("contour fermé", nuit.contour.size > 20)
        nuit.contour.forEach { (x, y) ->
            assertTrue("point dans le disque", x * x + y * y <= 1.0001)
            // Retour au point du globe : z vers l'écran, puis latitude/longitude.
            val z = kotlin.math.sqrt((1.0 - x * x - y * y).coerceAtLeast(0.0))
            val phi0 = Math.toRadians(centreLat)
            val lambda0 = Math.toRadians(centreLon)
            val up = doubleArrayOf(cos(phi0) * cos(lambda0), cos(phi0) * sin(lambda0), sin(phi0))
            val est = doubleArrayOf(-sin(lambda0), cos(lambda0), 0.0)
            val nord = doubleArrayOf(
                -sin(phi0) * cos(lambda0),
                -sin(phi0) * sin(lambda0),
                cos(phi0),
            )
            val monde = doubleArrayOf(
                x * est[0] + y * nord[0] + z * up[0],
                x * est[1] + y * nord[1] + z * up[1],
                x * est[2] + y * nord[2] + z * up[2],
            )
            val lat = Math.toDegrees(kotlin.math.asin(monde[2].coerceIn(-1.0, 1.0)))
            val lon = Math.toDegrees(kotlin.math.atan2(monde[1], monde[0]))
            // Les points sont échantillonnés tous les 2°, donc un sommet peut tomber
            // à un degré du jour : on tolère cette marge, pas un point franc.
            assertTrue(
                "le contour doit border la nuit (lat=%f lon=%f, hauteur %.1f)"
                    .format(lat, lon, Soleil.hauteur(lat, lon, ms)),
                Soleil.hauteur(lat, lon, ms) < 2.0,
            )
        }
    }

    @Test
    fun paris_est_dans_la_zone_de_nuit_a_23h30_et_au_jour_a_15h() {
        // Deux heures, un même point de l'écran : la réponse doit basculer.
        val nuit = nuitGlobe(centreLat, centreLon, instant("2026-12-03T23:30:00Z"))
        val parisNuit = projeter(48.85, 2.35, centreLat, centreLon)
        assertTrue("Paris de nuit à 23 h 30 UTC", dansPolygone(parisNuit, nuit.contour))

        val jour = nuitGlobe(centreLat, centreLon, instant("2026-12-03T15:07:00Z"))
        val parisJour = projeter(48.85, 2.35, centreLat, centreLon)
        assertFalse("Paris au jour à 15 h 07 UTC", dansPolygone(parisJour, jour.contour))
    }

    @Test
    fun le_point_oppose_au_soleil_est_toujours_dans_la_nuit() {
        val ms = instant("2026-12-03T23:30:00Z")
        val position = Soleil.position(ms)
        val nuit = nuitGlobe(centreLat, centreLon, ms)
        val antipode = projeter(
            -position.declinaison,
            position.longitudeSousSolaire + 180.0,
            centreLat,
            centreLon,
        )
        assertTrue("antipode du soleil dans la nuit", dansPolygone(antipode, nuit.contour))
        assertTrue(
            "antipode du soleil visible sur ce globe",
            antipode.first * antipode.first + antipode.second * antipode.second < 1.0,
        )
    }

    @Test
    fun le_polygone_de_nuit_de_la_carte_entoure_bien_les_zones_sombres() {
        val ms = instant("2026-12-03T15:40:00Z")
        val contour = Soleil.terminateur(ms)
        // Fermeture par le pôle de nuit, comme sur la carte.
        val polygone = contour

        // Dans un repère x = longitude, y = latitude (Mercator déroulé).
        fun dedans(lat: Double, lon: Double): Boolean {
            var resultat = false
            var j = polygone.size - 1
            for (i in polygone.indices) {
                val (yi, xi) = polygone[i]
                val (yj, xj) = polygone[j]
                if ((yi > lat) != (yj > lat)) {
                    val x = (xj - xi) * (lat - yi) / (yj - yi) + xi
                    if (lon < x) resultat = !resultat
                }
                j = i
            }
            return resultat
        }

        // Arctique en décembre : nuit. Pôle sud : jour polaire.
        assertTrue("pôle nord dans la nuit", dedans(88.0, -55.0))
        assertFalse("pôle sud au jour", dedans(-88.0, -55.0))
        // Point sous le soleil : jour. Son antipode : nuit.
        val soleil = Soleil.position(ms)
        assertFalse(
            "point subsolaire au jour",
            dedans(soleil.declinaison, soleil.longitudeSousSolaire),
        )
        assertTrue(
            "antipode du soleil dans la nuit",
            dedans(-soleil.declinaison, soleil.longitudeSousSolaire + 180.0),
        )
    }
}
