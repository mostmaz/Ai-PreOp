# Red Alert Basic — Android test game

A **very basic** Command & Conquer: Red Alert–style battle game for Android,
built as a native Kotlin project. It exists as a small, self-contained test —
it is unrelated to the medical app in the repository root.

## The idea

A one-lane tug-of-war. You command the **blue army** on the left; the AI
commands the **red army** on the right. Deploy soldiers and vehicles, they
march toward the enemy, shoot whatever is in range, and try to destroy the
enemy base. First base to fall loses.

## The army — power points & armor

Every unit is defined by its **power points** (attack) and **armor**
(damage reduction). Damage per hit = `max(1, attackerPower − targetArmor)`,
so armor makes tanks shrug off rifle fire but rockets and heavy tanks still
punch through.

| Unit   | Type     | Cost | Power | Armor | HP  | Notes                         |
|--------|----------|-----:|------:|------:|----:|-------------------------------|
| Rifle  | Infantry |   50 |     8 |     2 |  40 | cheap, fast, weak             |
| Rocket | Infantry |   80 |    16 |     3 |  35 | long range, cracks armor      |
| L.Tank | Vehicle  |  150 |    26 |    10 | 120 | solid all-rounder             |
| H.Tank | Vehicle  |  300 |    46 |    20 | 250 | slow, tough, heavy hitter     |

Bases have 500 HP and 5 armor. Credits build up automatically over time —
spend them on the deploy bar at the bottom.

All of these numbers live in one place: `Units` in
[`GameEntities.kt`](app/src/main/java/com/example/redalert/GameEntities.kt).
Tweak them and re-run to rebalance the game.

## How it's built

- `MainActivity.kt` — hosts the game, landscape, full screen.
- `GameView.kt` — the whole game: `SurfaceView` with Canvas rendering, the
  combat/movement simulation, the enemy AI, and touch input.
- `GameThread.kt` — the ~60 fps game loop.
- `GameEntities.kt` — unit stats (`Units`, `UnitType`, `GameUnit`).

No third-party dependencies — just the Kotlin standard library and the
Android framework, so the build is as small as possible.

## Build & run

1. Open the `android-game/` folder in **Android Studio** (Giraffe or newer).
   It will download the Gradle wrapper and Android SDK bits automatically.
2. Pick a device/emulator and press **Run**.

Command line (needs the Android SDK + a `local.properties` with `sdk.dir`):

```bash
cd android-game
gradle wrapper          # first time only, generates ./gradlew
./gradlew assembleDebug  # produces app/build/outputs/apk/debug/app-debug.apk
```

> Note: the binary `gradlew`/`gradle-wrapper.jar` are not committed. Android
> Studio provides them, or run `gradle wrapper` once to generate them.

## Play in a browser (no Android needed)

The exact same game — same army, power points, and armor — is ported to an
HTML5 canvas in [`web/index.html`](web/index.html). Just open that file in any
browser (desktop or mobile) and play. It works with mouse or touch.

```bash
# or serve it locally:
cd android-game/web && python3 -m http.server 8080   # then open http://localhost:8080
```

`web/screenshot-battle.png` shows it running in Chromium.

## Controls

- **Tap a unit card** on the bottom bar to deploy it (if you have the credits).
- **Tap anywhere** on the Victory/Defeat screen to play again.
