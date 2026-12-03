package com.trucdecomptable.suivivol.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import com.trucdecomptable.suivivol.data.Aeroport
import com.trucdecomptable.suivivol.vol.GrandCercle
import com.trucdecomptable.suivivol.vol.PointVol
import com.trucdecomptable.suivivol.vol.Soleil
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Côtes du monde, Natural Earth 110m (domaine public), embarquées dans les
 * assets sous forme de polylignes « lon,lat;lon,lat ».
 *
 * 134 tracés et 5 128 points pour 55 Ko : assez pour reconnaître les
 * continents sur un globe de téléphone, assez léger pour ne pas peser dans
 * l'APK. La lecture est faite une seule fois, puis gardée en mémoire.
 */
object CotesDuMonde {

    @Volatile
    private var cache: List<FloatArray>? = null

    fun charger(contexte: Context): List<FloatArray> {
        cache?.let { return it }
        val lues = try {
            contexte.assets.open("cotes.txt").bufferedReader().useLines { lignes ->
                lignes.mapNotNull { ligne ->
                    if (ligne.isBlank()) return@mapNotNull null
                    val morceaux = ligne.split(';')
                    if (morceaux.size < 2) return@mapNotNull null
                    val valeurs = FloatArray(morceaux.size * 2)
                    morceaux.forEachIndexed { i, point ->
                        val virgule = point.indexOf(',')
                        if (virgule <= 0) return@mapNotNull null
                        valeurs[i * 2] = point.substring(0, virgule).toFloatOrNull() ?: return@mapNotNull null
                        valeurs[i * 2 + 1] = point.substring(virgule + 1).toFloatOrNull() ?: return@mapNotNull null
                    }
                    valeurs
                }.toList()
            }
        } catch (_: Throwable) {
            emptyList()
        }
        cache = lues
        return lues
    }
}

/** État de rotation du globe, exprimé par le point placé au centre. */
private class RotationGlobe(var lat: Float = 30f, var lon: Float = -40f)

/**
 * Globe terrestre en projection orthographique.
 *
 * Pas d'OpenGL : la sphère est un disque dégradé, les côtes sont projetées à la
 * main. Le résultat se tourne au doigt et suffit à lire une route
 * intercontinentale, pour 55 Ko de données et aucune dépendance.
 *
 * [suivre] recentre le globe sur l'avion quand il est fourni.
 */
@Composable
fun VueGlobe(
    depart: Aeroport?,
    arrivee: Aeroport?,
    dernier: PointVol?,
    modifier: Modifier = Modifier,
    suivre: Boolean = true,
    instantMs: Long = System.currentTimeMillis(),
) {
    val contexte = LocalContext.current
    val cotes = remember { CotesDuMonde.charger(contexte) }
    val rotation = remember { RotationGlobe() }
    // Redessine quand la rotation change : la classe n'est pas observable,
    // d'où ce compteur d'état mis à jour à chaque geste.
    var version by remember { mutableStateOf(0) }

    // Cadrage initial : milieu de la route, pour voir les deux extrémités.
    LaunchedEffect(depart?.code, arrivee?.code) {
        if (depart != null && arrivee != null) {
            val arc = GrandCercle.points(depart.lat, depart.lon, arrivee.lat, arrivee.lon, 2)
            if (arc.size >= 2) {
                rotation.lat = ((arc[0].first + arc[1].first) / 2).toFloat()
                rotation.lon = milieuLongitude(arc[0].second, arc[1].second).toFloat()
                version++
            }
        }
    }

    // Suivi : le globe se recentre doucement sur l'avion quand il sort du
    // disque visible, sans empêcher la rotation manuelle entre-temps.
    LaunchedEffect(dernier?.lat, dernier?.lon, suivre) {
        if (!suivre || dernier == null) return@LaunchedEffect
        val ecart = ecartAngulaire(rotation.lat.toDouble(), rotation.lon.toDouble(), dernier.lat, dernier.lon)
        if (ecart > 70.0) {
            rotation.lat = dernier.lat.toFloat()
            rotation.lon = dernier.lon.toFloat()
            version++
        }
    }

    Canvas(
        modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectDragGestures { changement, delta ->
                    changement.consume()
                    // 200 px de glissement font un demi-tour : au-delà, le
                    // globe tourne trop vite pour être contrôlable au doigt.
                    rotation.lon -= delta.x / 200f * 180f
                    rotation.lat = (rotation.lat + delta.y / 200f * 180f).coerceIn(-85f, 85f)
                    rotation.lon = ((rotation.lon + 540f) % 360f) - 180f
                    version++
                }
            },
    ) {
        // Lu ici pour que le dessin soit relancé à chaque geste : la rotation
        // vit dans une classe simple, donc invisible pour Compose.
        @Suppress("UNUSED_VARIABLE") val declencheur = version
        val rayon = size.minDimension / 2f * 0.92f
        val centre = Offset(size.width / 2f, size.height / 2f)
        dessinerSphere(centre, rayon)
        dessinerGrille(centre, rayon, rotation)
        dessinerCotes(centre, rayon, rotation, cotes)
        dessinerNuit(centre, rayon, rotation, instantMs)
        dessinerRoute(centre, rayon, rotation, depart, arrivee, dernier)
    }
}

/** Disque du globe : océan sombre, éclairage en haut à gauche. */
private fun DrawScope.dessinerSphere(centre: Offset, rayon: Float) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF16324F), Color(0xFF0A1A2A), Color(0xFF050B12)),
            center = Offset(centre.x - rayon * 0.30f, centre.y - rayon * 0.35f),
            radius = rayon * 1.7f,
        ),
        radius = rayon,
        center = centre,
    )
    drawCircle(
        color = Color(0xFF3E5A78),
        radius = rayon,
        center = centre,
        style = Stroke(width = 2f),
    )
}

/** Méridiens et parallèles tous les 30°, estompés. */
private fun DrawScope.dessinerGrille(centre: Offset, rayon: Float, rotation: RotationGlobe) {
    val couleur = Color(0x22FFFFFF)
    for (lon in -180..180 step 30) {
        val chemin = Path()
        var premier = true
        var lat = -80.0
        while (lat <= 80.0) {
            val p = projeter(lat, lon.toDouble(), rotation, centre, rayon)
            if (p != null) {
                if (premier) {
                    chemin.moveTo(p.x, p.y)
                    premier = false
                } else {
                    chemin.lineTo(p.x, p.y)
                }
            } else {
                premier = true
            }
            lat += 4.0
        }
        drawPath(chemin, couleur, style = Stroke(width = 1f))
    }
    for (lat in -60..60 step 30) {
        val chemin = Path()
        var premier = true
        var lon = -180.0
        while (lon <= 180.0) {
            val p = projeter(lat.toDouble(), lon, rotation, centre, rayon)
            if (p != null) {
                if (premier) {
                    chemin.moveTo(p.x, p.y)
                    premier = false
                } else {
                    chemin.lineTo(p.x, p.y)
                }
            } else {
                premier = true
            }
            lon += 4.0
        }
        drawPath(chemin, couleur, style = Stroke(width = 1f))
    }
}

/** Silhouettes des continents. */
private fun DrawScope.dessinerCotes(
    centre: Offset,
    rayon: Float,
    rotation: RotationGlobe,
    cotes: List<FloatArray>,
) {
    val couleur = Color(0xFFBFCBD8)
    val style = Stroke(width = 1.6f)
    cotes.forEach { trace ->
        val chemin = Path()
        var premier = true
        var i = 0
        while (i < trace.size - 1) {
            val p = projeter(trace[i + 1].toDouble(), trace[i].toDouble(), rotation, centre, rayon)
            if (p != null) {
                if (premier) {
                    chemin.moveTo(p.x, p.y)
                    premier = false
                } else {
                    chemin.lineTo(p.x, p.y)
                }
            } else {
                premier = true
            }
            i += 2
        }
        drawPath(chemin, couleur, style = style)
    }
}

/** Arc grand cercle, marqueurs de départ et d'arrivée, avion. */
private fun DrawScope.dessinerRoute(
    centre: Offset,
    rayon: Float,
    rotation: RotationGlobe,
    depart: Aeroport?,
    arrivee: Aeroport?,
    dernier: PointVol?,
) {
    if (depart != null && arrivee != null) {
        val arc = GrandCercle.points(depart.lat, depart.lon, arrivee.lat, arrivee.lon, 180)
        val bord = Path()
        val coeur = Path()
        var premier = true
        arc.forEach { (lat, lon) ->
            val p = projeter(lat, lon, rotation, centre, rayon)
            if (p != null) {
                if (premier) {
                    bord.moveTo(p.x, p.y)
                    coeur.moveTo(p.x, p.y)
                    premier = false
                } else {
                    bord.lineTo(p.x, p.y)
                    coeur.lineTo(p.x, p.y)
                }
            } else {
                premier = true
            }
        }
        drawPath(bord, Color(0xFFFFFFFF), style = Stroke(width = 7f))
        drawPath(coeur, Color(0xFF1E88E5), style = Stroke(width = 3.5f))

        projeter(depart.lat, depart.lon, rotation, centre, rayon)?.let {
            drawCircle(Color(0xFF9E9E9E), radius = 6f, center = it)
        }
        projeter(arrivee.lat, arrivee.lon, rotation, centre, rayon)?.let {
            drawCircle(Color(0xFF2E7D32), radius = 7f, center = it)
        }
    }

    dernier?.let { point ->
        projeter(point.lat, point.lon, rotation, centre, rayon)?.let { p ->
            drawCircle(Color(0x33000000), radius = 13f, center = p)
            drawCircle(Color(0xFFFF4B3E), radius = 8f, center = p)
            drawCircle(Color.White, radius = 3.2f, center = p)
        }
    }
}

/**
 * Hémisphère de nuit, posé sur le disque.
 *
 * Le terminateur est un grand cercle : sa projection est une ellipse, et la
 * partie visible de la nuit est bordée par un morceau de cette ellipse et un
 * morceau du limbe. On assemble les deux pour remplir la zone d'un noir
 * translucide, avec un liseré ambré sur la ligne du jour.
 */
private fun DrawScope.dessinerNuit(
    centre: Offset,
    rayon: Float,
    rotation: RotationGlobe,
    ms: Long,
) {
    val nuit = com.trucdecomptable.suivivol.vol.nuitGlobe(
        lat0 = rotation.lat.toDouble(),
        lon0 = rotation.lon.toDouble(),
        ms = ms,
    )
    if (!nuit.nuitVisible) return
    if (nuit.toutNuit) {
        drawCircle(Color(0xB3000812), radius = rayon, center = centre)
        return
    }
    if (nuit.contour.size < 3) return

    fun ecran(x: Double, y: Double): Offset =
        Offset(centre.x + rayon * x.toFloat(), centre.y - rayon * y.toFloat())

    val chemin = Path()
    nuit.contour.forEachIndexed { i, (x, y) ->
        val p = ecran(x, y)
        if (i == 0) chemin.moveTo(p.x, p.y) else chemin.lineTo(p.x, p.y)
    }
    chemin.close()
    drawPath(chemin, Color(0xB8000812))

    // Liseré ambré sur la ligne du jour.
    val ligne = Path()
    nuit.terminateur.forEachIndexed { i, (x, y) ->
        val p = ecran(x, y)
        if (i == 0) ligne.moveTo(p.x, p.y) else ligne.lineTo(p.x, p.y)
    }
    drawPath(ligne, Color(0x66FFB74D), style = Stroke(width = 2f))
}

/**
 * Projection orthographique : renvoie null quand le point est passé derrière
 * l'horizon, ce qui coupe proprement les tracés au bord du disque.
 */
private fun projeter(
    lat: Double,
    lon: Double,
    rotation: RotationGlobe,
    centre: Offset,
    rayon: Float,
): Offset? {
    val phi = Math.toRadians(lat)
    val lambda = Math.toRadians(lon)
    val phi0 = Math.toRadians(rotation.lat.toDouble())
    val lambda0 = Math.toRadians(rotation.lon.toDouble())
    val cosC = sin(phi0) * sin(phi) + cos(phi0) * cos(phi) * cos(lambda - lambda0)
    if (cosC < 0.02) return null
    val x = cos(phi) * sin(lambda - lambda0)
    val y = cos(phi0) * sin(phi) - sin(phi0) * cos(phi) * cos(lambda - lambda0)
    return Offset(
        centre.x + (rayon * x).toFloat(),
        centre.y - (rayon * y).toFloat(),
    )
}

/** Écart angulaire en degrés entre deux points. */
private fun ecartAngulaire(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2) * sin(dLat / 2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
    return Math.toDegrees(2 * kotlin.math.asin(kotlin.math.min(1.0, kotlin.math.sqrt(a))))
}

/** Milieu de deux longitudes, en passant par le méridien le plus court. */
private fun milieuLongitude(lon1: Double, lon2: Double): Double {
    val ecart = ((lon2 - lon1 + 540.0) % 360.0) - 180.0
    return ((lon1 + ecart / 2 + 540.0) % 360.0) - 180.0
}
