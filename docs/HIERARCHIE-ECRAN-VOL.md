# Hiérarchie de l'écran de vol

Objectif : lire l'essentiel en une seconde, en plein soleil, dans les turbulences, sans
lâcher les commandes. Contrainte : un téléphone tenu à bout de bras, 360 à 412 dp de large.

## 1. Ce que mesure le code actuel

Mesures prises sur un écran de 393 x 851 dp, densité 2,75, avec le bandeau complet.

| Élément | Valeur constatée | Conséquence |
|---|---|---|
| Panneau de cadran | 181,5 dp de côté | plafonné par la largeur, pas par la hauteur |
| Diamètre utile du cadran | 122 dp | petit pour une aiguille et 13 étiquettes |
| Étiquettes de graduation | 10,1 dp de haut (28 px) | illisibles à 50 cm en vol |
| Trait de graduation fine | 1,4 px = 0,51 dp | disparaît au soleil, surtout sur tuile claire |
| Zone des cadrans | 575 dp de haut | deux lignes de 277 dp pour des carrés de 181 dp |
| Vide perdu | 96 dp par ligne, 192 dp au total | c'est la carte qu'on voit entre les cadrans |
| Bandeau | environ 164 dp | répète six valeurs déjà affichées |
| Bouton Arrêter | environ 64 dp | correct, à garder |

Deux causes racines :

1. `aspectRatio(1f)` dans une `Row` avec `weight(1f)` : le panneau est carré sur la largeur,
   donc il laisse 96 dp de vide en bas de chaque ligne. Les quatre cadrans sont serrés en haut
   de leur case, pas serrés entre eux.
2. Les échelles sont calibrées pour un liner : altitude 0 à 12 000 m, vitesse 0 à 1 000 km/h.
   À 160 m, l'aiguille est à 1,3 % de la course. À 160 km/h, à 16 %. La partie utile de la
   graduation est inutilisable, et c'est le chiffre de 15 sp sous le cadran qui fait tout le
   travail. Le cadran est alors décoratif.

Contraste mesuré : valeur 16,8:1, graduation 11,2:1, libellé 7,3:1 sur le fond opaque. La
palette est bonne. À la transparence par défaut de 85 %, le panneau descend à 80 % d'opacité,
et sur une tuile OSM claire le libellé tombe à 4,3:1. En plein soleil, avec le voile de
réflexion du verre, tout ce qui est sous 10 dp et sous 2 dp de trait disparaît.

## 2. Hiérarchie en quatre niveaux

| Niveau | Grandeur | Pourquoi | Délai de lecture |
|---|---|---|---|
| 1 | Altitude et sa tendance (variomètre) | seule information qui engage la sécurité : monte-t-on, descend-on, à quelle hauteur | 0,5 s |
| 2 | Vitesse sol | régime de vol, approche décrochage, cohérence avec le plan | 1 s |
| 3 | Distance et durée restantes | mission du passager, anticipation de l'arrivée | 2 s |
| 4 | Route au sol | repère, déjà porté par la carte | 3 s, ou jamais |

Ce qui change par rapport à l'existant :

- **L'altitude et le variomètre fusionnent en une seule zone.** Un pilote lit une altitude
  avec sa tendance, jamais l'une sans l'autre. Deux cadrans séparés obligent à deux fixations
  oculaires pour une seule décision.
- **Le cap disparaît en tant que cadran.** Il occupe la plus grande surface pour l'information
  la moins actionnable : la carte montre déjà la direction, et le GPS fournit une route au sol,
  pas un cap (l'écart atteint 10 à 20° par vent traversier). Un texte de 20 sp suffit.
- **Les quatre cadrans égaux sont abandonnés.** Quatre instruments de même taille affirment
  quatre priorités égales, ce qui est faux et ralentit le balayage.

## 3. Disposition cible

Écran de 393 x 851 dp, 803 dp utiles après les barres système.

```
+--------------------------------------------------+  32 dp
| 254° O        LFPL 42 km 18 min        [reglages]|  (route, destination)
+--------------------------------------------------+  10
|                                                  |
|  1 160 m                            +1,2 m/s     | 190 dp
|  ALTITUDE GPS                       VARIOMETRE   |
|  [ruban de tendance sur 100 m]                   |
+--------------------------------------------------+  10
|  168 km/h              |     42 km               | 150 dp
|  VITESSE SOL           |     18 min              |
|                        |     RESTANT             |
+--------------------------------------------------+  10
|                                                  |
|                    CARTE                         | 329 dp
|                                                  |
+--------------------------------------------------+  72
|                  ARRETER                         |
+--------------------------------------------------+
```

Sur 360 x 780 dp, mêmes hauteurs, la carte tombe à 290 dp. C'est encore suffisant pour
situer le trajet, et la carte n'est plus le fond des cadrans.

Zone altitude : pleine largeur, 190 dp de haut, chiffre de 64 sp, unité de 24 sp, flèche de
tendance de 32 dp avec la valeur en 28 sp. Le ruban horizontal sur 100 m (graduations tous les
10 m, repère central fixe) donne la tendance sans lecture, exactement comme une bande
d'altitude d'un PFD.

Zone vitesse : 181 x 150 dp, chiffre de 48 sp, unité de 18 sp. Si un cadran rond est conservé
pour l'identité visuelle, 150 dp de diamètre avec le chiffre à 28 sp dans le tiers inférieur,
qui est vide sur la course de 260°.

Zone navigation : 181 x 150 dp, distance en 40 sp, durée en 32 sp. La durée passe sous la
distance, en plus petit : c'est une conséquence, pas une mesure.

## 4. Tailles

| Élément | Minimum | Confortable | Justification |
|---|---|---|---|
| Chiffre priorité 1 | 40 sp | 64 sp | 40 sp = 28 dp de haut, lisible à 60 cm |
| Chiffre priorité 2 | 32 sp | 48 sp | |
| Chiffre priorité 3 | 28 sp | 40 sp | |
| Repère (route, unité) | 16 sp | 20 sp | |
| Diamètre de cadran rond | 150 dp | 180 dp | en dessous, les étiquettes passent sous 16 dp |
| Étiquette de graduation | 18 dp | 22 dp | 10 dp actuellement : à doubler |
| Trait majeur | 2 dp | 3 dp | 1,1 dp actuellement |
| Trait fin | 1 dp | 1,5 dp | 0,5 dp actuellement : à supprimer si non tenable |
| Écart entre deux zones | 10 dp | 12 dp | |
| Cible tactile | 48 dp | 56 dp | bouton Arrêter à 56 dp de haut |

Règles qui comptent plus que les chiffres :

- Cinq nombres maximum à l'écran. Au-delà, le balayage dépasse la seconde.
- Une grandeur, une position fixe. Aucun élément ne doit se déplacer, se replier ou changer de
  largeur quand une valeur manque. Placeholder de largeur fixe : `---`.
- Graduations tous les 15° au maximum sur un cadran de 150 dp. Les traits de 5° actuels
  (72 traits sur 122 dp) forment une grisaille, pas une échelle.
- Chiffres tabulaires, jamais proportionnels : sinon la valeur danse à chaque mise à jour.

## 5. Échelles à recalibrer

| Cadran | Échelle actuelle | Problème | Échelle proposée |
|---|---|---|---|
| Altitude | 0 à 12 000 m | 160 m à 1,3 % de la course | 0 à 5 000 m, ou ruban adaptatif ±500 m |
| Vitesse sol | 0 à 1 000 km/h | 160 km/h à 16 % de la course | 0 à 400 km/h |
| Variomètre | -10 à +10 m/s | course de planeur, 1 m/s illisible | -5 à +5 m/s, graduations de 1 |
| Route | rose complète | correct, mais surfaces | supprimé, texte de 20 sp |

Si l'app doit couvrir aussi le liner, une échelle adaptative (trois domaines 0-400, 0-1000,
0-12000 selon la valeur) vaut mieux qu'une échelle unique qui ne sert personne.

## 6. Ce qui disparaît du bandeau

Le bandeau actuel affiche six mesures, dont quatre sont la copie exacte des cadrans, plus la
destination probable et un bouton Corriger.

| Élément du bandeau | Sort | Destination |
|---|---|---|
| Altitude | doublon | zone 1 |
| Vitesse sol | doublon | zone 2 |
| Cap | doublon | bandeau haut, 20 sp |
| Vitesse verticale | doublon | zone 1, en tendance |
| Distance restante | unique | zone 3 |
| Durée restante | unique | zone 3, sous la distance |
| « Destination probable : nom (x %) » | trop long | `LFPL 42 km` dans le bandeau haut |
| Bouton « Corriger » | trop gros | icône de 40 dp dans le bandeau haut |
| `ecran.message` | utile | superposition temporaire en haut, sans réserver de hauteur |
| Fond `surfaceVariant` et padding 12 dp | décor | supprimé |

Gain : 164 dp de hauteur, soit exactement le passage d'un cadran de 122 à 190 dp. Le bandeau
ne disparaît pas par souci d'esthétique : il consomme la surface qui rend les cadrans lisibles.

Ce qui reste en bas : le bouton Arrêter, pleine largeur, 56 dp de haut. C'est la seule sortie
et elle doit rester atteignable sans regarder. Ne pas le réduire à une icône.

## 7. Soleil et turbulences

- **Opacité des panneaux à 100 % par défaut, jamais sous 94 %.** À 80 %, le libellé tombe à
  4,3:1 sur une tuile claire. Le curseur de transparence actuel est le premier facteur
  d'illisibilité ; il doit être plafonné, ou réservé au mode carte seule.
- **Blanc pur `#FFFFFF`** pour les chiffres de priorité 1 et 2. Le `#E9EFF8` actuel est
  légèrement bleuté, donc moins lumineux, pour aucun bénéfice.
- **La couleur ne porte jamais l'information seule** : le variomètre garde une flèche, pas
  seulement du vert. Le rouge de l'aiguille est le premier à se délaver au soleil.
- **Lissage et arrondi.** L'altitude GPS saute de ±5 m, la vitesse de ±2 km/h, le vario de
  ±2 m/s. Sans filtre, le dernier chiffre clignote et l'œil ne s'accroche pas. Moyenne
  exponentielle de 3 à 5 s, arrondi à 10 m, 5 km/h, 0,5 m/s, avec hystérésis.
- **Le variomètre doit venir du baromètre** quand le téléphone en a un. Le GPS est le pire
  capteur pour une vitesse verticale, le baromètre le meilleur. À défaut, calcul sur 4 s.
- **Pas de carte derrière les cadrans en mode par défaut.** Une carte qui défile sous des
  panneaux translucides fait perdre le contraste et ajoute du mouvement dans le champ visuel.
  Le mode alterné existant est la bonne réponse : cadrans plein écran, carte par créneaux.
  En mode superposé, réduire la carte à une vignette ou l'assombrir à 60 %.
- **Icône Paramètres hors de la zone de lecture.** Elle est actuellement à 4 dp du bord, sur
  la lunette du cadran en haut à droite : c'est un piège à mauvaise frappe en turbulence.
  La descendre dans le bandeau haut, à 48 dp de cible.
- **Aucun défilement, aucun geste, aucun menu en vol.** Tout ce qui demande de viser est
  interdit pendant le pilotage.

## 8. Ce qu'il ne faut pas ajouter

- Un quatrième cadran, même petit : quatre instruments égaux annulent la hiérarchie.
- L'heure d'arrivée estimée en gros : c'est une troisième dérivée, utile en préparation,
  pas en vol.
- Un pourcentage de progression : la distance restante le dit mieux.
- Une mini-carte dans un cadran : double la charge visuelle pour une information déjà présente.
