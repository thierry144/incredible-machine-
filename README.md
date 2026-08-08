# Incredible Machine (clone Android)

Un clone du classique **The Incredible Machine** : un jeu de puzzle physique à la
« machine de Rube Goldberg ». Chaque niveau te donne un objet de départ (une
boule, un ballon…), un objectif (un seau ou une cible) et une **caisse de
pièces**. À toi d'assembler rampes, trampolines, bascules, tapis roulants et
ventilateurs pour amener l'objet jusqu'au but, puis d'appuyer sur **JOUER** pour
lancer la simulation.

100 % natif Android (Kotlin), **sans aucune dépendance de moteur externe** : la
physique 2D (gravité, collisions cercle/segment, bascules pivotantes, tapis,
champs de force) est écrite à la main dans `engine/`.

## Comment jouer

- **Glisse** une pièce depuis la barre du bas vers le terrain pour la placer.
- **Glisse** une pièce déjà posée pour la déplacer ; ramène-la vers la barre du
  bas pour la retirer (et récupérer son compteur).
- **Tape** (sans glisser) une pièce orientable (rampe, planche, trampoline) pour
  la faire pivoter de 15°.
- **JOUER ▶** lance la physique. **STOP ■** / **Reset** reviennent à l'édition en
  conservant ta construction. **◀ / ▶** changent de niveau.
- Amène l'objet dans le seau vert (ou à travers la cible) pour gagner.

## Les 5 niveaux

| # | Thème | Idée |
|---|-------|------|
| 1 | Premiers pas | Une pente de rampes jusqu'au seau |
| 2 | Rebond | Un trampoline pour franchir un mur |
| 3 | Longue descente | Une longue pente jusqu'au fond |
| 4 | Tapis roulant | Des tapis qui transportent la boule |
| 5 | Envol | Des ventilateurs qui guident un ballon montant vers une cible |

Chaque niveau a été **vérifié comme résoluble** par simulation automatique du
moteur physique (voir « Validation » plus bas).

## Compiler / installer

Prérequis : le **SDK Android** (API 34) et un JDK 17+.

```bash
# Debug APK
./gradlew assembleDebug
# → app/build/outputs/apk/debug/app-debug.apk

# Installer sur un appareil/émulateur branché
./gradlew installDebug
```

Ouvre le dossier dans **Android Studio** (Giraffe+) pour builder et lancer
directement. Le jeu se joue en **paysage**.

- `minSdk` 21 (Android 5.0) · `targetSdk`/`compileSdk` 34
- Android Gradle Plugin 8.5.2 · Kotlin 2.0.0 · Gradle 8.7

## Architecture

```
app/src/main/java/com/incrediblemachine/
├── MainActivity.kt        Activité plein écran paysage, monte la GameView
├── GameView.kt            SurfaceView : rendu Canvas, entrées, éditeur, HUD
├── GameThread.kt          Boucle de jeu à pas de temps fixe (~60 fps)
├── engine/                Moteur physique 2D maison (aucune dépendance)
│   ├── Vec2.kt            Vecteur 2D immuable
│   ├── Bodies.kt          Ball, Segment, Peg, Seesaw, FanField, Goal
│   └── PhysicsWorld.kt    Intégration + résolution de collisions par impulsions
└── model/                 Contenu du jeu (données pures, testables hors Android)
    ├── PartType.kt        Types de pièces + géométrie
    ├── Part.kt            Instance posée → compilée en corps physiques
    ├── Level.kt           Un puzzle + construction du monde
    └── LevelBank.kt       Les 5 niveaux
```

Tout le jeu vit dans un **espace de conception fixe 1280×720** ; `GameView` le
met à l'échelle de l'écran (letterbox) pour rester indépendant de la résolution.

### Le moteur physique

- Intégrateur d'Euler semi-implicite, **8 sous-pas** par frame pour la stabilité.
- Collisions **cercle vs segment**, **cercle vs cercle**, **cercle vs plot**.
- **Bascule** : planche rigide en rotation libre autour d'un pivot ; le poids
  d'une bille crée un couple de réaction qui la fait basculer (couplage par
  impulsions bille↔planche).
- **Tapis roulant** : segment avec vitesse de surface tangentielle.
- **Trampoline** : segment à restitution > 1.
- **Ventilateur** : région rectangulaire appliquant une force constante.
- **Ballon** : bille à gravité négative (il monte).

## Validation

Comme `engine/` et `model/` ne dépendent pas d'Android, ils se compilent et
s'exécutent sur la JVM. Un banc d'essai a cherché, pour chaque niveau, un
agencement de pièces qui résout le puzzle — les 5 niveaux ont une solution
confirmée, ce qui valide à la fois la jouabilité et le réalisme du moteur.

## Note

Projet hommage, inspiré de *The Incredible Machine* (Dynamix/Sierra, 1993).
Code, art et niveaux sont originaux.
