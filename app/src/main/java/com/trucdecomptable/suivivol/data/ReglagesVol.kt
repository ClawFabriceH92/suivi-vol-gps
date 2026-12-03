package com.trucdecomptable.suivivol.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** Ce que l'utilisateur veut voir pendant le vol. */
enum class ModeAffichage {
    /** Carte seule, plein écran. */
    CARTE,

    /** Cadrans seuls, sans fond de carte. */
    CADRANS,

    /** Les deux : carte en fond, cadrans par-dessus. */
    DEUX,
}

/**
 * Position et taille d'un cadran, exprimées en fractions du conteneur.
 *
 * Les fractions, et non des pixels, permettent de retrouver la même disposition
 * sur un autre téléphone ou après une rotation. [cx] et [cy] désignent le CENTRE
 * du cadran, [taille] son côté en fraction de la largeur du conteneur.
 */
data class PlacementCadran(
    val cx: Float = 0.5f,
    val cy: Float = 0.5f,
    val taille: Float = 0.42f,
) {
    fun borner(): PlacementCadran = PlacementCadran(
        cx = cx.coerceIn(0.05f, 0.95f),
        cy = cy.coerceIn(0.05f, 0.95f),
        taille = taille.coerceIn(TAILLE_MIN, TAILLE_MAX),
    )

    companion object {
        const val TAILLE_MIN = 0.26f
        const val TAILLE_MAX = 0.62f
    }
}

/** Identifiants stables des quatre cadrans (sert aussi de clé de stockage). */
object Cadrans {
    const val CAP = "cap"
    const val VARIO = "vario"
    const val VITESSE = "vitesse"
    const val ALTITUDE = "altitude"
    val TOUS = listOf(CAP, VARIO, VITESSE, ALTITUDE)
}

/** Disposition 2 x 2 d'origine, utilisée tant que l'utilisateur n'a rien bougé. */
val PLACEMENTS_DEFAUT: Map<String, PlacementCadran> = mapOf(
    Cadrans.CAP to PlacementCadran(0.27f, 0.27f, 0.42f),
    Cadrans.VARIO to PlacementCadran(0.73f, 0.27f, 0.42f),
    Cadrans.VITESSE to PlacementCadran(0.27f, 0.73f, 0.42f),
    Cadrans.ALTITUDE to PlacementCadran(0.73f, 0.73f, 0.42f),
)

/** Disposition par défaut en paysage : les quatre cadrans sur une seule ligne. */
val PLACEMENTS_PAYSAGE: Map<String, PlacementCadran> = mapOf(
    Cadrans.CAP to PlacementCadran(0.14f, 0.50f, 0.44f),
    Cadrans.VARIO to PlacementCadran(0.38f, 0.50f, 0.44f),
    Cadrans.VITESSE to PlacementCadran(0.62f, 0.50f, 0.44f),
    Cadrans.ALTITUDE to PlacementCadran(0.86f, 0.50f, 0.44f),
)

/**
 * Réglages d'affichage de l'écran de vol.
 *
 * [transparenceCadrans] est l'opacité des panneaux de cadrans en pourcentage :
 * 100 = panneaux opaques (cadrans très lisibles, carte cachée dessous),
 * 0 = panneaux invisibles (seuls les traits des cadrans restent).
 */
data class ReglagesVol(
    val mode: ModeAffichage = ModeAffichage.DEUX,
    val alterne: Boolean = false,
    val dureeAlternanceSec: Int = 10,
    val transparenceCadrans: Int = 85,
    val placements: Map<String, PlacementCadran> = PLACEMENTS_DEFAUT,
    /** Cadrans affichés en petit : toucher l'un d'eux l'agrandit. */
    val cadransReduits: Boolean = false,
    /** Disposition propre au mode paysage, indépendante de celle du portrait. */
    val placementsPaysage: Map<String, PlacementCadran> = PLACEMENTS_PAYSAGE,
)

/** Durées proposées pour le mode alterné. */
val DUREES_ALTERNANCE = listOf(5, 10, 20, 30)

/** Persistance des réglages d'affichage (SharedPreferences local, rien d'autre). */
class ReglagesVolStore(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("suivivol_reglages", Context.MODE_PRIVATE)

    fun charger(): ReglagesVol = ReglagesVol(
        mode = when (prefs.getString("mode", ModeAffichage.DEUX.name)) {
            ModeAffichage.CARTE.name -> ModeAffichage.CARTE
            ModeAffichage.CADRANS.name -> ModeAffichage.CADRANS
            else -> ModeAffichage.DEUX
        },
        alterne = prefs.getBoolean("alterne", false),
        dureeAlternanceSec = prefs.getInt("duree_alternance", 10),
        transparenceCadrans = prefs.getInt("transparence", 85).coerceIn(0, 100),
        placements = lirePlacements(prefs.getString("placements_cadrans", null)),
        cadransReduits = prefs.getBoolean("cadrans_reduits", false),
        placementsPaysage = lirePlacements(
            prefs.getString("placements_cadrans_paysage", null),
            PLACEMENTS_PAYSAGE,
        ),
    )

    fun enregistrer(reglages: ReglagesVol) {
        prefs.edit()
            .putString("mode", reglages.mode.name)
            .putBoolean("alterne", reglages.alterne)
            .putInt("duree_alternance", reglages.dureeAlternanceSec)
            .putInt("transparence", reglages.transparenceCadrans)
            .putString("placements_cadrans", ecrirePlacements(reglages.placements))
            .putBoolean("cadrans_reduits", reglages.cadransReduits)
            .putString(
                "placements_cadrans_paysage",
                ecrirePlacements(reglages.placementsPaysage),
            )
            .apply()
    }

    /**
     * Relit les placements enregistrés. Toute valeur illisible ou incomplète
     * retombe sur la disposition par défaut : une préférence corrompue ne doit
     * jamais empêcher l'écran de vol de s'afficher.
     */
    private fun lirePlacements(
        brut: String?,
        defaut: Map<String, PlacementCadran> = PLACEMENTS_DEFAUT,
    ): Map<String, PlacementCadran> {
        if (brut.isNullOrBlank()) return defaut
        return try {
            val tableau = JSONArray(brut)
            val lus = mutableMapOf<String, PlacementCadran>()
            for (i in 0 until tableau.length()) {
                val objet = tableau.optJSONObject(i) ?: continue
                val id = objet.optString("id", "")
                if (id !in Cadrans.TOUS) continue
                lus[id] = PlacementCadran(
                    cx = objet.optDouble("cx", 0.5).toFloat(),
                    cy = objet.optDouble("cy", 0.5).toFloat(),
                    taille = objet.optDouble("taille", 0.42).toFloat(),
                ).borner()
            }
            if (lus.keys.containsAll(Cadrans.TOUS)) lus else defaut
        } catch (_: Throwable) {
            defaut
        }
    }

    private fun ecrirePlacements(placements: Map<String, PlacementCadran>): String {
        val tableau = JSONArray()
        Cadrans.TOUS.forEach { id ->
            val p = placements[id] ?: PLACEMENTS_DEFAUT.getValue(id)
            tableau.put(
                JSONObject()
                    .put("id", id)
                    .put("cx", p.cx.toDouble())
                    .put("cy", p.cy.toDouble())
                    .put("taille", p.taille.toDouble()),
            )
        }
        return tableau.toString()
    }
}
