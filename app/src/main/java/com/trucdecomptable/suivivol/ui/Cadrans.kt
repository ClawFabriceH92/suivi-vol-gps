package com.trucdecomptable.suivivol.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trucdecomptable.suivivol.data.Cadrans
import com.trucdecomptable.suivivol.data.PLACEMENTS_DEFAUT
import com.trucdecomptable.suivivol.data.PlacementCadran
import com.trucdecomptable.suivivol.vol.CadranMath
import com.trucdecomptable.suivivol.vol.PointVol
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// --- Palette d'instruments : fonds sombres, aiguille rouge, plages normalisées ---
private val FOND_CADRE = Color(0xFF1B2231)
private val FOND_CADRAN = Color(0xFF0A0D14)
private val FOND_DEGRADE = Color(0xFF161D2B)
private val LUNETTE = Color(0xFF39435A)
private val LUNETTE_HAUTE = Color(0xFF6B7893)
private val GRADUATION = Color(0xFFB8C6DC)
private val GRADUATION_FINE = Color(0x66B8C6DC)
private val AIGUILLE = Color(0xFFFF4B3E)
private val AIGUILLE_OMBRE = Color(0x66000000)
private val MOYEU = Color(0xFFE9EFF8)
private val TEXTE_CADRAN = Color(0xFFE9EFF8)
private val TEXTE_DISCRET = Color(0xFF8FA0BA)
private val VERT_PLAGE = Color(0xFF35D07F)
private val JAUNE_PLAGE = Color(0xFFF2C14E)

/** Côté minimal d'un cadran : en dessous, les graduations deviennent illisibles. */
private val COTE_MIN_CADRAN = 118.dp

/** Plage colorée d'un cadran (début, fin, couleur). */
private data class Plage(val debut: Double, val fin: Double, val couleur: Color)

/**
 * Tableau de bord « avion » : quatre instruments posés librement sur la carte.
 *
 * Les positions et les tailles viennent de [placements], exprimées en fractions
 * du conteneur et persistées, donc identiques d'un téléphone à l'autre. En
 * [modeEdition], chaque cadran se déplace au doigt et se redimensionne par sa
 * poignée en bas à droite. Hors édition, les cadrans ne consomment AUCUN geste :
 * la carte reste manipulable dessous, y compris en pinçant sur un cadran.
 *
 * [plafondAltitude] et [plafondVitesse] viennent du maximum observé pendant le
 * vol : les échelles restent lisibles pour un avion léger (0 à 5 000 m) comme
 * pour un liner (0 à 12 000 m), sans que l'aiguille reste collée au début.
 */
@Composable
fun TableauDeBord(
    dernier: PointVol?,
    modifier: Modifier = Modifier,
    /** Opacité des panneaux, en pourcentage : 100 = opaques, 0 = invisibles. */
    opacitePanneaux: Int = 85,
    placements: Map<String, PlacementCadran> = PLACEMENTS_DEFAUT,
    /** Disposition utilisée quand l'écran est plus large que haut. */
    placementsPaysage: Map<String, PlacementCadran> = placements,
    modeEdition: Boolean = false,
    plafondAltitude: Double = 0.0,
    plafondVitesse: Double = 0.0,
    /** Cadrans affichés en petit ; toucher l'un d'eux l'agrandit au centre. */
    compact: Boolean = false,
    onPlacement: (String, PlacementCadran, Boolean) -> Unit = { _, _, _ -> },
) {
    val alpha = opacitePanneaux.coerceIn(0, 100) / 100f * 0.94f
    val densite = LocalDensity.current

    BoxWithConstraints(modifier) {
        val largeur = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val hauteur = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        // En paysage, une grille 2 x 2 ne tient pas : les lignes se chevauchent.
        // Chaque orientation garde donc sa propre disposition, mémorisée.
        val paysage = largeur > hauteur
        val disposition = if (paysage) placementsPaysage else placements
        val coteMinPx = with(densite) { COTE_MIN_CADRAN.toPx() }
        val coteMaxPx = (min(largeur, hauteur) * 0.92f).coerceAtLeast(coteMinPx)
        // Poignée de redimensionnement : 44 dp de côté, la taille d'un doigt.
        val poigneePx = with(densite) { 44.dp.toPx() }

        // Cadran agrandi au doigt : un seul à la fois, refermé au second appui.
        var agrandi by remember { mutableStateOf<String?>(null) }
        val reduit = compact && !modeEdition && agrandi == null

        if (agrandi != null) {
            // Voile : le cadran agrandi se détache, le reste de l'écran s'efface.
            Box(
                Modifier.matchParentSize()
                    .background(Color(0x99000000))
                    .clickable { agrandi = null },
            )
        }

        // Le cadran agrandi est dessiné en dernier, donc au-dessus des autres.
        Cadrans.TOUS.sortedBy { if (it == agrandi) 1 else 0 }.forEach { id ->
            val place = disposition[id] ?: PLACEMENTS_DEFAUT.getValue(id)

            // Décalages du geste en cours : appliqués par-dessus la position
            // enregistrée, puis validés une seule fois au relâchement.
            var deplacement by remember(id) { mutableStateOf(Offset.Zero) }
            var gainTaille by remember(id) { mutableStateOf(0f) }
            var redimensionne by remember(id) { mutableStateOf(false) }

            // La taille se mesure sur le plus petit côté : en paysage, se
            // baser sur la largeur donnait des cadrans plus hauts que l'écran.
            val coteBase = place.taille * min(largeur, hauteur) + gainTaille
            val taillePx = when {
                id == agrandi -> min(largeur, hauteur) * 0.88f
                // Réduit : environ la moitié du cadran, borné pour rester
                // lisible sans pour autant occuper l'écran.
                reduit -> (coteBase * 0.58f).coerceIn(largeur * 0.16f, largeur * 0.30f)
                else -> coteBase.coerceIn(coteMinPx, coteMaxPx)
            }
            val centreX = if (id == agrandi) largeur / 2f else place.cx * largeur + deplacement.x
            val centreY = if (id == agrandi) hauteur / 2f else place.cy * hauteur + deplacement.y
            val gauche = (centreX - taillePx / 2f).coerceIn(0f, (largeur - taillePx).coerceAtLeast(0f))
            val haut = (centreY - taillePx / 2f).coerceIn(0f, (hauteur - taillePx).coerceAtLeast(0f))
            val cote = with(densite) { taillePx.toDp() }

            Box(
                Modifier
                    .offset(x = with(densite) { gauche.toDp() }, y = with(densite) { haut.toDp() })
                    .size(cote)
                    .then(
                        if (!modeEdition) {
                            Modifier
                        } else {
                            Modifier.pointerInput(id, modeEdition, largeur, hauteur) {
                                detectDragGestures(
                                    onDragStart = { depart ->
                                        // Doigt posé dans la poignée : on redimensionne.
                                        redimensionne = depart.x > size.width - poigneePx &&
                                            depart.y > size.height - poigneePx
                                    },
                                    onDragEnd = {
                                        val nouveau = PlacementCadran(
                                            cx = place.cx + deplacement.x / largeur,
                                            cy = place.cy + deplacement.y / hauteur,
                                            taille = if (redimensionne) {
                                                place.taille + gainTaille / largeur
                                            } else {
                                                place.taille
                                            },
                                        ).borner()
                                        onPlacement(id, nouveau, paysage)
                                        deplacement = Offset.Zero
                                        gainTaille = 0f
                                    },
                                    onDragCancel = {
                                        deplacement = Offset.Zero
                                        gainTaille = 0f
                                    },
                                    onDrag = { changement, delta ->
                                        changement.consume()
                                        if (redimensionne) {
                                            gainTaille += (delta.x + delta.y) / 2f
                                        } else {
                                            deplacement += delta
                                        }
                                    },
                                )
                            }
                        },
                    )
                    .then(
                        if (compact && !modeEdition) {
                            Modifier.clickable { agrandi = if (agrandi == id) null else id }
                        } else {
                            Modifier
                        },
                    ),
            ) {
                PanneauCadran(
                    opacite = alpha,
                    enEdition = modeEdition,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    when (id) {
                        Cadrans.CAP -> CadranCap(
                            cap = dernier?.capDeg,
                            alpha = alpha,
                            modifier = Modifier.fillMaxSize(),
                        )

                        Cadrans.VARIO -> CadranInstrument(
                            titre = "VARIOMÈTRE",
                            unite = "m/s",
                            valeurTexte = CadranMath.libelleVitesseVerticale(dernier?.vitesseVerticaleMs),
                            valeur = dernier?.vitesseVerticaleMs,
                            min = -5.0,
                            max = 5.0,
                            pasGraduation = 0.5,
                            pasEtiquette = 1.0,
                            angleDebut = -120.0,
                            angleFin = 120.0,
                            // Vert au palier : c'est la zone où l'on veut rester.
                            plages = listOf(Plage(-1.0, 1.0, VERT_PLAGE)),
                            // Aiguille lissée : sans cela le bruit GPS la fait
                            // trembler de plus d'un m/s en turbulence.
                            lissage = 0.28f,
                            alpha = alpha,
                            modifier = Modifier.fillMaxSize(),
                        )

                        Cadrans.VITESSE -> {
                            val maxVitesse = if (plafondVitesse > 280.0) 1000.0 else 300.0
                            CadranInstrument(
                                titre = "VITESSE SOL",
                                unite = "km/h",
                                valeurTexte = CadranMath.libelleVitesse(dernier?.vitesseSolKmh),
                                valeur = dernier?.vitesseSolKmh,
                                min = 0.0,
                                max = maxVitesse,
                                pasGraduation = if (maxVitesse > 500) 50.0 else 10.0,
                                pasEtiquette = if (maxVitesse > 500) 200.0 else 50.0,
                                angleDebut = -130.0,
                                angleFin = 130.0,
                                plages = if (maxVitesse > 500) {
                                    listOf(Plage(700.0, 950.0, VERT_PLAGE))
                                } else {
                                    listOf(Plage(180.0, 260.0, VERT_PLAGE))
                                },
                                alpha = alpha,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        else -> {
                            val maxAltitude = if (plafondAltitude > 4500.0) 12000.0 else 5000.0
                            CadranInstrument(
                                titre = "ALTITUDE",
                                unite = "m",
                                valeurTexte = CadranMath.libelleAltitude(dernier?.altitudeM),
                                valeur = dernier?.altitudeM,
                                min = 0.0,
                                max = maxAltitude,
                                pasGraduation = if (maxAltitude > 6000) 500.0 else 100.0,
                                pasEtiquette = if (maxAltitude > 6000) 3000.0 else 1000.0,
                                angleDebut = -130.0,
                                angleFin = 130.0,
                                plages = if (maxAltitude > 6000) {
                                    listOf(Plage(9000.0, 12000.0, Color(0xFF90CAF9)))
                                } else {
                                    emptyList()
                                },
                                alpha = alpha,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Panneau derrière chaque cadran, translucide pour laisser voir la carte. En
 * édition, un liseré bleu et une poignée signalent qu'il est manipulable.
 */
@Composable
private fun PanneauCadran(
    modifier: Modifier = Modifier,
    opacite: Float = 0.85f,
    enEdition: Boolean = false,
    contenu: @Composable () -> Unit,
) {
    Surface(
        color = FOND_CADRAN.copy(alpha = opacite.coerceIn(0f, 1f)),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(
            width = if (enEdition) 2.dp else 1.dp,
            color = if (enEdition) Color(0xCC4DA3FF) else Color(0x40FFFFFF),
        ),
        modifier = modifier,
    ) {
        Box(Modifier.fillMaxSize()) {
            contenu()
            if (enEdition) {
                // Poignée de redimensionnement, dessinée dans le coin bas droit.
                Canvas(Modifier.align(Alignment.BottomEnd).size(22.dp)) {
                    val trait = 2.5.dp.toPx()
                    drawLine(
                        color = Color(0xFF4DA3FF),
                        start = Offset(size.width, size.height * 0.30f),
                        end = Offset(size.width * 0.30f, size.height),
                        strokeWidth = trait,
                    )
                    drawLine(
                        color = Color(0xFF4DA3FF),
                        start = Offset(size.width, size.height * 0.62f),
                        end = Offset(size.width * 0.62f, size.height),
                        strokeWidth = trait,
                    )
                }
            }
        }
    }
}

/**
 * Compas type HSI : la carte (chiffres + points cardinaux) tourne sous un index
 * fixe, comme sur un instrument réel. Le chiffre lu en haut est le cap.
 */
@Composable
private fun CadranCap(cap: Double?, alpha: Float = 1f, modifier: Modifier = Modifier) {
    val utilisable = CadranMath.valeurUtilisable(cap)
    val capNormalise = if (utilisable) CadranMath.capNormalise(cap!!) else 0.0

    Column(modifier.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.fillMaxWidth().weight(1f)) {
            val rayon = size.minDimension / 2f * 0.93f
            val centre = Offset(size.width / 2f, size.height / 2f)

            dessinerLunette(centre, rayon, alpha)
            dessinerFace(centre, rayon * 0.90f, alpha)

            // La carte tourne à l'opposé du cap : le repère du haut donne le cap.
            rotate(degrees = -capNormalise.toFloat(), pivot = centre) {
                for (degre in 0 until 360 step 5) {
                    val majeure = degre % 30 == 0
                    val longueur = when {
                        degre % 90 == 0 -> rayon * 0.14f
                        majeure -> rayon * 0.10f
                        else -> rayon * 0.055f
                    }
                    val exterieur = pointSurCercle(centre, rayon * 0.86f, degre.toDouble())
                    val interieur = pointSurCercle(centre, rayon * 0.86f - longueur, degre.toDouble())
                    drawLine(
                        color = if (majeure) GRADUATION else GRADUATION_FINE,
                        start = interieur,
                        end = exterieur,
                        strokeWidth = if (majeure) 3f else 1.3f,
                    )
                }
                // Chiffres tous les 30°, points cardinaux à leur place.
                for (degre in 0 until 360 step 30) {
                    val cardinal = when (degre) {
                        0 -> "N"
                        90 -> "E"
                        180 -> "S"
                        270 -> "O"
                        else -> null
                    }
                    if (cardinal != null) {
                        texteCadran(
                            cardinal,
                            pointSurCercle(centre, rayon * 0.60f, degre.toDouble()),
                            taille = rayon * 0.20f,
                            couleur = if (cardinal == "N") AIGUILLE else TEXTE_CADRAN,
                            gras = true,
                            decalageY = rayon * 0.070f,
                        )
                    } else {
                        texteCadran(
                            "%02d".format(degre / 10),
                            pointSurCercle(centre, rayon * 0.62f, degre.toDouble()),
                            taille = rayon * 0.155f,
                            // Ces chiffres tournent avec la carte : il leur faut
                            // plus de contraste que les libellés fixes.
                            couleur = Color(0xFFB4C2D8),
                            decalageY = rayon * 0.050f,
                        )
                    }
                }
            }

            // Index fixe (lubber line) en haut : c'est lui qui donne le cap.
            val pointeIndex = pointSurCercle(centre, rayon * 0.90f, 0.0)
            val baseG = pointSurCercle(centre, rayon * 0.74f, -3.2)
            val baseD = pointSurCercle(centre, rayon * 0.74f, 3.2)
            val index = Path().apply {
                moveTo(pointeIndex.x, pointeIndex.y)
                lineTo(baseG.x, baseG.y)
                lineTo(baseD.x, baseD.y)
                close()
            }
            drawPath(index, color = JAUNE_PLAGE)

            // Symbole appareil au centre, fixe.
            val avant = pointSurCercle(centre, rayon * 0.34f, 0.0)
            val arriere = pointSurCercle(centre, rayon * 0.30f, 180.0)
            val aileG = pointSurCercle(centre, rayon * 0.20f, 270.0)
            val aileD = pointSurCercle(centre, rayon * 0.20f, 90.0)
            drawLine(TEXTE_CADRAN, arriere, avant, strokeWidth = 3.5f)
            drawLine(TEXTE_CADRAN, aileG, aileD, strokeWidth = 3.5f)
            dessinerMoyeu(centre, rayon)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (utilisable) CadranMath.libelleCap(cap) else "—",
                color = TEXTE_CADRAN,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                fontSize = 17.sp,
            )
            if (utilisable) {
                Text(
                    "  ${CadranMath.pointCardinal(capNormalise)}",
                    color = TEXTE_DISCRET,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Text(
            "CAP",
            color = TEXTE_DISCRET,
            fontSize = 9.sp,
            letterSpacing = 1.2.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

/** Cadran générique : lunette, face, graduations, plages colorées, aiguille. */
@Composable
private fun CadranInstrument(
    titre: String,
    unite: String,
    valeurTexte: String,
    valeur: Double?,
    min: Double,
    max: Double,
    pasGraduation: Double,
    pasEtiquette: Double,
    angleDebut: Double,
    angleFin: Double,
    plages: List<Plage> = emptyList(),
    /** 1 = aucune inertie ; 0,28 environ = aiguille stable sur quelques secondes. */
    lissage: Float = 1f,
    alpha: Float = 1f,
    modifier: Modifier = Modifier,
) {
    val utilisable = CadranMath.valeurUtilisable(valeur)

    // Aiguille lissée, chiffre laissé brut : le texte reste exact, l'aiguille
    // ne tremble plus au bruit du GPS.
    var lissee by remember { mutableStateOf<Double?>(null) }
    LaunchedEffect(valeur) {
        lissee = when {
            valeur == null -> null
            lissee == null -> valeur
            else -> lissee!! + lissage * (valeur - lissee!!)
        }
    }
    val valeurAiguille = lissee ?: valeur

    Column(modifier.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.fillMaxWidth().weight(1f)) {
            val rayon = size.minDimension / 2f * 0.93f
            val centre = Offset(size.width / 2f, size.height / 2f)

            dessinerLunette(centre, rayon, alpha)
            dessinerFace(centre, rayon * 0.90f, alpha)

            // Plages colorées, juste à l'intérieur de la lunette.
            plages.forEach { plage ->
                val debut = CadranMath.angleAiguille(plage.debut, min, max, angleDebut, angleFin)
                val fin = CadranMath.angleAiguille(plage.fin, min, max, angleDebut, angleFin)
                drawArc(
                    color = plage.couleur,
                    startAngle = (debut + 90.0).toFloat(),
                    sweepAngle = (fin - debut).toFloat(),
                    useCenter = false,
                    // Bande extérieure : l'arc ne doit croiser ni les graduations
                    // ni les chiffres (constaté illisible sur petit cadran).
                    topLeft = Offset(centre.x - rayon * 0.885f, centre.y - rayon * 0.885f),
                    size = Size(rayon * 1.77f, rayon * 1.77f),
                    style = Stroke(width = rayon * 0.048f),
                )
            }

            // Graduations : fines partout, majeures avec étiquette.
            var graduation = min
            while (graduation <= max + 1e-9) {
                val angle = CadranMath.angleAiguille(graduation, min, max, angleDebut, angleFin)
                val estEtiquette = estMultiple(graduation - min, pasEtiquette)
                val longueur = if (estEtiquette) rayon * 0.135f else rayon * 0.075f
                val p1 = pointSurCercle(centre, rayon * 0.845f, angle)
                val p2 = pointSurCercle(centre, rayon * 0.845f - longueur, angle)
                drawLine(
                    color = if (estEtiquette) GRADUATION else GRADUATION_FINE,
                    start = p1,
                    end = p2,
                    strokeWidth = if (estEtiquette) 3f else 1.4f,
                )
                if (estEtiquette) {
                    val pTexte = pointSurCercle(centre, rayon * 0.575f, angle)
                    texteCadran(
                        etiquette(graduation, pasEtiquette),
                        pTexte,
                        taille = rayon * 0.185f,
                        couleur = TEXTE_CADRAN,
                        decalageY = rayon * 0.060f,
                    )
                }
                graduation += pasGraduation
            }
            if (utilisable && valeurAiguille != null) {
                val angle = CadranMath.angleAiguille(valeurAiguille, min, max, angleDebut, angleFin)
                dessinerAiguille(centre, rayon, angle, longueurAvant = 0.795f, longueurArriere = 0.18f)
            } else {
                dessinerMoyeu(centre, rayon)
            }
        }
        Text(
            valeurTexte,
            color = TEXTE_CADRAN,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            fontSize = 16.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
        // Libellé sur deux lignes autorisées et centré : « VITESSE SOL · km/h »
        // dépasse la largeur d'un cadran réduit, et une deuxième ligne alignée
        // à gauche faisait déséquilibré.
        Text(
            "$titre · $unite",
            color = TEXTE_DISCRET,
            fontSize = 9.sp,
            letterSpacing = 0.6.sp,
            lineHeight = 11.sp,
            textAlign = TextAlign.Center,
            maxLines = 2,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}

// ------------------------------------------------------------------ dessin

/** Lunette métallique : anneau clair en haut, sombre en bas. */
private fun DrawScope.dessinerLunette(centre: Offset, rayon: Float, alpha: Float = 1f) {
    if (alpha <= 0.01f) return
    drawCircle(
        brush = Brush.linearGradient(
            colors = listOf(
                LUNETTE_HAUTE.voile(alpha),
                LUNETTE.voile(alpha),
                FOND_CADRE.voile(alpha),
            ),
            start = Offset(centre.x - rayon, centre.y - rayon),
            end = Offset(centre.x + rayon, centre.y + rayon),
        ),
        radius = rayon,
        center = centre,
    )
    // Filet intérieur : sépare la lunette de la face.
    drawCircle(
        color = Color(0xFF05070B).voile(alpha),
        radius = rayon * 0.90f,
        center = centre,
        style = Stroke(width = 2f),
    )
}

/**
 * Face du cadran : dégradé radial, plus clair au centre.
 *
 * L'opacité est appliquée ICI, et pas seulement au panneau : sinon les disques
 * restaient opaques et le réglage de transparence ne changeait rien à l'écran.
 */
private fun DrawScope.dessinerFace(centre: Offset, rayon: Float, alpha: Float = 1f) {
    if (alpha <= 0.01f) return
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(FOND_DEGRADE.voile(alpha), FOND_CADRAN.voile(alpha)),
            center = Offset(centre.x, centre.y - rayon * 0.18f),
            radius = rayon * 1.6f,
        ),
        radius = rayon,
        center = centre,
    )
}

/** Aiguille effilée, ombre portée et moyeu central. */
private fun DrawScope.dessinerAiguille(
    centre: Offset,
    rayon: Float,
    angle: Double,
    longueurAvant: Float,
    longueurArriere: Float,
) {
    val radians = Math.toRadians(angle - 90.0)
    val dx = cos(radians).toFloat()
    val dy = sin(radians).toFloat()
    // Perpendiculaire : donne de l'épaisseur à la base de l'aiguille.
    val px = -dy
    val py = dx
    val baseDemi = rayon * 0.030f
    val pointe = Offset(centre.x + dx * rayon * longueurAvant, centre.y + dy * rayon * longueurAvant)
    val queue = Offset(centre.x - dx * rayon * longueurArriere, centre.y - dy * rayon * longueurArriere)
    val coteA = Offset(centre.x + px * baseDemi, centre.y + py * baseDemi)
    val coteB = Offset(centre.x - px * baseDemi, centre.y - py * baseDemi)

    fun triangle(couleur: Color, decalage: Float = 0f) {
        val chemin = Path().apply {
            moveTo(pointe.x + decalage, pointe.y + decalage)
            lineTo(coteA.x + decalage, coteA.y + decalage)
            lineTo(coteB.x + decalage, coteB.y + decalage)
            close()
        }
        drawPath(chemin, color = couleur)
    }

    triangle(AIGUILLE_OMBRE, decalage = rayon * 0.006f)
    triangle(AIGUILLE)
    drawLine(
        color = AIGUILLE.copy(alpha = 0.55f),
        start = centre,
        end = queue,
        strokeWidth = rayon * 0.05f,
    )
    dessinerMoyeu(centre, rayon)
}

/** Moyeu : trois cercles concentriques, comme sur un instrument réel. */
private fun DrawScope.dessinerMoyeu(centre: Offset, rayon: Float) {
    drawCircle(color = Color(0xFF05070B), radius = rayon * 0.065f, center = centre)
    drawCircle(color = MOYEU, radius = rayon * 0.050f, center = centre)
    drawCircle(color = Color(0xFF05070B), radius = rayon * 0.016f, center = centre)
}

/** Texte centré dessiné dans le canvas, avec anti-aliasing. */
private fun DrawScope.texteCadran(
    texte: String,
    position: Offset,
    taille: Float,
    couleur: Color,
    gras: Boolean = false,
    decalageY: Float = 0f,
) {
    drawContext.canvas.nativeCanvas.drawText(
        texte,
        position.x,
        position.y + decalageY,
        android.graphics.Paint().apply {
            color = couleur.toArgbInt()
            textSize = taille
            textAlign = android.graphics.Paint.Align.CENTER
            isAntiAlias = true
            typeface = if (gras) android.graphics.Typeface.DEFAULT_BOLD else android.graphics.Typeface.DEFAULT
        },
    )
}

// ------------------------------------------------------------------ outils

/** Couleur rendue translucide : sert aux disques du cadran. */
private fun Color.voile(alpha: Float): Color = copy(alpha = this.alpha * alpha.coerceIn(0f, 1f))

/** Point du cercle pour un angle « 0 = haut, sens horaire ». */
private fun pointSurCercle(centre: Offset, rayon: Float, angleDeg: Double): Offset {
    val radians = Math.toRadians(angleDeg - 90.0)
    return Offset(
        centre.x + (rayon * cos(radians)).toFloat(),
        centre.y + (rayon * sin(radians)).toFloat(),
    )
}

/** Vrai si [ecart] est un multiple de [pas] (tolérance flottante). */
private fun estMultiple(ecart: Double, pas: Double): Boolean {
    if (pas <= 0.0) return false
    val reste = ecart % pas
    return reste < 1e-6 || pas - reste < 1e-6
}

/** Étiquette compacte : 1000 devient 1k pour rester lisible sur un cadran. */
private fun etiquette(valeur: Double, pas: Double): String {
    val entiere = valeur.toInt()
    return if (pas >= 1000.0 && entiere != 0 && entiere % 1000 == 0) "${entiere / 1000}k" else entiere.toString()
}

/** Conversion Color Compose -> entier ARGB pour le Paint Android. */
private fun Color.toArgbInt(): Int =
    android.graphics.Color.argb(
        (alpha * 255).toInt(),
        (red * 255).toInt(),
        (green * 255).toInt(),
        (blue * 255).toInt(),
    )
