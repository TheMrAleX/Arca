# Repository Guidelines

## Project Structure & Module Organization

Arca is a single-module Android app. Kotlin lives in `app/src/main/java/com/themralex/arca/`: `data/` handles the library and persistence, `player/` handles playback, and `ui/` contains Jetpack Compose screens and components. Resources are in `app/src/main/res/`; tests mirror source packages under `app/src/test/java/`. Keep Room schema exports in `app/schemas/`. `design/` holds UI specifications and mockups. See `COMPILAR.md` for full setup instructions.

## Build, Test, and Development Commands

Run commands from the repository root with an Android SDK available:

- `./gradlew assembleDebug` builds a debug APK in `app/build/outputs/apk/debug/`.
- `./gradlew testDebugUnitTest` runs local JUnit tests and writes a report to `app/build/reports/tests/testDebugUnitTest/`.
- `./gradlew lintDebug` runs Android Lint for the debug variant.
- `scripts/run.sh` builds, installs, opens, and streams logs from a connected Android device; `scripts/run.sh release` does the same for release.
- `./gradlew assembleRelease` builds a release APK; add `-PsplitPerAbi` for separate architecture APKs.

## Coding Style & Naming Conventions

Use four-space indentation in Kotlin and Kotlin Gradle scripts. Follow the existing Kotlin style: `PascalCase` for classes, objects, and Compose functions; `camelCase` for functions and properties; descriptive names for tests. Keep UI code in `ui/` and platform-independent parsing logic in `data/parse/` where practical. Add dependencies through `gradle/libs.versions.toml`. No ktlint, Detekt, or other Kotlin formatter is configured; match surrounding code and run Android Lint.

## Testing Guidelines

Tests use JUnit 4 (`@Test`) and live in `app/src/test/java/`, with files named `*Test.kt`. Add focused cases for parsing, metadata, playback choices, and other pure logic affected by a change. Run `./gradlew testDebugUnitTest` before proposing a change. No coverage threshold is configured.

## Commit & Pull Request Guidelines

Recent commits use short, descriptive Spanish subjects in sentence case, such as `La app se llama Arca`; follow that pattern and keep each commit focused. For pull requests, summarize the behavior changed, list the checks run, link a relevant issue when one exists, and include screenshots or a short recording for visible UI changes.

## Security & Configuration

Keep `local.properties` (including `tmdb.key`), `keystore.properties`, and signing keys out of Git; they are ignored. Never put API keys or passwords in source, tests, screenshots, or pull request text.

## Connected Device Testing

Use `adb` for installation, logs, and technical diagnostics on the connected Pixel. Do not capture device screenshots unless the owner explicitly asks. Preserve app data: never uninstall the package, clear storage, or replace its signing key without explicit authorization.

## Working Without a Local SDK

The project can be edited from Termux without an Android SDK. `.github/workflows/build.yml` runs the unit tests on every push to `main`; check the run before building on top of a change.
