package com.trucdecomptable.suivivol.data

import android.content.Context

/**
 * Six dernières destinations choisies à la main.
 *
 * Sert à proposer, dès l'ouverture du sélecteur, les aéroports que l'on prend
 * réellement : sans cela il fallait retaper « San Diego » ou son code à chaque
 * vol, alors que c'est la même ligne une fois sur deux.
 */
object AeroportsRecents {

    private const val FICHIER = "suivivol_recents"
    private const val CLE = "codes"
    private const val MAX = 6

    fun lire(context: Context): List<String> {
        val brut = prefs(context).getString(CLE, null) ?: return emptyList()
        return brut.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    }

    /** Ajoute [code] en tête, sans doublon et sans dépasser [MAX]. */
    fun ajouter(context: Context, code: String) {
        val propre = code.trim()
        if (propre.isEmpty()) return
        val liste = (listOf(propre) + lire(context).filterNot { it.equals(propre, ignoreCase = true) })
            .take(MAX)
        prefs(context).edit().putString(CLE, liste.joinToString(",")).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(FICHIER, Context.MODE_PRIVATE)
}
