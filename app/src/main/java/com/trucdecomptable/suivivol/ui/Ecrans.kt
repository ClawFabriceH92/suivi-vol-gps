package com.trucdecomptable.suivivol.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.view.WindowManager
import android.os.Looper
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Card
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.trucdecomptable.suivivol.R
import com.trucdecomptable.suivivol.data.Aeroport
import com.trucdecomptable.suivivol.data.ModeAffichage
import com.trucdecomptable.suivivol.data.PlacementCadran
import com.trucdecomptable.suivivol.data.ReglagesVol
import com.trucdecomptable.suivivol.vol.PlanSommeil
import java.time.LocalTime
import com.trucdecomptable.suivivol.data.SourceTuiles
import com.trucdecomptable.suivivol.data.Geo
import com.trucdecomptable.suivivol.util.JournalPlantage
import com.trucdecomptable.suivivol.vol.Alternance
import com.trucdecomptable.suivivol.vol.GrandCercle
import com.trucdecomptable.suivivol.vol.JournalGpx
import com.trucdecomptable.suivivol.vol.OrigineVol
import com.trucdecomptable.suivivol.vol.PointVol
import com.trucdecomptable.suivivol.vol.Soleil
import com.trucdecomptable.suivivol.vol.VolSuivi
import org.osmdroid.tileprovider.cachemanager.CacheManager
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import java.io.File
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Niveaux de zoom téléchargés pour la carte hors ligne (trajet départ/arrivée). */
private const val ZOOM_MIN = 5
private const val ZOOM_MAX = 9

/** Couleur (ARGB) de la ligne du trajet sur la carte. */
private val COULEUR_TRACE = 0xFF1E88E5.toInt()

/**
 * Écran de préparation : choix du départ et de l'arrivée, affichage de la
 * destination devinée (avec sa confiance), téléchargement des tuiles hors ligne
 * et démarrage du suivi. Les champs restent toujours modifiables et effaçables.
 */
@Composable
fun EcranPreparation(
    ecran: EcranVol,
    detection: Detection,
    permissionRefusee: Boolean,
    rechercher: (String) -> List<Aeroport>,
    choisirDepart: (Aeroport) -> Unit,
    choisirArrivee: (Aeroport) -> Unit,
    demarrerSuivi: () -> Unit,
    relancerDetection: () -> Unit,
    onOuvrirParametres: () -> Unit,
    recents: () -> List<Aeroport> = { emptyList() },
    proches: () -> List<Aeroport> = { emptyList() },
) {
    val contexte = LocalContext.current
    var dialogueAeroports by remember { mutableStateOf(false) }
    var feuilleArrivee by remember { mutableStateOf(false) }
    var etatTuiles by remember { mutableStateOf<EtatTuiles>(EtatTuiles.Repos) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Prêt à décoller", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
            IconButton(onClick = onOuvrirParametres) {
                Icon(Icons.Filled.Settings, contentDescription = "Paramétrage")
            }
        }
        Text(
            "Tout est détecté automatiquement. Un seul bouton à presser.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline,
        )

        if (permissionRefusee) {
            BandeauAlerte(
                "Localisation refusée : la détection automatique et le suivi GPS restent " +
                    "inactifs. Autorise l'accès à la position dans les réglages."
            )
        }
        ecran.message?.let { BandeauAlerte(it) }
        detection.erreur?.let { if (!permissionRefusee) BandeauAlerte(it) }

        // --- Départ ---
        val departTexte = when {
            ecran.depart != null -> libelleAeroport(ecran.depart)
            detection.enCours -> "Recherche de ta position…"
            else -> "Aucun aéroport à moins de 40 km"
        }
        val departDetail = when {
            detection.distanceKm != null -> "à %.0f km de ta position".format(detection.distanceKm)
            ecran.depart != null -> "choisi à la main"
            else -> null
        }
        CarteDetection(
            titre = "AÉROPORT DE DÉPART",
            valeur = departTexte,
            detail = departDetail,
            pastilleVerte = ecran.depart != null,
        )

        // --- Arrivée : visible en permanence, modifiable d'un seul geste ---
        val arrivee = ecran.arrivee
        CarteDetection(
            titre = "AÉROPORT D'ARRIVÉE",
            valeur = arrivee?.let { libelleAeroport(it) } ?: "Toucher pour choisir",
            detail = when {
                arrivee == null -> "code, ville ou nom"
                ecran.origine == OrigineVol.DEVINEE ->
                    "destination devinée (%.0f %%)".format(confiance(ecran) * 100)
                else -> "choisi à la main"
            },
            pastilleVerte = arrivee != null,
            onClick = { feuilleArrivee = true },
        )

        // --- Position ---
        if (detection.latitude != null && detection.longitude != null) {
            CarteDetection(
                titre = "POSITION GPS",
                valeur = "%.4f N · %.4f %s".format(
                    detection.latitude,
                    kotlin.math.abs(detection.longitude),
                    if (detection.longitude < 0) "O" else "E",
                ),
                detail = ecran.dernier?.let { "cap %03d°".format(it.capDeg.roundToInt()) },
                pastilleVerte = true,
            )
        }

        Button(
            onClick = demarrerSuivi,
            modifier = Modifier.fillMaxWidth().height(64.dp),
        ) {
            Text("DÉMARRER LE SUIVI", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        TextButton(onClick = { dialogueAeroports = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Corriger les aéroports")
        }

        // --- Option : carte hors ligne, jamais un préalable ---
        Text("Carte hors ligne (option)", style = MaterialTheme.typography.titleSmall)
        Button(
            onClick = {
                val d = ecran.depart
                val a = ecran.arrivee
                if (d != null && a != null) {
                    etatTuiles = EtatTuiles.EnCours(0, 0, ZOOM_MIN)
                    lancerTelechargementTuiles(contexte, d, a) { etatTuiles = it }
                }
            },
            enabled = ecran.depart != null && ecran.arrivee != null && etatTuiles !is EtatTuiles.EnCours,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                if (ecran.depart == null || ecran.arrivee == null) "Préparer la carte (aéroports requis)"
                else "Préparer la carte"
            )
        }
        when (val etat = etatTuiles) {
            is EtatTuiles.EnCours -> {
                if (etat.total > 0) {
                    LinearProgressIndicator(
                        progress = { etat.progression / etat.total.toFloat() },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "Téléchargement des tuiles… ${etat.progression}/${etat.total} (zoom ${etat.zoomActuel})",
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text("Téléchargement des tuiles…", style = MaterialTheme.typography.bodySmall)
                }
            }
            is EtatTuiles.Reussi -> Text(
                "Tuiles téléchargées (zooms $ZOOM_MIN à $ZOOM_MAX).",
                style = MaterialTheme.typography.bodySmall,
            )
            is EtatTuiles.Echec -> Text(
                "Échec du téléchargement (réseau indisponible ?). Le suivi fonctionne quand même.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            is EtatTuiles.Refuse -> Text(
                "Trajet trop long pour la carte hors ligne (${etat.tuiles} tuiles, plafond ${SourceTuiles.TUILLES_MAX}).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            EtatTuiles.Repos -> {}
        }

        CartePlanSommeil(ecran)

        TextButton(onClick = relancerDetection, modifier = Modifier.fillMaxWidth()) {
            Text("Relancer la détection GPS")
        }

        BlocJournalPlantage(contexte)
    }

    if (dialogueAeroports) {
        DialogueAeroports(
            ecran = ecran,
            rechercher = rechercher,
            choisirDepart = choisirDepart,
            choisirArrivee = choisirArrivee,
            onFermer = { dialogueAeroports = false },
        )
    }

    if (feuilleArrivee) {
        FeuilleChoixAeroport(
            titre = "Aéroport d'arrivée",
            selection = ecran.arrivee,
            rechercher = rechercher,
            recents = recents,
            proches = proches,
            onChoisir = choisirArrivee,
            onFermer = { feuilleArrivee = false },
        )
    }
}

/** Carte de synthèse de l'écran d'accueil : libellé, valeur, détail, pastille. */
@Composable
private fun CarteDetection(
    titre: String,
    valeur: String,
    detail: String?,
    pastilleVerte: Boolean,
    onClick: (() -> Unit)? = null,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.medium,
        modifier = if (onClick == null) {
            Modifier.fillMaxWidth()
        } else {
            Modifier.fillMaxWidth().clickable(onClick = onClick)
        },
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .width(10.dp)
                    .height(10.dp)
                    .background(
                        if (pastilleVerte) Color(0xFF2E7D32) else Color(0xFFE08A00),
                        shape = CircleShape,
                    )
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(titre, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                Text(valeur, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                detail?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

/**
 * Correction manuelle des deux aéroports, ouverte à la demande : ce n'est plus
 * une étape obligatoire de la préparation.
 */
@Composable
private fun DialogueAeroports(
    ecran: EcranVol,
    rechercher: (String) -> List<Aeroport>,
    choisirDepart: (Aeroport) -> Unit,
    choisirArrivee: (Aeroport) -> Unit,
    onFermer: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onFermer,
        title = { Text("Corriger les aéroports") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ChampRechercheAeroport(
                    label = "Aéroport de départ",
                    selection = ecran.depart,
                    rechercher = rechercher,
                    onChoisir = choisirDepart,
                )
                Spacer(Modifier.height(10.dp))
                ChampRechercheAeroport(
                    label = "Aéroport d'arrivée",
                    selection = ecran.arrivee,
                    rechercher = rechercher,
                    onChoisir = choisirArrivee,
                )
            }
        },
        confirmButton = { TextButton(onClick = onFermer) { Text("Terminé") } },
    )
}

/**
 * Écran de vol : carte osmdroid plein écran (position, marqueurs, trajet),
 * bandeau de mesures calculées via [VolSuivi], et arrêt du suivi. L'écran reste
 * allumé pendant tout le vol.
 */
/**
 * Bouton de la barre du bas : fond translucide sombre, texte court, une seule
 * ligne. Les OutlinedButton de Material juraient sur la carte (pastel + violet)
 * et coupaient les libellés en deux.
 */
@Composable
private fun BoutonBarre(
    texte: String,
    modifier: Modifier = Modifier,
    actif: Boolean = false,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val fond = when {
        danger -> Color(0x4DFF6B5E)
        actif -> Color(0x3D2E7DF6)
        else -> Color(0x1FFFFFFF)
    }
    val bord = when {
        danger -> Color(0x99FF8A80)
        actif -> Color(0x992E7DF6)
        else -> Color(0x33FFFFFF)
    }
    val couleurTexte = when {
        danger -> Color(0xFFFFB4AB)
        actif -> Color(0xFFBBDEFB)
        else -> Color(0xFFE6EDF5)
    }
    Surface(
        color = fond,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, bord),
        modifier = modifier.height(46.dp).clickable(onClick = onClick),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                texte,
                color = couleurTexte,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EcranSuiviVol(
    ecran: EcranVol,
    reglages: ReglagesVol,
    rechercher: (String) -> List<Aeroport>,
    corrigerArrivee: (Aeroport) -> Unit,
    arreterSuivi: () -> Unit,
    onOuvrirParametres: () -> Unit,
    onMode: (ModeAffichage) -> Unit = {},
    onTransparence: (Int) -> Unit = {},
    onPlacement: (String, PlacementCadran, Boolean) -> Unit = { _, _, _ -> },
    onReinitialiserCadrans: () -> Unit = {},
    onCadransReduits: (Boolean) -> Unit = {},
) {
    var dialogueCorrection by remember { mutableStateOf(false) }
    var feuilleAffichage by remember { mutableStateOf(false) }
    var modeEdition by remember { mutableStateOf(false) }
    var confirmerArret by remember { mutableStateOf(false) }
    var vueTrajet by remember { mutableStateOf(false) }
    var globe by remember { mutableStateOf(false) }

    // Écran maintenu allumé ET à pleine luminosité : en plein soleil, régler la
    // luminosité du téléphone ne suffit pas pour lire un cadran. Restaurée en
    // sortant de l'écran de vol.
    val vue = LocalView.current
    val fenetre = (LocalContext.current as? Activity)?.window
    DisposableEffect(Unit) {
        vue.keepScreenOn = true
        val attributs = fenetre?.attributes
        val precedent = attributs?.screenBrightness
            ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        attributs?.let {
            it.screenBrightness = 1f
            fenetre?.attributes = it
        }
        onDispose {
            vue.keepScreenOn = false
            attributs?.let {
                it.screenBrightness = precedent
                fenetre?.attributes = it
            }
        }
    }

    // Mode alterné : on bascule entre cadrans et carte par créneaux.
    val debutVol = remember { android.os.SystemClock.elapsedRealtime() }
    var ecouleMs by remember { mutableStateOf(0L) }
    LaunchedEffect(reglages.alterne, reglages.dureeAlternanceSec) {
        if (!reglages.alterne) return@LaunchedEffect
        while (true) {
            ecouleMs = android.os.SystemClock.elapsedRealtime() - debutVol
            kotlinx.coroutines.delay(250)
        }
    }
    val creneauCadrans = Alternance.cadransAffiches(ecouleMs, reglages.dureeAlternanceSec)
    val montrerCarte = when (reglages.mode) {
        ModeAffichage.CARTE -> true
        ModeAffichage.CADRANS -> false
        ModeAffichage.DEUX -> !reglages.alterne || !creneauCadrans
    }
    val montrerCadrans = when (reglages.mode) {
        ModeAffichage.CARTE -> false
        ModeAffichage.CADRANS -> true
        ModeAffichage.DEUX -> !reglages.alterne || creneauCadrans
    }

    // Plafonds observés pendant le vol : ils choisissent l'échelle des cadrans.
    // Un avion léger garde ainsi une aiguille lisible au lieu de rester collée
    // au premier vingtième de la course.
    val plafondAltitude = ecran.points.maxOfOrNull { it.altitudeM ?: 0.0 } ?: 0.0
    val plafondVitesse = ecran.points.maxOfOrNull { it.vitesseSolKmh } ?: 0.0

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            if (vueTrajet) {
                if (globe) {
                    VueGlobe(
                        depart = ecran.depart,
                        arrivee = ecran.arrivee,
                        dernier = ecran.dernier,
                        modifier = Modifier.fillMaxSize(),
                        instantMs = System.currentTimeMillis(),
                    )
                } else {
                CarteTrajet(
                    depart = ecran.depart,
                    arrivee = ecran.arrivee,
                    dernier = ecran.dernier,
                    modifier = Modifier.fillMaxSize(),
                )
                }
                // Bascule carte / globe, en bas à droite : en haut, le bandeau
                // du trajet recouvrait le bouton.
                Surface(
                    color = Color(0xDD0B0F16),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 12.dp, bottom = 12.dp),
                ) {
                    TextButton(onClick = { globe = !globe }) {
                        Text(
                            if (globe) "Vue carte" else "Vue globe",
                            color = Color.White,
                        )
                    }
                }
                ResumeTrajet(
                    depart = ecran.depart,
                    arrivee = ecran.arrivee,
                    dernier = ecran.dernier,
                    points = ecran.points,
                    modifier = Modifier.align(Alignment.TopCenter).padding(12.dp),
                )
            }
            if (!vueTrajet && montrerCarte) {
                CarteVol(
                    depart = ecran.depart,
                    arrivee = ecran.arrivee,
                    dernier = ecran.dernier,
                    points = ecran.points,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (!vueTrajet && montrerCadrans) {
                TableauDeBord(
                    dernier = ecran.dernier,
                    modifier = Modifier.fillMaxSize(),
                    opacitePanneaux = reglages.transparenceCadrans,
                    placements = reglages.placements,
                    placementsPaysage = reglages.placementsPaysage,
                    modeEdition = modeEdition,
                    plafondAltitude = plafondAltitude,
                    plafondVitesse = plafondVitesse,
                    compact = reglages.cadransReduits,
                    onPlacement = onPlacement,
                )
            }

            // Réglage de l'affichage sans quitter l'écran : la feuille laisse les
            // 45 % du haut visibles, on voit donc l'effet du curseur en direct.
            if (!vueTrajet) Row(Modifier.align(Alignment.TopStart).padding(4.dp)) {
                IconButton(onClick = { feuilleAffichage = true }) {
                    Icon(Icons.Filled.Tune, contentDescription = "Affichage", tint = Color.White)
                }
                // Bascule directe des cadrans réduits : un appui, sans ouvrir la
                // feuille, et les cadrans agrandissent au doigt.
                IconButton(onClick = { onCadransReduits(!reglages.cadransReduits) }) {
                    Icon(
                        if (reglages.cadransReduits) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                        contentDescription = if (reglages.cadransReduits) {
                            "Cadrans normaux"
                        } else {
                            "Réduire les cadrans"
                        },
                        tint = if (reglages.cadransReduits) Color(0xFF6EC6FF) else Color.White,
                    )
                }
            }

            if (modeEdition) {
                Surface(
                    color = Color(0xCC0B0F16),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
                ) {
                    Row(
                        Modifier.padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Poignée en bas à droite pour la taille",
                            color = Color.White,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        TextButton(onClick = onReinitialiserCadrans) { Text("Réinitialiser") }
                        TextButton(onClick = { modeEdition = false }) { Text("Terminé") }
                    }
                }
            }
        }

        if (!vueTrajet) BandeauVol(ecran = ecran, onCorriger = { dialogueCorrection = true })

        // Barre d'actions compacte, posée sur un fond sombre : les boutons
        // Material par défaut sortaient en pastel violet sur la carte, avec le
        // texte coupé en deux quand le libellé était long.
        Surface(
            color = Color(0xE60B0F16),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BoutonBarre("Affichage", Modifier.weight(1f)) { feuilleAffichage = true }
                BoutonBarre(
                    texte = if (modeEdition) "Terminé" else "Cadrans",
                    modifier = Modifier.weight(1f),
                    actif = modeEdition,
                ) {
                    if (!modeEdition && !montrerCadrans) onMode(ModeAffichage.DEUX)
                    modeEdition = !modeEdition
                }
                BoutonBarre(
                    texte = if (vueTrajet) "Retour" else "Trajet",
                    modifier = Modifier.weight(1f),
                    actif = vueTrajet,
                ) { vueTrajet = !vueTrajet }
                BoutonBarre(
                    texte = "Arrêter",
                    modifier = Modifier.weight(1f),
                    danger = true,
                ) { confirmerArret = true }
            }
        }
    }

    if (feuilleAffichage) {
        ModalBottomSheet(onDismissRequest = { feuilleAffichage = false }) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "Affichage en vol",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        ModeAffichage.CARTE to "Carte seule",
                        ModeAffichage.DEUX to "Les deux",
                        ModeAffichage.CADRANS to "Cadrans",
                    ).forEach { (mode, libelle) ->
                        FilterChip(
                            selected = reglages.mode == mode,
                            onClick = { onMode(mode) },
                            label = { Text(libelle) },
                        )
                    }
                }
                Text(
                    "Transparence des cadrans : ${reglages.transparenceCadrans} %",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = reglages.transparenceCadrans.toFloat(),
                    onValueChange = { onTransparence(it.roundToInt()) },
                    valueRange = 0f..100f,
                )
                Text(
                    "À 100 % les cadrans sont opaques. À 0 % il ne reste que les " +
                        "traits, les chiffres et les aiguilles posés sur la carte.",
                    style = MaterialTheme.typography.bodySmall,
                )
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Cadrans réduits", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Toucher un cadran l'agrandit au centre de l'écran.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Switch(
                        checked = reglages.cadransReduits,
                        onCheckedChange = onCadransReduits,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onReinitialiserCadrans, modifier = Modifier.weight(1f)) {
                        Text("Réinitialiser les cadrans")
                    }
                    TextButton(onClick = { feuilleAffichage = false }, modifier = Modifier.weight(1f)) {
                        Text("Fermer")
                    }
                }
            }
        }
    }

    if (confirmerArret) {
        AlertDialog(
            onDismissRequest = { confirmerArret = false },
            title = { Text("Arrêter le suivi ?") },
            text = { Text("Le journal GPX du vol reste enregistré et sera proposé à l'arrivée.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmerArret = false
                        arreterSuivi()
                    },
                ) { Text("Arrêter le suivi", color = Color(0xFFFF6B5E)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmerArret = false }) { Text("Continuer le vol") }
            },
        )
    }

    if (dialogueCorrection) {
        DialogueCorrectionArrivee(
            rechercher = rechercher,
            corrigerArrivee = corrigerArrivee,
            onFermer = { dialogueCorrection = false },
        )
    }
}

/**
 * Écran d'arrivée : résumé du vol (durée, distance) et partage du journal GPX,
 * puis remise à zéro pour un nouveau vol.
 */
@Composable
fun EcranArrivee(ecran: EcranVol, nouveauVol: () -> Unit) {
    val contexte = LocalContext.current
    val points = ecran.points

    // Durée du suivi : écart entre le premier et le dernier point enregistré.
    val dureeMs = if (points.size >= 2) {
        (points.last().horodatageMs - points.first().horodatageMs).coerceAtLeast(0L)
    } else 0L
    val minutes = dureeMs / 60_000L
    val dureeTexte = if (minutes >= 60) {
        "${minutes / 60} h ${(minutes % 60).toString().padStart(2, '0')} min"
    } else {
        "$minutes min"
    }
    // Distance parcourue : somme des segments entre points consécutifs.
    val distanceKm = if (points.size >= 2) {
        points.zipWithNext().sumOf { (a, b) -> Geo.distanceKm(a.lat, a.lon, b.lat, b.lon) }
    } else 0.0

    var erreurPartage by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Arrivée", style = MaterialTheme.typography.headlineMedium)

        if (points.isEmpty()) {
            Text(
                "Aucun point GPS n'a été enregistré pendant ce vol.",
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.medium) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LigneResume("Durée du suivi", dureeTexte)
                    LigneResume("Distance parcourue", "${distanceKm.roundToInt()} km")
                    LigneResume("Points enregistrés", points.size.toString())
                }
            }
        }

        Button(
            onClick = { erreurPartage = partagerGpx(contexte, points) },
            enabled = points.isNotEmpty(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Filled.Share, null)
            Spacer(Modifier.width(8.dp))
            Text("Partager le GPX")
        }
        erreurPartage?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        TextButton(onClick = nouveauVol, modifier = Modifier.fillMaxWidth()) {
            Text("Nouveau vol")
        }
    }
}

// ---------------------------------------------------------------------------
// Composants réutilisables
// ---------------------------------------------------------------------------

/**
 * Champ de recherche d'aéroport avec suggestions (code, nom, ville, pays). Le
 * texte est toujours effaçable ; l'aéroport retenu s'affiche sous le champ et
 * se remplace en en choisissant un nouveau dans les suggestions.
 */
@Composable
private fun ChampRechercheAeroport(
    label: String,
    selection: Aeroport?,
    rechercher: (String) -> List<Aeroport>,
    onChoisir: (Aeroport) -> Unit,
) {
    var texte by remember { mutableStateOf("") }
    var suggestions by remember { mutableStateOf<List<Aeroport>>(emptyList()) }
    // Recherche débouncée : la frappe déclenchait auparavant un balayage complet
    // de la base sur le thread principal à chaque caractère, d'où la lenteur.
    LaunchedEffect(texte) {
        val requete = texte.trim()
        if (requete.length < 2) {
            suggestions = emptyList()
        } else {
            delay(180) // laisse le temps de finir de taper
            suggestions = withContext(Dispatchers.Default) { rechercher(requete) }
        }
    }

    Column(Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = texte,
            onValueChange = { texte = it },
            label = { Text(label) },
            placeholder = { Text("IATA, OACI, nom ou ville…") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = if (texte.isNotEmpty()) {
                { IconButton(onClick = { texte = "" }) { Icon(Icons.Filled.Close, "Effacer la saisie") } }
            } else null,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (selection != null) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            ) {
                Row(
                    Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Place, null, modifier = Modifier.width(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(libelleAeroport(selection), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        if (suggestions.isNotEmpty()) {
            Surface(
                tonalElevation = 3.dp,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            ) {
                Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                    suggestions.forEachIndexed { index, aeroport ->
                        Text(
                            libelleAeroport(aeroport),
                            Modifier.fillMaxWidth()
                                .clickable { onChoisir(aeroport); texte = "" }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (index < suggestions.lastIndex) HorizontalDivider()
                    }
                }
            }
        }
    }
}

/**
 * Dialogue de correction de l'arrivée devinée : recherche puis choix manuel,
 * ce qui verrouille la devinette côté ViewModel (corrigerArrivee).
 */
@Composable
private fun DialogueCorrectionArrivee(
    rechercher: (String) -> List<Aeroport>,
    corrigerArrivee: (Aeroport) -> Unit,
    onFermer: () -> Unit,
) {
    var texte by remember { mutableStateOf("") }
    val suggestions = if (texte.trim().length >= 2) rechercher(texte) else emptyList()

    AlertDialog(
        onDismissRequest = onFermer,
        title = { Text("Corriger la destination") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = texte,
                    onValueChange = { texte = it },
                    label = { Text("Aéroport d'arrivée") },
                    singleLine = true,
                )
                LazyColumn(Modifier.heightIn(max = 240.dp)) {
                    items(suggestions) { aeroport ->
                        Text(
                            libelleAeroport(aeroport),
                            Modifier.fillMaxWidth()
                                .clickable { corrigerArrivee(aeroport); onFermer() }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onFermer) { Text("Annuler") } },
    )
}

/** Bandeau d'alerte (permission refusée, fournisseur GPS absent…). */
@Composable
private fun BandeauAlerte(message: String, modifier: Modifier = Modifier) {
    Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Warning, null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Spacer(Modifier.width(8.dp))
            Text(message, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/**
 * Carte osmdroid : trajet (ligne), marqueurs départ/arrivée et position courante.
 * Cadre automatiquement une seule fois au premier point d'ancrage connu, pour ne
 * pas lutter contre le zoom/pan manuel de l'utilisateur.
 */
@Composable
private fun CarteVol(
    depart: Aeroport?,
    arrivee: Aeroport?,
    dernier: PointVol?,
    points: List<PointVol>,
    modifier: Modifier = Modifier,
) {
    val carte = remember { mutableStateOf<MapView?>(null) }
    val aCadre = remember { mutableStateOf(false) }
    val contexte = LocalContext.current
    // Sans réseau et sans tuiles déjà en cache, la carte reste vide : on le dit
    // au lieu de laisser un grand rectangle gris (cas du vol sans wifi).
    var horsLigne by remember { mutableStateOf(false) }
    LaunchedEffect(dernier) {
        horsLigne = !reseauDisponible(contexte)
    }
    // Calques gardés d'un point à l'autre : la liste complète était reconstruite
    // à chaque seconde, ce qui faisait clignoter la carte en vol.
    val calques = remember { CalquesCarte() }

    Box(modifier) {
        AndroidView(
            factory = { contexte ->
                MapView(contexte).apply {
                    setTileSource(SourceTuiles.OSM)
                    setMultiTouchControls(true)
                    setUseDataConnection(true)
                    // Bornes indispensables : sans elles, osmdroid recopie la
                    // planisphère à l'infini dès qu'on dézoome, et la carte
                    // s'affiche en bandes horizontales empilées.
                    setScrollableAreaLimitLatitude(85.0, -85.0, 0)
                    setScrollableAreaLimitLongitude(-180.0, 180.0, 0)
                    setMinZoomLevel(3.0)
                    setMaxZoomLevel(19.0)
                    // Vue de départ : la France, pas la planisphère entière.
                    controller.setZoom(5.0)
                    controller.setCenter(GeoPoint(46.6, 2.4))
                    carte.value = this
                }
            },
            modifier = Modifier.fillMaxSize(),
            update = { vue ->
                val ligne = calques.trace ?: Polyline(vue).also {
                    it.outlinePaint.color = COULEUR_TRACE
                    it.outlinePaint.strokeWidth = 6f
                    vue.overlays.add(it)
                    calques.trace = it
                }
                // On n'ajoute que les points nouveaux : un vol de plusieurs
                // heures ne doit pas être recopié en entier à chaque seconde.
                if (points.size < calques.nbPoints) {
                    ligne.setPoints(points.map { GeoPoint(it.lat, it.lon) })
                } else {
                    for (i in calques.nbPoints until points.size) {
                        ligne.points.add(GeoPoint(points[i].lat, points[i].lon))
                    }
                }
                calques.nbPoints = points.size

                // Zone de nuit, sous les tracés : la carte montre d'un coup
                // d'œil où il fait jour et où il fait nuit.
                val nuit = calques.nuit ?: Polygon(vue).also {
                    it.fillPaint.color = 0x66000812
                    it.outlinePaint.color = 0x00000000
                    it.setGeodesic(false)
                    vue.overlays.add(0, it)
                    calques.nuit = it
                }
                nuit.setPoints(
                    Soleil.terminateur(System.currentTimeMillis())
                        .map { (lat, lon) -> GeoPoint(lat, lon) },
                )

                calques.depart = poserMarqueur(vue, calques.depart, depart, "Départ")
                calques.arrivee = poserMarqueur(vue, calques.arrivee, arrivee, "Arrivée")

                // Cap utilisable seulement en mouvement : à l'arrêt, le GPS
                // n'a pas de route et la carte resterait orientée au hasard.
                val vitesse = dernier?.vitesseSolKmh ?: 0.0
                val cap = dernier?.capDeg
                val routeEnHaut = cap != null && vitesse > 20.0

                // Petit avion : la position se lit d'un coup d'œil, sans avoir à
                // interpréter une punaise générique. Quand la carte est orientée
                // route en haut, l'avion reste droit.
                val avion = calques.avion ?: Marker(vue).apply {
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    setIcon(ContextCompat.getDrawable(contexte, R.drawable.ic_avion))
                    setFlat(false)
                    title = "Position"
                }.also {
                    vue.overlays.add(it)
                    calques.avion = it
                }
                if (dernier != null) {
                    avion.position = GeoPoint(dernier.lat, dernier.lon)
                    avion.rotation = if (routeEnHaut) 0f else (cap ?: 0.0).toFloat()
                    avion.isEnabled = true
                } else {
                    avion.isEnabled = false
                }

                // Orientation route en haut : c'est ce qui faisait « bizarre »,
                // la carte restait nord en haut et l'avion semblait partir de
                // travers à chaque virage.
                vue.setMapOrientation(if (routeEnHaut) -cap!!.toFloat() else 0f)

                if (!aCadre.value) {
                    when {
                        // Priorité à la position : cadrer sur l'avion. Cadrer sur
                        // départ + arrivée mettait la carte à l'échelle du pays,
                        // où l'avion ne bougeait que de quelques pixels.
                        dernier != null -> {
                            vue.controller.setZoom(11.0)
                            vue.controller.setCenter(GeoPoint(dernier.lat, dernier.lon))
                        }
                        depart != null && arrivee != null -> vue.zoomToBoundingBox(
                            BoundingBox.fromGeoPoints(
                                listOf(
                                    GeoPoint(depart.lat, depart.lon),
                                    GeoPoint(arrivee.lat, arrivee.lon),
                                ),
                            ).increaseByScale(1.4f),
                            false,
                        )
                        depart != null -> {
                            vue.controller.setZoom(8.0)
                            vue.controller.setCenter(GeoPoint(depart.lat, depart.lon))
                        }
                        else -> Unit
                    }
                    aCadre.value = true
                }

                // Suivi souple : on recentre seulement quand l'avion sort du
                // tiers central. Un recentrage systématique empêcherait toute
                // manipulation manuelle de la carte.
                if (dernier != null) {
                    val position = GeoPoint(dernier.lat, dernier.lon)
                    val ecran = vue.projection.toPixels(position, null)
                    val margeX = vue.width * 0.22f
                    val margeY = vue.height * 0.22f
                    if (ecran != null && (
                            ecran.x < margeX || ecran.x > vue.width - margeX ||
                                ecran.y < margeY || ecran.y > vue.height - margeY
                            )
                    ) {
                        vue.controller.animateTo(position)
                    }
                }
                vue.invalidate()
            },
        )

        // Cycle de vie osmdroid : sans onResume(), le fournisseur de tuiles peut
        // rester à l'arrêt et la carte s'affiche vide.
        LaunchedEffect(carte.value) { carte.value?.onResume() }

        if (horsLigne) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.92f),
                modifier = Modifier.align(Alignment.TopCenter).padding(8.dp),
            ) {
                Text(
                    "Carte hors ligne : pas de réseau et aucune tuile en cache. " +
                        "Utilise « Préparer la carte » avant le décollage.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(8.dp),
                )
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            carte.value?.onPause()
            carte.value?.onDetach()
        }
    }
}

/** Calques réutilisés par la carte : un seul jeu d'objets pour tout le vol. */
private class CalquesCarte {
    var nuit: Polygon? = null
    var trace: Polyline? = null
    var nbPoints: Int = 0
    var depart: Marker? = null
    var arrivee: Marker? = null
    var avion: Marker? = null
}

/**
 * Pose (ou déplace) un marqueur d'aéroport. Le marqueur est créé une fois puis
 * réutilisé : en recréer un à chaque point faisait clignoter la carte.
 */
private fun poserMarqueur(
    vue: MapView,
    existant: Marker?,
    aeroport: Aeroport?,
    titre: String,
): Marker? {
    if (aeroport == null) {
        existant?.let { it.isEnabled = false }
        return existant
    }
    val marqueur = existant ?: Marker(vue).apply {
        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
        vue.overlays.add(this)
    }
    marqueur.position = GeoPoint(aeroport.lat, aeroport.lon)
    marqueur.title = titre
    marqueur.isEnabled = true
    return marqueur
}

/** Vrai si une connexion réseau est disponible (pour expliquer une carte vide). */
private fun reseauDisponible(contexte: Context): Boolean {
    return try {
        val gestionnaire = contexte.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
            ?: return true
        val reseau = gestionnaire.activeNetwork ?: return false
        val capacites = gestionnaire.getNetworkCapabilities(reseau) ?: return false
        capacites.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
    } catch (_: Throwable) {
        true
    }
}

/**
 * Bandeau de mesures du vol : altitude, vitesse sol, cap, vitesse verticale,
 * distance et durée restantes. Sans point GPS ou sans destination, on affiche un
 * libellé neutre (« destination inconnue ») au lieu de planter.
 */
@Composable
private fun BandeauVol(ecran: EcranVol, onCorriger: () -> Unit) {
    val dernier = ecran.dernier
    val arrivee = ecran.arrivee

    val distanceRestante = if (dernier != null && arrivee != null) {
        VolSuivi.distanceRestanteKm(dernier.lat, dernier.lon, arrivee)
    } else null
    // Vitesse moyenne sur les points exploitables (vitesse sol strictement positive).
    val vitesses = ecran.points.map { it.vitesseSolKmh }.filter { it > 0.0 }
    val vitesseMoyenne = if (vitesses.isNotEmpty()) vitesses.average() else null
    val dureeRestante = if (distanceRestante != null && dernier != null) {
        VolSuivi.dureeRestanteMin(distanceRestante, dernier.vitesseSolKmh, vitesseMoyenne)
    } else null

    Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (ecran.origine == OrigineVol.DEVINEE && arrivee != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Destination probable : ${arrivee.nom} " +
                            "(${(confiance(ecran) * 100).roundToInt()} %)",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    TextButton(onClick = onCorriger) { Text("Corriger") }
                }
            }
            if (dernier == null) {
                Text("En attente du premier point GPS…", style = MaterialTheme.typography.bodyMedium)
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Mesure("Altitude", "${dernier.altitudeM.roundToInt()} m", Modifier.weight(1f))
                    Mesure("Vitesse sol", "${dernier.vitesseSolKmh.roundToInt()} km/h", Modifier.weight(1f))
                    Mesure("Cap", "${dernier.capDeg.roundToInt()}°", Modifier.weight(1f))
                }
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Mesure("Vitesse verticale", formatVitesseVerticale(dernier.vitesseVerticaleMs), Modifier.weight(1f))
                    Mesure(
                        "Distance restante",
                        if (distanceRestante != null) "${distanceRestante.roundToInt()} km" else "destination inconnue",
                        Modifier.weight(1f),
                    )
                    Mesure(
                        "Durée restante",
                        if (dureeRestante != null) "${dureeRestante} min" else "—",
                        Modifier.weight(1f),
                    )
                }
            }
            ecran.message?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/** Petite cellule « libellé / valeur » du bandeau de vol. */
@Composable
private fun Mesure(label: String, valeur: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(valeur, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}

/** Ligne « libellé / valeur » du résumé d'arrivée. */
@Composable
private fun LigneResume(label: String, valeur: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(valeur, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

// ---------------------------------------------------------------------------
// Aides : libellé, vitesse verticale, confiance, tuiles, partage
// ---------------------------------------------------------------------------

/** Libellé d'aéroport : code (IATA sinon OACI), nom, ville, pays. */
private fun libelleAeroport(aeroport: Aeroport): String {
    val code = when {
        aeroport.iata.isNotEmpty() -> aeroport.iata
        aeroport.icao.isNotEmpty() -> aeroport.icao
        else -> aeroport.code
    }
    val localisation = listOf(aeroport.ville, aeroport.pays).filter { it.isNotBlank() }.joinToString(", ")
    return if (localisation.isNotEmpty()) "$code · ${aeroport.nom} · $localisation" else "$code · ${aeroport.nom}"
}

/** Vitesse verticale lisible, avec une flèche de tendance. */
private fun formatVitesseVerticale(v: Double): String {
    val fleche = when {
        v > 0.5 -> "↗"
        v < -0.5 -> "↘"
        else -> "→"
    }
    return "$fleche ${"%.1f".format(v)} m/s"
}

/** Confiance de la devinette, 0 si aucun état de vol connu. */
private fun confiance(ecran: EcranVol): Double = ecran.etat?.confiance ?: 0.0

/** État du téléchargement des tuiles hors ligne. */
private sealed interface EtatTuiles {
    object Repos : EtatTuiles
    data class EnCours(val progression: Int, val total: Int, val zoomActuel: Int) : EtatTuiles
    object Reussi : EtatTuiles
    data class Echec(val erreurs: Int) : EtatTuiles

    /** Trajet trop long : on refuse plutôt que de moissonner le serveur. */
    data class Refuse(val tuiles: Int) : EtatTuiles
}

/**
 * Télécharge les tuiles (zooms [ZOOM_MIN] à [ZOOM_MAX]) autour du trajet
 * départ/arrivée via osmdroid [CacheManager], en publiant la progression sur le
 * thread principal. Échoue proprement sans réseau.
 */
private fun lancerTelechargementTuiles(
    contexte: Context,
    depart: Aeroport,
    arrivee: Aeroport,
    onEtat: (EtatTuiles) -> Unit,
) {
    // Les rappels de CacheManager arrivent sur un thread d'arrière-plan : on
    // repasse sur le thread principal avant de toucher à l'état Compose.
    val principal = Handler(Looper.getMainLooper())
    val publier: (EtatTuiles) -> Unit = { etat -> principal.post { onEtat(etat) } }

    try {
        // Carte jetable : sert uniquement à obtenir le fournisseur de tuiles et
        // le cache que CacheManager va remplir.
        val carte = MapView(contexte)
        carte.setTileSource(SourceTuiles.OSM)
        val gestionnaire = CacheManager(carte)

        // Boîte englobante départ + arrivée, élargie pour couvrir le trajet.
        val boite = BoundingBox.fromGeoPoints(
            listOf(GeoPoint(depart.lat, depart.lon), GeoPoint(arrivee.lat, arrivee.lon))
        ).increaseByScale(1.5f)

        // Pré-vérification : inutile de lancer une AsyncTask qui lèverait une
        // exception non interceptable ou moissonnerait le serveur.
        val tuilesPrevues = gestionnaire.possibleTilesInArea(boite, ZOOM_MIN, ZOOM_MAX)
        if (tuilesPrevues <= 0) {
            publier(EtatTuiles.Echec(0))
            return
        }
        if (tuilesPrevues > SourceTuiles.TUILLES_MAX) {
            JournalPlantage.etape("téléchargement de tuiles refusé ($tuilesPrevues tuiles)")
            publier(EtatTuiles.Refuse(tuilesPrevues))
            return
        }

        var total = 0
        gestionnaire.downloadAreaAsync(
            contexte,
            boite,
            ZOOM_MIN,
            ZOOM_MAX,
            object : CacheManager.CacheManagerCallback {
                override fun downloadStarted() {
                    publier(EtatTuiles.EnCours(0, 0, ZOOM_MIN))
                }
                override fun setPossibleTilesInArea(totalTuiles: Int) {
                    total = totalTuiles
                    publier(EtatTuiles.EnCours(0, totalTuiles, ZOOM_MIN))
                }
                override fun updateProgress(progress: Int, currentZoomLevel: Int, zoomMin: Int, zoomMax: Int) {
                    publier(EtatTuiles.EnCours(progress, total, currentZoomLevel))
                }
                override fun onTaskComplete() {
                    publier(EtatTuiles.Reussi)
                }
                override fun onTaskFailed(errors: Int) {
                    publier(EtatTuiles.Echec(errors))
                }
            },
        )
    } catch (e: Exception) {
        // Sans réseau (ou toute autre panne d'initialisation) : échec propre.
        publier(EtatTuiles.Echec(0))
    }
}

/**
 * Écrit le journal GPX dans cacheDir/gpx puis ouvre le sélecteur de partage via
 * FileProvider. Retourne un message d'erreur lisible si le partage échoue.
 */
private fun partagerGpx(contexte: Context, points: List<PointVol>): String? {
    return try {
        val nom = JournalGpx.nomFichier(LocalDate.now())
        val dossier = File(contexte.cacheDir, "gpx")
        dossier.mkdirs()
        val fichier = File(dossier, nom)
        fichier.writeText(JournalGpx.construire(points))

        val uri = FileProvider.getUriForFile(contexte, "${contexte.packageName}.fileprovider", fichier)
        val intention = Intent(Intent.ACTION_SEND).apply {
            type = "application/gpx+xml"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, nom)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        contexte.startActivity(Intent.createChooser(intention, "Partager le GPX"))
        null
    } catch (e: Exception) {
        "Partage impossible : ${e.message ?: "aucun récepteur disponible."}"
    }
}

/**
 * Bloc discret du journal de plantage : n'apparaît que si un plantage a été
 * enregistré, avec un partage manuel et un effacement.
 */
@Composable
private fun BlocJournalPlantage(contexte: android.content.Context) {
    var plantage by remember { mutableStateOf(JournalPlantage.dernierPlantage(contexte)) }
    val contenu = plantage ?: return
    HorizontalDivider(Modifier.padding(vertical = 8.dp))
    Text("Dernier plantage", style = MaterialTheme.typography.titleSmall)
    Text(
        contenu.lineSequence().take(6).joinToString("\n"),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
    )
    Row {
        TextButton(onClick = { contexte.startActivity(JournalPlantage.intentionPartage(contexte)) }) {
            Text("Envoyer le journal")
        }
        TextButton(onClick = {
            JournalPlantage.effacer(contexte)
            plantage = null
        }) { Text("Effacer") }
    }
}

/**
 * Sélecteur d'aéroport en feuille basse : la recherche est utilisable même avec
 * le clavier ouvert, contrairement au dialogue qui se retrouvait écrasé.
 *
 * Champ vide, on propose d'abord les destinations récentes puis les aéroports
 * voisins de la dernière position : dans les deux cas, un seul geste suffit.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeuilleChoixAeroport(
    titre: String,
    selection: Aeroport?,
    rechercher: (String) -> List<Aeroport>,
    recents: () -> List<Aeroport>,
    proches: () -> List<Aeroport>,
    onChoisir: (Aeroport) -> Unit,
    onFermer: () -> Unit,
) {
    var texte by remember { mutableStateOf("") }
    var resultats by remember { mutableStateOf<List<Aeroport>>(emptyList()) }
    var rechercheEnCours by remember { mutableStateOf(false) }
    // Lus une seule fois à l'ouverture : les lambdas touchent le disque.
    val listeRecents = remember { recents() }
    val listeProches = remember { proches() }

    // Recherche immédiate dès le premier caractère : le seuil de deux
    // caractères obligeait à taper plus que nécessaire, pour rien.
    LaunchedEffect(texte) {
        val requete = texte.trim()
        if (requete.isEmpty()) {
            resultats = emptyList()
            rechercheEnCours = false
            return@LaunchedEffect
        }
        rechercheEnCours = true
        delay(120)
        resultats = withContext(Dispatchers.Default) { rechercher(requete) }
        rechercheEnCours = false
    }

    ModalBottomSheet(onDismissRequest = onFermer) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 20.dp)) {
            Text(titre, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = texte,
                onValueChange = { texte = it },
                label = { Text("Rechercher") },
                placeholder = { Text("ex. SAN, San Diego, Kennedy…") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = if (texte.isNotEmpty()) {
                    {
                        IconButton(onClick = { texte = "" }) {
                            Icon(Icons.Filled.Close, "Effacer la saisie")
                        }
                    }
                } else {
                    null
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))

            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                if (texte.isBlank()) {
                    if (listeRecents.isNotEmpty()) {
                        item { EnteteListe("Récemment choisis") }
                        items(listeRecents) { aeroport ->
                            LigneAeroport(aeroport, retenu = aeroport.code == selection?.code) {
                                onChoisir(aeroport)
                                onFermer()
                            }
                        }
                    }
                    if (listeProches.isNotEmpty()) {
                        item { EnteteListe("À proximité") }
                        items(listeProches) { aeroport ->
                            LigneAeroport(aeroport, retenu = aeroport.code == selection?.code) {
                                onChoisir(aeroport)
                                onFermer()
                            }
                        }
                    }
                    if (listeRecents.isEmpty() && listeProches.isEmpty()) {
                        item {
                            Text(
                                "Tape un code IATA ou OACI, une ville ou le nom de " +
                                    "l'aéroport. Les quatre lettres suffisent (SAN pour San Diego).",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                } else {
                    if (rechercheEnCours && resultats.isEmpty()) {
                        item {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    } else if (resultats.isEmpty()) {
                        item {
                            Text(
                                "Aucun aéroport pour « ${texte.trim()} ».",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    items(resultats) { aeroport ->
                        LigneAeroport(aeroport, retenu = aeroport.code == selection?.code) {
                            onChoisir(aeroport)
                            onFermer()
                        }
                    }
                }
            }
        }
    }
}

/** Petit titre de section dans la liste d'aéroports. */
@Composable
private fun EnteteListe(titre: String) {
    Text(
        titre,
        Modifier.padding(start = 4.dp, top = 10.dp, bottom = 2.dp),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.outline,
    )
}

/** Ligne de résultat : code en gras, ville et nom en dessous. */
@Composable
private fun LigneAeroport(aeroport: Aeroport, retenu: Boolean, onClic: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clickable(onClick = onClic)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            color = if (retenu) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            shape = MaterialTheme.shapes.small,
        ) {
            Text(
                aeroport.iata.ifBlank { aeroport.icao }.ifBlank { aeroport.code },
                Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                libelleAeroport(aeroport),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (retenu) FontWeight.SemiBold else FontWeight.Normal,
            )
        }
        if (retenu) Icon(Icons.Filled.Place, null, modifier = Modifier.width(18.dp))
    }
    HorizontalDivider()
}

/**
 * Vue trajet : l'arc grand cercle entre le départ et l'arrivée, l'avion posé
 * dessus à sa position réelle. C'est la vue « long-courrier » : la route en
 * entier, pas le seul voisinage immédiat de l'appareil.
 */
@Composable
private fun CarteTrajet(
    depart: Aeroport?,
    arrivee: Aeroport?,
    dernier: PointVol?,
    modifier: Modifier = Modifier,
) {
    val carte = remember { mutableStateOf<MapView?>(null) }
    val contexte = LocalContext.current
    val calques = remember { CalquesTrajet() }

    Box(modifier) {
        AndroidView(
            factory = { c ->
                MapView(c).apply {
                    setTileSource(SourceTuiles.OSM)
                    setMultiTouchControls(true)
                    setUseDataConnection(true)
                    // Le monde entier doit tenir : on autorise le dézoom, mais
                    // toujours sans répéter la planisphère en bandes.
                    setScrollableAreaLimitLatitude(85.0, -85.0, 0)
                    setScrollableAreaLimitLongitude(-180.0, 180.0, 0)
                    setMinZoomLevel(1.0)
                    setMaxZoomLevel(19.0)
                    controller.setZoom(2.0)
                    controller.setCenter(GeoPoint(55.0, -30.0))
                    carte.value = this
                }
            },
            modifier = Modifier.fillMaxSize(),
            update = { vue ->
                val trace = if (depart != null && arrivee != null) {
                    GrandCercle.points(depart.lat, depart.lon, arrivee.lat, arrivee.lon, 128)
                        .map { GeoPoint(it.first, it.second) }
                } else {
                    emptyList()
                }

                // Liseré blanc sous le trait bleu : l'arc reste visible sur les
                // tuiles claires comme sur les océans.
                val bord = calques.bord ?: Polyline(vue).also {
                    it.outlinePaint.color = 0xFFFFFFFF.toInt()
                    it.outlinePaint.strokeWidth = 10f
                    vue.overlays.add(it)
                    calques.bord = it
                }
                val coeur = calques.coeur ?: Polyline(vue).also {
                    it.outlinePaint.color = 0xFF1E88E5.toInt()
                    it.outlinePaint.strokeWidth = 5f
                    vue.overlays.add(it)
                    calques.coeur = it
                }
                bord.setPoints(trace)
                coeur.setPoints(trace)

                calques.depart = poserMarqueur(vue, calques.depart, depart, "Départ")
                calques.arrivee = poserMarqueur(vue, calques.arrivee, arrivee, "Arrivée")

                // Zone de nuit, sous les tracés de la route.
                val nuit = calques.nuit ?: Polygon(vue).also {
                    it.fillPaint.color = 0x66000812
                    it.outlinePaint.color = 0x00000000
                    it.setGeodesic(false)
                    vue.overlays.add(0, it)
                    calques.nuit = it
                }
                nuit.setPoints(
                    Soleil.terminateur(System.currentTimeMillis())
                        .map { (lat, lon) -> GeoPoint(lat, lon) },
                )

                val avion = calques.avion ?: Marker(vue).apply {
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    setIcon(ContextCompat.getDrawable(contexte, R.drawable.ic_avion))
                    setFlat(false)
                    title = "Position"
                }.also {
                    vue.overlays.add(it)
                    calques.avion = it
                }
                if (dernier != null) {
                    avion.position = GeoPoint(dernier.lat, dernier.lon)
                    avion.rotation = (dernier.capDeg ?: 0.0).toFloat()
                    avion.isEnabled = true
                } else {
                    avion.isEnabled = false
                }

                vue.setMapOrientation(0f)
                vue.invalidate()
            },
        )
        LaunchedEffect(carte.value) { carte.value?.onResume() }

        // Cadrage de l'arc APRÈS la mesure de la vue : lancé avant, le calcul
        // tombait sur une largeur nulle, choisissait le zoom minimal, et la
        // planisphère s'affichait deux fois (plus courte que l'écran).
        LaunchedEffect(carte.value, depart?.code, arrivee?.code) {
            val vue = carte.value ?: return@LaunchedEffect
            if (depart == null || arrivee == null) return@LaunchedEffect
            delay(350)
            val trace = GrandCercle.points(
                depart.lat, depart.lon, arrivee.lat, arrivee.lon, 128,
            ).map { GeoPoint(it.first, it.second) }
            val boite = BoundingBox.fromGeoPoints(trace).increaseByScale(1.12f)
            vue.zoomToBoundingBox(boite, false)
            // Plancher de zoom : en dessous de 2, le monde tient dans l'écran
            // et osmdroid le recopie côte à côte. Le recentrage est refait
            // après le plancher, sinon on ne voyait que les Amériques.
            if (vue.zoomLevelDouble < 2.0) {
                vue.controller.setZoom(2.0)
                vue.controller.setCenter(boite.centerWithDateLine)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            carte.value?.onPause()
            carte.value?.onDetach()
        }
    }
}

/** Calques de la vue trajet : arc (bord + cœur) et marqueurs. */
private class CalquesTrajet {
    var nuit: Polygon? = null
    var bord: Polyline? = null
    var coeur: Polyline? = null
    var depart: Marker? = null
    var arrivee: Marker? = null
    var avion: Marker? = null
}

/**
 * Bandeau de la vue trajet : destination, heure d'arrivée, progression et
 * distance restante. Les temps restants sont calculés à la vitesse sol
 * courante ; l'heure locale est annoncée comme une estimation, faute de table
 * de fuseaux horaires dans la base d'aéroports.
 */
@Composable
private fun ResumeTrajet(
    depart: Aeroport?,
    arrivee: Aeroport?,
    dernier: PointVol?,
    points: List<PointVol>,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = Color(0xEE0B0F16),
        shape = RoundedCornerShape(20.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (arrivee == null) {
                Text(
                    "Choisis une destination pour voir la route complète.",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                )
                return@Column
            }

            // Tout est calculé ici, avant la mise en page : les valeurs servent
            // aussi bien au bloc de droite qu'à la barre de progression.
            val total = if (depart != null) {
                GrandCercle.distanceKm(depart.lat, depart.lon, arrivee.lat, arrivee.lon)
            } else {
                null
            }
            val fraction = if (depart != null && dernier != null) {
                GrandCercle.fractionParcourue(
                    depart.lat, depart.lon, arrivee.lat, arrivee.lon,
                    dernier.lat, dernier.lon,
                )
            } else {
                0.0
            }
            val restanteKm = total?.let { it * (1.0 - fraction) }
            val vitesses = points.map { it.vitesseSolKmh }.filter { it > 80.0 }
            val vitesseRetenue = when {
                (dernier?.vitesseSolKmh ?: 0.0) > 80.0 -> dernier!!.vitesseSolKmh
                vitesses.isNotEmpty() -> vitesses.average()
                else -> null
            }
            val minutes = if (restanteKm != null && vitesseRetenue != null) {
                (restanteKm / vitesseRetenue * 60.0).roundToInt()
            } else {
                null
            }

            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "ARRIVÉE",
                        color = Color(0xFF9AA7BC),
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 1.2.sp,
                    )
                    Text(
                        arrivee.iata.ifBlank { arrivee.icao }.ifBlank { arrivee.code },
                        color = Color.White,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        arrivee.ville.ifBlank { arrivee.nom },
                        color = Color(0xFFC7D2E0),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        minutes?.let { "≈ " + heureEstimee(it, arrivee.lon) } ?: "—",
                        color = Color(0xFFFFD54F),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        if (minutes != null) "heure locale estimée" else "heure inconnue",
                        color = Color(0xFF9AA7BC),
                        style = MaterialTheme.typography.labelSmall,
                    )
                    if (minutes != null) {
                        Text(
                            dureeTexte(minutes),
                            color = Color(0xFFC7D2E0),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            // Lumière du vol : calculée sur ce qu'il reste à parcourir, depuis
            // la position actuelle (ou le départ) jusqu'à l'arrivée estimée.
            // Sans vitesse sol (au sol, ou au tout début), on répond quand même
            // à la question « jour ou nuit ? » avec une vitesse de croisière
            // type long-courrier, annoncée comme une hypothèse.
            val minutesLumiere = minutes ?: restanteKm
                ?.takeIf { it > 1.0 }
                ?.let { (it / 850.0 * 60.0).roundToInt() }
            val lumiere = if (minutesLumiere != null && arrivee != null) {
                val latDepuis = dernier?.lat ?: depart?.lat
                val lonDepuis = dernier?.lon ?: depart?.lon
                if (latDepuis != null && lonDepuis != null) {
                    val maintenant = System.currentTimeMillis()
                    Soleil.bilanVol(
                        latDepart = latDepuis,
                        lonDepart = lonDepuis,
                        latArrivee = arrivee.lat,
                        lonArrivee = arrivee.lon,
                        debutMs = maintenant,
                        finMs = maintenant + minutesLumiere * 60_000L,
                    )
                } else {
                    null
                }
            } else {
                null
            }
            if (lumiere != null) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        color = when {
                            lumiere.toutJour -> Color(0x33FFD54F)
                            lumiere.toutNuit -> Color(0x3390CAF9)
                            else -> Color(0x33B39DDB)
                        },
                        shape = RoundedCornerShape(50),
                    ) {
                        Text(
                            when {
                                lumiere.toutJour -> "JOUR"
                                lumiere.toutNuit -> "NUIT"
                                else -> "JOUR + NUIT"
                            },
                            color = when {
                                lumiere.toutJour -> Color(0xFFFFD54F)
                                lumiere.toutNuit -> Color(0xFF90CAF9)
                                else -> Color(0xFFB39DDB)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            lumiere.resume(),
                            color = Color.White,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            lumiere.detail() +
                                if (minutes == null) " · hypothèse 850 km/h" else "",
                            color = Color(0xFF9AA7BC),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }

            if (depart != null && total != null && total > 0.0) {
                LinearProgressIndicator(
                    progress = { fraction.toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                )
                Row(Modifier.fillMaxWidth()) {
                    Text(
                        "${distanceTexte(total * fraction)} parcourus",
                        color = Color(0xFFC7D2E0),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "${distanceTexte(total * (1.0 - fraction))} restants · " +
                            "${(fraction * 100).roundToInt()} %",
                        color = Color(0xFFC7D2E0),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

/** Heure d'arrivée estimée, exprimée dans le fuseau approximatif de la longitude. */
private fun heureEstimee(minutes: Int, longitudeArrivee: Double): String {
    val arrivee = java.time.Instant.now().plusSeconds(minutes * 60L)
    val decalage = GrandCercle.decalageHoraireEstime(longitudeArrivee)
    val heure = java.time.LocalTime.ofInstant(arrivee, java.time.ZoneOffset.ofHours(decalage))
    return "%02d:%02d".format(heure.hour, heure.minute)
}

/** « 5 h 12 » ou « 48 min ». */
private fun dureeTexte(minutes: Int): String {
    if (minutes < 60) return "$minutes min"
    return "${minutes / 60} h ${(minutes % 60).toString().padStart(2, '0')}"
}

/** Distance lisible : « 3 210 km ». */
private fun distanceTexte(km: Double): String {
    val arrondi = km.roundToInt()
    return "%,d km".format(java.util.Locale.FRANCE, arrondi).replace('\u202F', ' ')
}

/**
 * Plan de sommeil : à partir des deux aéroports déjà choisis et des heures
 * locales de décollage et d'atterrissage, dit s'il faut dormir pendant le vol,
 * se coucher en arrivant ou tenir jusqu'au soir.
 *
 * Les heures sont saisies telles qu'elles figurent sur le billet, chacune dans
 * le fuseau de son aéroport. La date d'arrivée est déduite : on avance d'un jour
 * tant que l'atterrissage tombe avant le décollage.
 */
@Composable
private fun CartePlanSommeil(ecran: EcranVol) {
    val depart = ecran.depart
    val arrivee = ecran.arrivee
    if (depart == null || arrivee == null) return

    var ouvert by rememberSaveable { mutableStateOf(false) }
    var heureDepart by rememberSaveable { mutableStateOf("") }
    var heureArrivee by rememberSaveable { mutableStateOf("") }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Plan de sommeil",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                )
                TextButton(onClick = { ouvert = !ouvert }) {
                    Text(if (ouvert) "Fermer" else "Calculer")
                }
            }
            if (!ouvert) {
                Text(
                    "Dormir dans l'avion, se coucher en arrivant ou tenir jusqu'au soir : " +
                        "saisis les heures du billet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                )
                return@Column
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = heureDepart,
                    onValueChange = { heureDepart = filtrerHeure(it) },
                    label = { Text("Décollage") },
                    placeholder = { Text("14:30") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = heureArrivee,
                    onValueChange = { heureArrivee = filtrerHeure(it) },
                    label = { Text("Atterrissage") },
                    placeholder = { Text("16:30") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                "Heures locales de chaque aéroport, comme sur le billet.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
            )

            val plan = planDeSommeil(depart, arrivee, heureDepart, heureArrivee)
            if (plan == null) {
                Text(
                    "Saisis les deux heures au format HH:MM.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                )
                return@Column
            }

            Text(
                plan.intensite + " · " + when (plan.sens) {
                    PlanSommeil.Sens.EST -> "vers l'est"
                    PlanSommeil.Sens.OUEST -> "vers l'ouest"
                    PlanSommeil.Sens.AUCUN -> "même fuseau"
                } + " · " + (if (plan.decalageHeures > 0) "+" else "") +
                    plan.decalageHeures + " h · vol " + dureeTexte(plan.dureeVolMinutes),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(plan.consigneVol, style = MaterialTheme.typography.bodyMedium)
            Text(plan.consigneArrivee, style = MaterialTheme.typography.bodyMedium)
            plan.conseils.forEach { conseil ->
                Text(
                    conseil.titre + " : " + conseil.texte,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                "Repères de sommeil, pas un avis médical.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
            )
        }
    }
}

/** Ne garde que des chiffres et insère les deux-points : « 1430 » devient « 14:30 ». */
private fun filtrerHeure(texte: String): String {
    val chiffres = texte.filter { it.isDigit() }.take(4)
    return if (chiffres.length <= 2) chiffres
    else chiffres.take(2) + ":" + chiffres.drop(2)
}

/**
 * Construit les heures locales puis cherche la première date d'arrivée
 * cohérente (même jour, puis jours suivants) pour un vol qui peut passer minuit.
 */
private fun planDeSommeil(
    depart: Aeroport,
    arrivee: Aeroport,
    heureDepart: String,
    heureArrivee: String,
): PlanSommeil.Plan? {
    val tDep = heureLocale(heureDepart) ?: return null
    val tArr = heureLocale(heureArrivee) ?: return null
    val jour = LocalDate.now()
    for (decalage in 0..3) {
        val plan = PlanSommeil.calculer(
            depart = depart,
            arrivee = arrivee,
            departLocal = jour.atTime(tDep),
            arriveeLocal = jour.plusDays(decalage.toLong()).atTime(tArr),
        )
        if (plan != null) return plan
    }
    return null
}

private fun heureLocale(texte: String): LocalTime? {
    val morceaux = texte.split(":")
    val h = morceaux.getOrNull(0)?.toIntOrNull() ?: return null
    val m = morceaux.getOrNull(1)?.toIntOrNull() ?: return null
    if (h !in 0..23 || m !in 0..59) return null
    return LocalTime.of(h, m)
}

