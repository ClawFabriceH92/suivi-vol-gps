package com.trucdecomptable.suivivol.vol

import com.trucdecomptable.suivivol.data.Aeroport
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Plan de sommeil d'un voyage : que faire de sa nuit avant, pendant et après le
 * vol, à partir des deux aéroports et des heures locales de décollage et
 * d'atterrissage.
 *
 * Logique volontairement simple et explicite, sans modèle ni réseau :
 *  - moins de 3 heures de décalage : rien à aménager ;
 *  - le vol est mis à profit s'il recouvre la nuit de la destination (22h30-7h)
 *    pendant au moins 1h30 ;
 *  - le jour de l'arrivée, la consigne dépend de l'heure locale d'atterrissage.
 *
 * Les repères (3 heures de décalage, nuit de 22h30 à 7h, sens est plus
 * difficile que l'ouest) sont les recommandations usuelles sur le décalage
 * horaire. Ce n'est pas un avis médical.
 */
object PlanSommeil {

    enum class Sens { EST, OUEST, AUCUN }

    data class Conseil(val titre: String, val texte: String)

    data class Plan(
        val decalageHeures: Int,
        val sens: Sens,
        val dureeVolMinutes: Int,
        val intensite: String,
        val dormirEnVol: Boolean,
        val consigneVol: String,
        val consigneArrivee: String,
        val conseils: List<Conseil>,
    )

    private val HEURE = DateTimeFormatter.ofPattern("HH:mm")

    /** Fuseau de l'aéroport, ou estimation par longitude si la base l'ignore. */
    fun fuseau(aeroport: Aeroport): ZoneId {
        val tz = aeroport.tz.trim()
        if (tz.isNotEmpty()) {
            runCatching { return ZoneId.of(tz) }
        }
        // 15° de longitude = 1 heure ; arrondi au plus proche, borné.
        val heures = (aeroport.lon / 15.0).roundToInt().coerceIn(-12, 14)
        return ZoneOffset.ofHours(heures)
    }

    /**
     * Calcule le plan. Renvoie null si les heures sont incohérentes (arrivée
     * avant le décollage), pour que l'écran puisse le dire au lieu d'afficher
     * un plan faux.
     */
    fun calculer(
        depart: Aeroport,
        arrivee: Aeroport,
        departLocal: LocalDateTime,
        arriveeLocal: LocalDateTime,
    ): Plan? {
        val zoneDepart = fuseau(depart)
        val zoneArrivee = fuseau(arrivee)
        val instantDepart = departLocal.atZone(zoneDepart).toInstant()
        val instantArrivee = arriveeLocal.atZone(zoneArrivee).toInstant()
        if (!instantArrivee.isAfter(instantDepart)) return null

        val dureeMinutes = ((instantArrivee.epochSecond - instantDepart.epochSecond) / 60).toInt()
        val offsetDepart = zoneDepart.rules.getOffset(instantDepart).totalSeconds
        val offsetArrivee = zoneArrivee.rules.getOffset(instantArrivee).totalSeconds
        val decalageMinutes = (offsetArrivee - offsetDepart) / 60
        val decalageHeures = (decalageMinutes / 60.0).roundToInt()
        val sens = when {
            decalageHeures > 0 -> Sens.EST
            decalageHeures < 0 -> Sens.OUEST
            else -> Sens.AUCUN
        }

        // Nuit de la destination qui entoure l'atterrissage : 22h30 -> 7h00.
        val debutNuitLocal = if (arriveeLocal.hour < 8) {
            arriveeLocal.toLocalDate().minusDays(1).atTime(22, 30)
        } else {
            arriveeLocal.toLocalDate().atTime(22, 30)
        }
        val finNuitLocal = debutNuitLocal.plusHours(8).plusMinutes(30)
        val debutNuit = debutNuitLocal.atZone(zoneArrivee).toInstant()
        val finNuit = finNuitLocal.atZone(zoneArrivee).toInstant()

        val debutCommun = maxOf(instantDepart, debutNuit)
        val finCommune = minOf(instantArrivee, finNuit)
        val recouvrementMinutes =
            ((finCommune.epochSecond - debutCommun.epochSecond) / 60).toInt()

        val dormirEnVol = abs(decalageHeures) >= 3 && recouvrementMinutes >= 90
        val consigneVol = if (dormirEnVol) {
            val debut = debutCommun.atZone(zoneArrivee)
            val fin = finCommune.atZone(zoneArrivee)
            val debutChezSoi = debutCommun.atZone(zoneDepart)
            val finChezSoi = finCommune.atZone(zoneDepart)
            "Dors dans l'avion de ${debut.format(HEURE)} à ${fin.format(HEURE)} " +
                "(heure de ${arrivee.ville}), soit ${debutChezSoi.format(HEURE)} à " +
                "${finChezSoi.format(HEURE)} heure de ${depart.ville}. Un seul bloc, " +
                "pas une sieste entrecoupée."
        } else if (abs(decalageHeures) < 3) {
            "Aucun décalage à compenser : dors selon ton rythme habituel."
        } else {
            "Ne dors pas pendant ce vol : il ne couvre pas la nuit de " +
                "${arrivee.ville}. Garde le sommeil pour l'heure locale."
        }

        val heureArrivee = arriveeLocal.hour
        val consigneArrivee = when (heureArrivee) {
            in 22..23, in 0..4 ->
                "Couche-toi dès l'arrivée (il est ${arriveeLocal.format(HEURE)} sur place), " +
                    "réveil à l'heure du matin locale, pas de grasse matinée."
            in 5..11 ->
                "Reste éveillé : lumière du matin, dehors si possible. Sieste de 20 minutes " +
                    "maximum avant 15h. Coucher à 22h30 locale."
            in 12..17 ->
                "Tiens jusqu'à 22h30 locale. Une sieste de 20 minutes maximum si tu tiens mal, " +
                    "jamais après 16h."
            else ->
                "Couche-toi à l'heure locale le soir (22h30-23h), sans sieste d'ici là."
        }

        val intensite = when {
            abs(decalageHeures) < 3 -> "Pas de décalage notable"
            abs(decalageHeures) < 6 -> "Décalage léger"
            abs(decalageHeures) < 10 -> "Décalage marqué"
            else -> "Décalage important"
        }

        val conseils = mutableListOf<Conseil>()
        when (sens) {
            Sens.EST -> {
                conseils.add(
                    Conseil(
                        "Lumière",
                        "Vers l'est, avance ton horloge : cherche la lumière le matin à " +
                            "l'arrivée, évite la lumière vive après 18h.",
                    )
                )
                conseils.add(
                    Conseil(
                        "Récupération",
                        "Compte environ ${abs(decalageHeures)} jour(s) pour te recaler. " +
                            "Le sens est vers l'est : c'est le plus difficile.",
                    )
                )
            }
            Sens.OUEST -> {
                conseils.add(
                    Conseil(
                        "Lumière",
                        "Vers l'ouest, retarde ton horloge : lumière en fin d'après-midi, " +
                            "évite la lumière franche au petit matin.",
                    )
                )
                conseils.add(
                    Conseil(
                        "Récupération",
                        "Compte environ ${maxOf(1, abs(decalageHeures) / 2)} jour(s) pour te " +
                            "recaler, souvent plus facile qu'en allant vers l'est.",
                    )
                )
            }
            Sens.AUCUN -> conseils.add(
                Conseil(
                    "Rythme",
                    "Même fuseau : garde tes horaires habituels, l'avion ne change rien.",
                )
            )
        }
        conseils.add(
            Conseil(
                "Pendant le vol",
                "Eau plutôt qu'alcool, café avant 14h heure de destination, repas léger. " +
                    "Les insomnies de la première nuit viennent souvent de là.",
            )
        )
        if (dureeMinutes < 90) {
            conseils.add(
                Conseil(
                    "Vol court",
                    "Moins d'1h30 de vol : aucune stratégie de sommeil n'a d'effet, " +
                        "garde simplement ton rythme.",
                )
            )
        }

        return Plan(
            decalageHeures = decalageHeures,
            sens = sens,
            dureeVolMinutes = dureeMinutes,
            intensite = intensite,
            dormirEnVol = dormirEnVol,
            consigneVol = consigneVol,
            consigneArrivee = consigneArrivee,
            conseils = conseils,
        )
    }
}
