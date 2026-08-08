# Contraption Lab

A physics‑puzzle game for **Android**, inspired by the classic *The Incredible
Machine* (Sierra/Dynamix, 1993). You are given a half‑finished contraption and a
tray of parts; drop them into the scene, tap **Play**, and watch gravity do the
rest. Get the marble into the goal cup to solve the puzzle.

Everything — the 2D physics, the renderer, the level editor UI — is written from
scratch in Kotlin with no game‑engine dependency. The whole game runs inside a
single custom `View` driven by the `Choreographer` frame loop.

## Gameplay

- **Drag** a part from the tray at the bottom onto the board.
- **Tap** a part you placed to select it, then use the on‑screen buttons to
  **rotate** (`⟲ ⟳`) or **delete** (`✕`) it. Drag it to reposition.
- **Play ▶** runs the simulation; **Stop ■** returns to editing (your layout is
  kept, the marbles reset).
- **Clear** removes every part you placed. **Levels** opens the level picker.
- Deliver a **marble** into the green **goal cup** to win, then tap **Next Level**.

## Parts

| Part | Behaviour |
|------|-----------|
| **Marble** | Dynamic ball, obeys gravity. Usually the thing you must deliver. |
| **Plank** | Thin static bar. Rotate it to build ramps — your main tool. |
| **Wall** | Thick static block that stops everything. |
| **Peg** | Small round obstacle to deflect marbles. |
| **Trampoline** | Bar with a strong bounce. |
| **Conveyor** | Bar whose surface drags objects along it (chevrons show the direction). |
| **Seesaw** | A plank on a central axle; a marble’s weight tips it. |
| **Fan** | Blows a directional wind over a region. |
| **Balloon** | Floats upward; rises to the ceiling and works as a soft bumper. |
| **Goal** | The target cup. Land a marble here to win. |

## Physics

The engine (`game/Machine.kt`) is a small fixed‑timestep impulse solver:

- Marbles/balloons are **circles**; planks, walls, pegs, conveyors and goal
  walls are **capsules** (rounded bars), which keeps every collision a single
  circle‑vs‑segment test.
- Fixed `1/240 s` substeps with an accumulator, several solver passes per step
  for stable stacking, and a global speed clamp.
- The **seesaw** is a rod that pivots about its axle, coupled to marble impacts
  through proper torque impulses, with a mild restoring spring.
- **Conveyors** add a tangential surface velocity; **fans** apply a wind
  acceleration inside an oriented region; **balloons** get net upward buoyancy.

## Building

Requires the Android SDK (API 34). Open the project in **Android Studio** and
run it on a device or emulator, or from the command line:

```bash
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

- **Package:** `com.contraption.lab`
- **minSdk:** 24 (Android 7.0) · **targetSdk/compileSdk:** 34 · portrait only

A GitHub Actions workflow (`.github/workflows/android.yml`) builds the debug APK
on every push and uploads it as an artifact.

## Project layout

```
app/src/main/java/com/contraption/lab/
├── MainActivity.kt            # hosts the GameView, immersive fullscreen
└── game/
    ├── Vec2.kt                # 2D vector maths
    ├── Model.kt               # World dimensions, PartType, Part, Level
    ├── Machine.kt             # the physics world (bodies, collisions, step)
    ├── Levels.kt              # the built‑in puzzle set
    └── GameView.kt            # rendering, input, on‑canvas UI, frame loop
```
