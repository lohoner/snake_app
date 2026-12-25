# Snake App – Plan & Context

Android Snake game (Kotlin, no external libraries). Repo: https://github.com/lohoner/snake_app (currently private).

## 1. Goals
- Simple Snake game for Android phones, installable by sideloading an APK.
- Built without a local Android toolchain: APKs come from GitHub Actions (user is often on cellular data).

## 2. Tech stack & structure
- Kotlin, Gradle (Kotlin DSL), AGP 8.5.2, Kotlin 1.9.24, Java 17, compileSdk/targetSdk 34, minSdk 24.
- Plain `Activity` + custom `View` (canvas drawing), no AndroidX UI libraries.
- Package `com.example.snake`:
  - `MainActivity` – menu, built programmatically (no XML layouts).
  - `GameActivity` – hosts `SnakeView`; pauses the game in `onPause`.
  - `SnakeView` – game loop, rules, input, rendering, animations.
  - `Settings` – SharedPreferences wrapper: options and high scores.
- Portrait only, fullscreen theme.
- No Gradle wrapper is committed (none could be generated locally); CI uses `gradle-version: 8.7`. Android Studio creates one on sync.

## 3. Game design decisions
**Board:** 20 columns fixed; rows derived from screen height (minus header, minus D-pad area when enabled). Square cells.

**Controls**
- Swipe anywhere (threshold 40 px); direction changes are relative to the current heading, so 180° reversals are ignored.
- Optional on-screen D-pad (off by default).
- Header has a pause button. Pause/game-over screens show "Menu". Tap elsewhere to resume/restart.
- Leaving the app auto-pauses.

**Rules**
- Walls on (default): hitting a wall ends the game. Walls off: the snake wraps around.
- Hitting own body or an obstacle ends the game. The tail cell is free when not growing.
- Optional obstacles: about `cols*rows/60` rocks, never within one row of the snake's start row.
- Regular egg: +1 point, snake grows by 1.
- Bonus egg: spawns after every 5th regular egg, lasts 60 ticks, +3 points and grows by 1. Ring counts down; flashes in the last ~20 ticks.

**Speed**
- Level 1–5 (default 3): base tick = 200 − (level − 1) × 35 ms → 200/165/130/95/60 ms.
- "Speed up as you eat" (default on): −4 ms per regular egg eaten, floor 50 ms.

**High scores**
- Top 10 per combination of (walls, obstacles, speed level). The menu button shows the list for the currently selected settings; "Clear all" wipes everything.
- Only scores > 0 are stored. "New high score!" shown on the game-over screen.
- Storage format in SharedPreferences: `points|walls|speed|obstacles;…` (older 3-field entries still parse).
- Speed ramp, feedback and D-pad do not affect the list key.

**Options (all in menu, persisted):** walls, obstacles, speed ramp, sound & vibration, D-pad, speed level, theme (Classic / Ocean / Sunset).

**Feedback:** `ToneGenerator` beep on eating / death tone, 25–300 ms vibration (needs `VIBRATE` permission; uses the deprecated `Vibrator` API for minSdk 24 compatibility).

## 4. Visuals & animation
- Logic runs on a `postDelayed` ticker; rendering runs every frame (`postInvalidateOnAnimation`) and interpolates segment positions between ticks for smooth movement (wrap-around moves snap instead of interpolating).
- Snake: tapered tail, alternating body shades with scale spots, eyes following heading, flicking forked tongue, open mouth when an egg is directly ahead.
- Eating: egg bulge travels down the body, shell particles, floating "+1"/"+3".
- Eggs: speckled, wobbling, pop-in scale animation; bonus egg is gold with glow and countdown ring.
- Death: screen shake, red flash, X eyes.
- Board: checkered grass, rocks as rounded grey tiles; colours come from the selected theme.

## 5. Build, CI & release
- `.github/workflows/build-apk.yml`: runs on push and manual dispatch; builds a debug APK and uploads artifact `snake-debug-apk`.
- Signed release: if secrets `KEYSTORE_B64` and `KEYSTORE_PASSWORD` exist, also builds and uploads `snake-release-apk`. Key alias is `snake`; key password equals the store password. `app/build.gradle.kts` only configures signing when `KEYSTORE_PATH` is set.
- Keystore was generated locally at `/root/snake-release.jks` (password in `/root/snake-release.pw`), never committed.
- Install: download artifact zip from the Actions run page, unzip, allow "Install unknown apps".

## 6. Status
Done: core game, menu, settings, high scores, walls toggle, speed levels and ramp, pause, bonus egg, obstacles, sound/vibration, themes, D-pad, animations, CI debug builds, per-setting high scores, optional signed release build wiring.

## 7. Open points
- **Release secrets:** `KEYSTORE_B64` and `KEYSTORE_PASSWORD` must be added by the user in repo settings. The tooling token gets 403 on secrets and can't verify them. Until then no release APK is produced.
- **Key exposure:** the keystore's base64 was printed in the assistant conversation. Rotate the key if that transcript is shared or the key is used for anything important.
- **Visibility/licence:** repo is private; user asked about making it public. Nothing sensitive is tracked. A licence (e.g. MIT) is not added yet.
- **Push-triggered runs** show `action_required` (need manual approval) in this repo; manual dispatch runs work. Cause not investigated.
- **Untested on device:** all changes were only verified by a successful CI compile; gameplay, animation performance and layout on real devices have not been tried. No unit or instrumentation tests exist.
- Tuning questions to confirm once played: tick speeds, ramp rate (4 ms/egg), bonus frequency/duration, obstacle density, animation strength, tap-target sizes.
- CI warnings: Node 20 deprecation on actions; `actions/setup-java@v4` → v5 migration.

## 8. Backlog / ideas
- App icon (currently default); menu design polish.
- Separate settings screen if options keep growing.
- Level/obstacle presets or mazes; multiple food types; power-ups.
- Online or shareable high scores; achievements.
- Landscape support, tablet layouts, adjustable board size.
- Commit a Gradle wrapper for local builds; replace the deprecated Vibrator call with `VibrationEffect`/`VibratorManager` on newer API levels.
- Release channel: GitHub Releases or Play Store (needs a signed AAB and a non-`com.example` application id).
