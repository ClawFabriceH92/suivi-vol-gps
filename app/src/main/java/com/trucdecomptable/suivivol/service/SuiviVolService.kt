package com.trucdecomptable.suivivol.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.trucdecomptable.suivivol.MainActivity
import com.trucdecomptable.suivivol.R

/**
 * Service de premier plan qui maintient le processus actif pendant toute la
 * durée du vol.
 *
 * ## Pourquoi
 *
 * Sans service de premier plan, Android pouvait tuer le processus dès que
 * l'application passait en arrière-plan ou que l'écran s'éteignait : le
 * `LocationListener` disparaissait avec lui et le vol n'était plus enregistré,
 * alors que le manifeste déclarait déjà `FOREGROUND_SERVICE(_LOCATION)` et que
 * la SPEC promet un suivi continu.
 *
 * ## Ce qu'il fait, et ce qu'il ne fait pas
 *
 * Le service ne s'abonne pas lui-même au GPS : l'abonnement et le calcul du vol
 * restent dans le ViewModel, dans le même processus, et le service garantit
 * seulement que ce processus reste au premier plan (notification permanente,
 * type `location`). Le suivi s'arrête donc proprement quand le ViewModel est
 * détruit ([com.trucdecomptable.suivivol.ui.VolViewModel.onCleared]) ou quand
 * l'utilisateur appuie sur « Arrêter le suivi ».
 *
 * La trace n'est toujours pas écrite sur le disque : une mort brutale du
 * processus perd le vol en cours, et l'interface le dit désormais.
 */
class SuiviVolService : Service() {

    override fun onCreate() {
        super.onCreate()
        creerCanal()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = construireNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                ID_NOTIFICATION,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
        } else {
            startForeground(ID_NOTIFICATION, notification)
        }
        // Pas de redémarrage automatique : sans activité, il n'y a plus personne
        // pour traiter les points et la notification mentirait.
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun creerCanal() {
        val gestionnaire = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val canal = NotificationChannel(
            CANAL,
            "Suivi de vol",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Maintient l'enregistrement de la position pendant le vol."
            setShowBadge(false)
        }
        gestionnaire.createNotificationChannel(canal)
    }

    private fun construireNotification(): Notification {
        val ouvrir = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CANAL)
            .setSmallIcon(R.drawable.ic_stat_suivi)
            .setContentTitle("Suivi de vol en cours")
            .setContentText("Position GPS enregistrée pendant le vol.")
            .setContentIntent(ouvrir)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        private const val CANAL = "suivi_vol"
        private const val ID_NOTIFICATION = 42

        /** Démarre le service (idempotent : un second appel ne crée rien de plus). */
        fun demarrer(contexte: Context) {
            ContextCompat.startForegroundService(
                contexte,
                Intent(contexte, SuiviVolService::class.java),
            )
        }

        /** Arrête le service et retire la notification. */
        fun arreter(contexte: Context) {
            contexte.stopService(Intent(contexte, SuiviVolService::class.java))
        }
    }
}
