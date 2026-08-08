# Contraption Lab

Un clone Android, dans l'esprit du grand classique **The Incredible Machine** : construis
une machine de Rube Goldberg en posant des engins (planches, tapis roulants, trampolines,
ventilateurs, ballons, bascules…) pour amener une balle jusqu'à l'objectif, puis appuie sur
**▶ Lancer** et regarde la physique faire le reste.

<p align="center"><em>Construis · Lance · Résous</em></p>

## Le jeu

- **Mode Construction** : glisse les pièces depuis le bandeau du bas vers le plateau,
  déplace-les, fais-les pivoter (**⟳**) ou retire-les (**🗑**).
- **Mode Simulation** : **▶ Lancer** démarre le moteur physique. **↺ Réinitialiser**
  remet les pièces à leur place pour réessayer.
- **6 niveaux** de difficulté croissante, chacun introduisant un nouvel engin.
- Navigation entre niveaux avec **◀ / ▶** en haut.

### Les engins

| Engin | Effet |
|-------|-------|
| Planche / Longue planche | Rampe statique orientable pour guider et rediriger |
| Trampoline | Renvoie les balles vers le haut (rebond amplifié) |
| Tapis roulant | Transporte les balles le long de sa surface (le sens suit son orientation) |
| Ventilateur | Souffle un vent qui pousse les balles légères (oriente-le par pas de 90°) |
| Bascule | Levier qui pivote sous le poids ; sert de passerelle mobile |
| Boule / Ballon / Baudruche | Boule lourde, ballon rebondissant, baudruche qui s'envole |

## Architecture

Le code est séparé en trois couches, dont deux **sans aucune dépendance Android** (donc
testables sur la JVM) :

```
app/src/main/java/com/contraption/machine/
├── engine/          # Moteur physique 2D maison (Kotlin pur)
│   ├── Vec2.kt      # vecteur/rectangle
│   ├── Bodies.kt    # Ball, Segment, Seesaw, FanField, Goal
│   └── World.kt     # intégration semi-implicite + résolution des collisions
├── game/            # Domaine du jeu (Kotlin pur)
│   ├── Part.kt      # modèle d'une pièce posée
│   ├── PartSpec.kt  # dimensions, constantes physiques, couleurs
│   ├── Levels.kt    # définition des 6 niveaux
│   └── Simulation.kt# pont Pièces → World + détection de victoire
└── ui/              # Couche Android
    ├── GameView.kt  # SurfaceView : rendu, boucle 60 fps, gestes tactiles
    └── MainActivity.kt
```

Le moteur gère : gravité, collisions balle/segment (traité comme une capsule),
balle/balle, surfaces mobiles (tapis, bascule), champs de vent, flottabilité
(baudruche) et une zone-objectif à atteindre.

## Compiler et lancer

Le SDK Android est requis (non inclus). Le plus simple :

1. Ouvre le dossier dans **Android Studio** (Giraffe ou plus récent). La synchronisation
   Gradle télécharge les dépendances automatiquement.
2. Branche un appareil ou lance un émulateur, puis **Run ▶**.

En ligne de commande (avec un SDK Android installé et `local.properties` pointant sur
`sdk.dir`, ou la variable `ANDROID_HOME` définie) :

```bash
./gradlew assembleDebug        # génère app/build/outputs/apk/debug/app-debug.apk
./gradlew installDebug         # installe sur l'appareil connecté
```

- **Kotlin** 1.9.24 · **AGP** 8.5.2 · **Gradle** 8.9
- `minSdk 26` · `targetSdk 34` · orientation paysage

## Tester le moteur physique

Le moteur et le domaine étant en Kotlin pur, ils se testent hors Android. Le dépôt a été
validé avec un banc d'essai JVM couvrant : chargement des 6 niveaux sans instabilité,
détection de victoire, transport par tapis roulant, montée de la baudruche, poussée du
ventilateur et bascule du levier.

## Ajouter un niveau

Ajoute une entrée dans `Levels.kt` : des `fixedParts` (murs, balle de départ marquée
`target = true`, et un `GOAL`) plus une `palette` (les pièces disponibles avec leur
quantité). Les coordonnées sont en unités monde (1600 × 900, `y` vers le bas).

---

*Hommage au genre « physics puzzle / Rube Goldberg » popularisé par The Incredible Machine
(Sierra/Dynamix, 1993). Ce projet est une réécriture originale et indépendante.*
