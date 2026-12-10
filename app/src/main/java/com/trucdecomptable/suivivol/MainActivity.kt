package com.trucdecomptable.suivivol

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.trucdecomptable.suivivol.ui.DialogueMiseAJour
import com.trucdecomptable.suivivol.ui.EcranArrivee
import com.trucdecomptable.suivivol.ui.EcranParametres
import com.trucdecomptable.suivivol.ui.EcranPreparation
import com.trucdecomptable.suivivol.ui.EcranSuiviVol
import com.trucdecomptable.suivivol.ui.VolViewModel
import com.trucdecomptable.suivivol.update.UpdateManager
import org.osmdroid.config.Configuration

/** Écrans de l'application, encodés en Int pour rester sauvegardables dans le Bundle. */
private const val ECRAN_PREPARATION = 0
private const val ECRAN_VOL = 1
private const val ECRAN_ARRIVEE = 2
private const val ECRAN_PARAMETRES = 3

/**
 * Point d'entrée : initialise osmdroid (user-agent non vide obligatoire pour les
 * serveurs de tuiles), puis affiche les trois écrans pilotés par le [VolViewModel]
 * sans navigation lourde (un simple état local).
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // osmdroid doit être configuré avant la création de toute MapView : on
        // charge les préférences et on force un user-agent non vide (exigé par
        // les serveurs de tuiles, sinon aucune tuile n'est servie).
        val preferences = getSharedPreferences("osmdroid", Context.MODE_PRIVATE)
        Configuration.getInstance().load(this, preferences)
        if (Configuration.getInstance().userAgentValue.isNullOrBlank()) {
            Configuration.getInstance().userAgentValue = packageName
        }
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    Racine()
                }
            }
        }
    }
}

@Composable
private fun Racine() {
    val contexte = LocalContext.current
    // La clé de session force la création d'un nouveau VolViewModel quand on
    // l'incrémente : c'est le mécanisme « remettre l'état à zéro » (nouveau vol
    // ou effacement du choix), sans avoir à ajouter de méthode au ViewModel.
    var cleSession by rememberSaveable { mutableIntStateOf(0) }
    val vueModele: VolViewModel = viewModel(key = "suivi-vol-$cleSession")
    val ecran by vueModele.ecran.collectAsStateWithLifecycle()
    val detection by vueModele.detection.collectAsStateWithLifecycle()
    val reglages by vueModele.reglages.collectAsStateWithLifecycle()

    // Écran courant : un simple état local suffit, pas de bibliothèque de nav.
    var ecranApp by rememberSaveable { mutableIntStateOf(ECRAN_PREPARATION) }

    // Permission de localisation demandée au premier lancement ; un refus est
    // signalé par une bannière et le suivi reste inactif (le ViewModel gère
    // aussi ce cas en posant un message au lieu de planter).
    var permissionRefusee by rememberSaveable { mutableStateOf(false) }
    // Android 13+ : sans POST_NOTIFICATIONS, la notification du service de
    // premier plan n'apparaît pas (le suivi continue, mais sans indication).
    val lanceurNotifications = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    val lanceurPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { accordee ->
        permissionRefusee = !accordee
        // Permission accordée : on relance la détection automatique, sinon
        // l'écran resterait sur « Localisation refusée » jusqu'au prochain lancement.
        if (accordee) {
            demanderNotifications(contexte, lanceurNotifications)
            vueModele.lancerDetection()
        }
    }
    LaunchedEffect(Unit) {
        if (ContextCompat.checkSelfPermission(contexte, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            lanceurPermission.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        } else {
            permissionRefusee = false
            demanderNotifications(contexte, lanceurNotifications)
            // Permission déjà accordée : c'est ici que démarre la détection (le
            // ViewModel ne le fait plus dans son constructeur, cf. VolViewModel).
            vueModele.lancerDetection()
        }
    }

    // Transitions pilotées par l'état de vol : préparation → vol → arrivée.
    LaunchedEffect(ecran.enVol) {
        when {
            ecran.enVol && ecranApp != ECRAN_PARAMETRES -> ecranApp = ECRAN_VOL
            !ecran.enVol && ecranApp == ECRAN_VOL -> ecranApp = ECRAN_ARRIVEE
        }
    }

    // Mise à jour : une vérification par lancement (UpdateManager limite de
    // lui-même à une fois par heure), et la fenêtre suit son état.
    val etatMaj by UpdateManager.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { UpdateManager.checkAtLaunch(contexte, skippedVersion = "") }

    if (ecranApp != ECRAN_VOL) {
        DialogueMiseAJour(
            etat = etatMaj,
            onTelecharger = { UpdateManager.download(contexte) },
            onInstaller = { UpdateManager.install(contexte) },
            onAutoriser = { UpdateManager.openInstallSettings(contexte) },
            onFermer = { UpdateManager.dismiss() },
        )
    }

    when (ecranApp) {
        ECRAN_PREPARATION -> EcranPreparation(
            ecran = ecran,
            detection = detection,
            permissionRefusee = permissionRefusee,
            rechercher = vueModele::rechercher,
            choisirDepart = vueModele::choisirDepart,
            choisirArrivee = vueModele::choisirArrivee,
            demarrerSuivi = vueModele::demarrerSuivi,
            relancerDetection = vueModele::lancerDetection,
            onOuvrirParametres = { ecranApp = ECRAN_PARAMETRES },
            recents = vueModele::recents,
            proches = vueModele::proches,
        )
        ECRAN_PARAMETRES -> EcranParametres(
            reglages = reglages,
            onMode = vueModele::setModeAffichage,
            onAlterne = vueModele::setAlterne,
            onDuree = vueModele::setDureeAlternance,
            onTransparence = vueModele::setTransparence,
            onRetour = { ecranApp = if (ecran.enVol) ECRAN_VOL else ECRAN_PREPARATION },
        )
        ECRAN_VOL -> EcranSuiviVol(
            ecran = ecran,
            reglages = reglages,
            onOuvrirParametres = { ecranApp = ECRAN_PARAMETRES },
            rechercher = vueModele::rechercher,
            corrigerArrivee = vueModele::corrigerArrivee,
            arreterSuivi = vueModele::arreterSuivi,
            onMode = vueModele::setModeAffichage,
            onTransparence = vueModele::setTransparence,
            onPlacement = vueModele::deplacerCadran,
            onReinitialiserCadrans = vueModele::reinitialiserCadrans,
            onCadransReduits = vueModele::setCadransReduits,
        )
        ECRAN_ARRIVEE -> EcranArrivee(
            ecran = ecran,
            nouveauVol = {
                ecranApp = ECRAN_PREPARATION
                cleSession++
            },
        )
    }
}

/**
 * Demande la permission d'afficher des notifications sur Android 13 et plus.
 * Nécessaire pour que la notification du service de premier plan soit visible ;
 * un refus ne bloque pas le suivi, il prive seulement l'utilisateur du rappel.
 */
private fun demanderNotifications(
    contexte: Context,
    lanceur: ActivityResultLauncher<String>,
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(contexte, Manifest.permission.POST_NOTIFICATIONS)
        != PackageManager.PERMISSION_GRANTED
    ) {
        lanceur.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
