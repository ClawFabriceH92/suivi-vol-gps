# Interaction des cadrans superposés à la carte

Conception de l'édition de la disposition (déplacement, redimensionnement) des
quatre cadrans de l'écran de vol, par-dessus la `MapView` osmdroid.

## 1. Principe directeur : un mode explicite, aucune arbitration temporelle

Le conflit vient d'une seule question : un glissement qui commence sur un cadran
doit-il déplacer le cadran ou la carte ? Toute réponse fondée sur la durée
(appui long), le nombre de doigts ou la vitesse est mauvaise ici :

- un appui long sur un cadran consomme le `down` et retarde de 500 ms le début
  du déplacement de la carte ; comme les cadrans couvrent la majeure partie de
  l'écran, la carte semblerait bloquée une demi-seconde sur presque chaque pan ;
- le pincement est déjà pris par osmdroid (`setMultiTouchControls(true)`) et
  exige deux mains, ce qui contredit l'usage à une main ;
- un glissement à deux doigts pour déplacer, un à un doigt pour la carte, est
  indétectable de façon fiable en vol (turbulences, gants).

Donc : **deux modes exclusifs**, choisis par un bouton, jamais par le geste.

| | Mode vol (défaut) | Mode édition |
|---|---|---|
| Cadran | aucun `pointerInput` : le toucher traverse jusqu'à la carte | glissement sur le corps = déplacer ; glissement sur la poignée = redimensionner |
| Fond de carte hors cadrans | carte : pan, pincement, double tap | un voile consomme tous les événements : carte figée |
| Bouton d'entrée | « Modifier les cadrans » visible | remplacé par « Terminé » / « Réinitialiser » |

Conséquence importante et volontaire : en mode vol, **les cadrans ne sont pas
des cibles tactiles**. Un pan ou un pincement commencé sur un cadran pilote la
carte, sans zone morte. Il ne faut donc jamais leur ajouter `.clickable`, ni un
`Surface(onClick = ...)`, ni un `pointerInput` conditionné par un booléen
(`Modifier.then(if (edition) ... else Modifier)` et non un `if` interne).

## 2. Entrée et sortie du mode édition

- Entrée : bouton icône 48 dp, placé en bas à gauche de la zone carte (accès
  pouce), visible seulement si `montrerCadrans`. En mode `CARTE` seule, il est
  masqué (il n'y a rien à déplacer).
- Sortie : bouton « Terminé » du bandeau d'édition. Pas de sortie automatique
  par timeout : un réglage interrompu en plein vol serait plus pénible qu'un
  mode oublié, et le mode est visuellement évident (contours, poignées,
  bandeau).
- Sortie forcée : si `montrerCadrans` devient faux (alternance, passage en mode
  carte depuis le paramétrage), `LaunchedEffect(montrerCadrans)` remet
  `edition = false`, sinon on garderait un voile invisible bloquant la carte.
- Pendant l'édition, les valeurs continuent de se mettre à jour (c'est un vol),
  mais les panneaux sont remontés à 88 % d'opacité au minimum, même si le
  réglage de transparence est à 0, sinon on manipule des cadres invisibles.

## 3. Disposition : modèle et persistance

Coordonnées **relatives au conteneur**, pas en dp, pour rester justes d'un
téléphone à l'autre et après un changement de taille de fenêtre.

```kotlin
enum class CadranId { CAP, VARIO, VITESSE, ALTITUDE }

/**
 * cx, cy : centre du cadran en fraction du conteneur (0..1).
 * taille : côté du carré en fraction de min(largeur, hauteur).
 * L'ordre de la liste fait le z-order : le dernier est au-dessus.
 */
data class PlacementCadran(
    val id: CadranId,
    val cx: Float,
    val cy: Float,
    val taille: Float,
)
```

Valeurs par défaut, calculées au premier lancement à partir de la taille réelle
du conteneur, puis converties en fractions :

- marge écran 8 dp, gouttière 8 dp ;
- côté = `min(156.dp, (largeur - 24.dp) / 2)` ;
- centres à `8 + côté/2` et `largeur - 8 - côté/2`, même chose en vertical.

Au chargement : borner `cx` et `cy` dans `0..1`, `taille` dans
`120/min(largeur, hauteur)` et `260/min(largeur, hauteur)`, puis reborner la
position pour que le cadran reste entièrement visible. Ignorer un JSON
illisible et retomber sur les défauts plutôt que de planter.

Persistance dans `ReglagesVolStore`, clé `placements_cadrans`, JSON versionné :

```json
{"v":1,"cadrans":[{"id":"CAP","cx":0.27,"cy":0.20,"t":0.43}]}
```

Écriture **uniquement au relâchement** du doigt, pas à chaque frame. Ajouter à
`VolViewModel` :

```kotlin
fun setPlacement(p: PlacementCadran) = majReglages { r ->
    r.copy(placements = r.placements.map { if (it.id == p.id) p else it })
}
fun reinitialiserPlacements() = majReglages { it.copy(placements = emptyList()) }
```

`EcranSuiviVol` reçoit `onPlacement` et `onReinitialiser` en paramètres, câblés
dans `MainActivity` sur le ViewModel.

## 4. Structure Compose

`TableauDeBord` passe d'une `Column` de deux `Row` à un `BoxWithConstraints`
qui place chaque cadran librement. `PanneauCadran` et les quatre cadrans
restent inchangés ; seul leur conteneur change.

```kotlin
@Composable
fun TableauDeBord(
    dernier: PointVol?,
    placements: List<PlacementCadran>,
    edition: Boolean,
    onPlacement: (PlacementCadran) -> Unit,
    onAvantPlan: (CadranId) -> Unit,
    opacitePanneaux: Int,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        placements.forEach { p ->
            key(p.id) {
                CadranDeplacable(p, maxWidth, maxHeight, edition, onPlacement, onAvantPlan) { cote ->
                    PanneauCadran(Modifier.fillMaxSize(), opaciteEffective(edition, opacitePanneaux)) {
                        when (p.id) {
                            CadranId.CAP -> CadranCap(dernier?.capDeg, Modifier.fillMaxSize())
                            // VARIO, VITESSE, ALTITUDE : mêmes appels à
                            // CadranInstrument que dans la version actuelle.
                            else -> Unit
                        }
                    }
                }
            }
        }
    }
}
```

Le cadran lui-même est un carré : pas de `aspectRatio` utile, la taille est
imposée par le parent. Le contenu doit donc accepter une taille imposée et
recalculer son rayon à partir de `size.minDimension`, ce que fait déjà le
`Canvas`.

## 5. Le geste : un seul arbitre par cadran

Deux `pointerInput` imbriqués (corps et poignée) se disputent les événements et
obligent à gérer la consommation du parent. On les évite : **un seul
`awaitEachGesture` par cadran décide au `down`** si le doigt est sur la
poignée, puis ne change plus d'avis.

```kotlin
private val TAILLE_MIN = 120.dp
private val TAILLE_MAX = 260.dp
private val CIBLE_POIGNEE = 44.dp

@Composable
private fun CadranDeplacable(
    p: PlacementCadran,
    largeur: Dp,
    hauteur: Dp,
    edition: Boolean,
    onPlacement: (PlacementCadran) -> Unit,
    onAvantPlan: (CadranId) -> Unit,
    contenu: @Composable (Dp) -> Unit,
) {
    val densite = LocalDensity.current
    val largeurPx = with(densite) { largeur.toPx() }
    val hauteurPx = with(densite) { hauteur.toPx() }
    val referencePx = minOf(largeurPx, hauteurPx)
    val minPx = with(densite) { TAILLE_MIN.toPx() }
    val maxPx = with(densite) { TAILLE_MAX.toPx() }
    val poigneePx = with(densite) { CIBLE_POIGNEE.toPx() }

    val coteInitial = (p.taille * referencePx).coerceIn(minPx, maxPx)
    val gaucheInitial = (p.cx * largeurPx - coteInitial / 2)
        .coerceIn(0f, largeurPx - coteInitial)
    val hautInitial = (p.cy * hauteurPx - coteInitial / 2)
        .coerceIn(0f, hauteurPx - coteInitial)

    // État de travail en pixels : les modifiers de placement le lisent sans
    // recomposer tout le cadran à chaque frame.
    var gauche by remember(p, largeurPx, hauteurPx) { mutableFloatStateOf(gaucheInitial) }
    var haut by remember(p, largeurPx, hauteurPx) { mutableFloatStateOf(hautInitial) }
    var cote by remember(p, largeurPx, hauteurPx) { mutableFloatStateOf(coteInitial) }

    Box(
        Modifier
            .offset { IntOffset(gauche.roundToInt(), haut.roundToInt()) }
            .size(with(densite) { cote.toDp() })
            .then(
                if (!edition) Modifier else Modifier.pointerInput(p.id, edition) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val surPoignee =
                            down.position.x >= size.width - poigneePx &&
                                down.position.y >= size.height - poigneePx
                        down.consume()
                        onAvantPlan(p.id)

                        // Valeurs de travail : le commit n'a lieu qu'au relâchement.
                        var g = gauche
                        var h = haut
                        var c = cote

                        drag(down.id) { changement ->
                            val d = changement.positionChange()
                            if (surPoignee) {
                                val plafond = minOf(maxPx, largeurPx - g, hauteurPx - h)
                                c = (c + (d.x + d.y) / 2f).coerceIn(minPx, plafond)
                            } else {
                                g = (g + d.x).coerceIn(0f, largeurPx - c)
                                h = (h + d.y).coerceIn(0f, hauteurPx - c)
                            }
                            gauche = g
                            haut = h
                            cote = c
                            changement.consume()
                        }

                        // Commit unique, y compris si le geste est annulé :
                        // on garde l'état sous les yeux de l'utilisateur.
                        onPlacement(
                            p.copy(
                                cx = ((g + c / 2) / largeurPx).coerceIn(0f, 1f),
                                cy = ((h + c / 2) / hauteurPx).coerceIn(0f, 1f),
                                taille = (c / referencePx).coerceIn(0f, 1f),
                            )
                        )
                    }
                }
            )
    ) {
        contenu(with(densite) { cote.toDp() })
        if (edition) PoigneeRedimensionnement(Modifier.align(Alignment.BottomEnd))
    }
}
```

Points de vigilance :

- **Ne pas mettre `p` dans la clé de `pointerInput`.** Pendant le glissement,
  `p` ne change pas (le commit est à la fin), mais une clé trop large
  recréerait le handler et annulerait le geste. `remember(p)` se réinitialise
  au commit avec exactement les mêmes valeurs, donc aucun saut visuel.
- **Pas de `detectDragGestures`** ici : il applique un slop et peut annuler si
  un parent consomme. `awaitEachGesture` + `drag` donne un suivi 1:1 immédiat,
  ce qui est le bon ressenti quand il n'y a aucune action de tap à préserver.
- **Aucun seuil de slop** en édition : le doigt est déjà dans un mode explicite,
  un déplacement de 1 px doit se voir. Le `down.consume()` empêche le voile de
  reprendre l'événement.
- **Redimensionnement ancré en haut à gauche** : le coin opposé ne bouge pas,
  c'est prévisible. On ne peut donc pas agrandir un cadran collé au bord droit
  ou bas au-delà de la place disponible ; l'utilisateur le déplace d'abord.
  C'est préférable à un cadran qui sort de l'écran.
- **Progression de la taille** : `(dx + dy) / 2`. Un geste purement horizontal
  ne fait grossir que de la moitié du delta, ce qui évite les emballements
  quand le doigt dérive ; un geste diagonal donne un suivi exact.
- **Plafond de taille** : `coerceIn(minPx, plafond)` lève une exception si le
  conteneur est plus petit que 120 dp (fenêtre réduite). Écrire
  `coerceAtLeast(minPx).coerceAtMost(maxOf(minPx, plafond))`.
- **Z-order** : `onAvantPlan(id)` réordonne la liste au `down`, pas à chaque
  frame. Le cadran saisi passe au-dessus des autres, la poignée comprise.

## 6. Le voile qui fige la carte

Dans le `Box` de `EcranSuiviVol`, entre la carte et les cadrans :

```kotlin
if (edition) {
    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent().changes.forEach { it.consume() }
                }
            }
        }
    )
}
```

Pourquoi un voile Compose plutôt que `mapView.setOnTouchListener { _, _ -> true }`
ou `setMultiTouchControls(false)` :

- `setMultiTouchControls(false)` ne coupe que le pincement, osmdroid continue
  de panoramiquer au doigt ;
- un `OnTouchListener` qui renvoie `true` fonctionne mais laisse la `MapView`
  dans un état tactile modifié qu'il faut restaurer, et ne protège pas des
  événements qui passent par la hiérarchie Compose ;
- le voile est déclaré **avant** les cadrans, donc les cadrans restent au-dessus
  dans le hit-test et reçoivent leurs gestes ; tout le reste est avalé. Un seul
  point d'arbitrage, aucun état osmdroid à sauvegarder.

Le voile ne sert qu'en édition. En mode vol, il n'existe pas, et la carte
retrouve tous ses gestes, y compris sous les cadrans.

## 7. Retour visuel

- Cadre du cadran en édition : contour 2 dp couleur d'accent, rayon 20 dp
  (même forme que le panneau), plus une ombre légère pour le détacher des
  tuiles.
- Poignée : cercle visible de 22 dp, cible tactile de 44 dp, icône
  `open_in_full` ou deux diagonales, alignée en bas à droite avec 6 dp de
  retrait. La cible de 44 dp est entièrement **dans** les bornes du cadran,
  sinon Compose ne la teste pas au-delà du parent.
- Bandeau d'édition : pilule translucide en bas de la zone carte, 8 dp de
  marge, contenant « Terminé » (bouton plein) et « Réinitialiser » (action
  discrète), plus une phrase courte « Glisse pour déplacer, tire le coin pour
  agrandir ». Placée en bas pour rester dans la portée du pouce ; elle peut
  recouvrir le bas d'un cadran, jamais la totalité (120 dp minimum).
- Haptique : un `CLOCK_TICK` au `down` sur un cadran et un tick quand une
  aimantation s'enclenche. Rien pendant le déplacement, pour ne pas saturer.
- Le voile noir à 22 % déjà présent en mode « les deux » est conservé en
  édition : il aide à voir les cadres sur les tuiles claires.

## 8. Aimantation (facultative, mais peu coûteuse)

Deux cibles suffisent, avec un seuil de 6 dp :

1. les bords du conteneur : `0` et `largeur - cote` (idem en vertical) ;
2. les bords et centres des autres cadrans : aligner `g` sur `autre.g`,
   `autre.g + autre.cote`, `autre.g + autre.cote / 2`.

Quand une cible est à moins de 6 dp, on colle la valeur et on affiche un trait
d'accent de 1 dp sur toute la hauteur (ou largeur) concernée, le temps du
geste. L'aimantation s'applique au déplacement, jamais au redimensionnement
(le côté doit rester libre). Elle se calcule dans le handler avec les valeurs
des autres cadrans passées en paramètre, pas dans un `LaunchedEffect`.

## 9. Cas limites

| Cas | Comportement attendu |
|---|---|
| Mode `CARTE` seule | bouton d'édition masqué, aucun cadran monté |
| Alternance qui masque les cadrans | `edition = false` automatiquement |
| Transparence à 0 | panneaux à 88 % en édition, retour à 0 en sortie |
| Cadran déplacé sous le bouton paramètres | le bouton reste au-dessus (déclaré après), donc toujours cliquable |
| Deux cadrans qui se chevauchent | autorisé ; le dernier touché passe devant |
| Téléphone 320 dp de large | côté minimum 120 dp, deux cadrans tiennent côte à côte |
| Geste annulé (bord, appel entrant) | l'état courant est quand même commité, rien ne revient en arrière |
| JSON corrompu ou id inconnu | placements par défaut, aucune exception |
| Rotation ou redimensionnement de fenêtre | fractions rechargées et reborbées, rien ne sort de l'écran |

## 10. Recette

1. En mode vol, un glissement démarré sur un cadran déplace la carte, pas le
   cadran. Idem pour un pincement à cheval sur deux cadrans.
2. Le bouton « Modifier » fige la carte : plus aucun pan ni zoom possible.
3. Sur un cadran, le corps déplace, la poignée redimensionne, sans jamais
   changer de fonction en cours de geste.
4. Aucun cadran ne sort de la zone carte, côté entre 120 et 260 dp.
5. Position, taille et ordre survivent à un redémarrage et à un changement de
   mode d'affichage.
6. « Terminé » rend la carte active immédiatement.
7. À transparence 0, les cadrans restent lisibles et manipulables en édition.
8. Pas de saut visuel au relâchement : le commit correspond exactement à
   l'aperçu.
9. Quatre cadrans, 60 fps sur un téléphone d'entrée de gamme pendant le
   redimensionnement (si ça accroche, quantifier la taille au pas de 2 dp).
