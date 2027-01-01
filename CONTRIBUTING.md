# Contributing to PixelSlim

Thanks for helping improve PixelSlim! By contributing, you agree that your contributions will be licensed under the [Apache License 2.0](LICENSE).

## Project Structure

- **`:app` (`dev.pixelslim`)** — Material 3 Jetpack Compose Android app (MVVM, Hilt DI, Navigation Compose, scoped storage, Photo Picker).
- **`:image-compressor` (`dev.cleancompress`)** — Standalone, UI-free Kotlin compression engine with pure-JVM unit tests.

Keep `:image-compressor` free of UI dependencies, proprietary SDKs, and native `.so` codecs so it stays lightweight and easy to reuse.

## Local Setup

1. Install Android Studio (Koala Feature Drop or newer), JDK 17 (or 21), and Android SDK 35.
2. Fork and clone the repository:
   ```bash
   git clone https://github.com/<your-username>/pixelslim.git
   cd pixelslim
   ```
3. Run tests and verify builds:
   ```bash
   ./gradlew :image-compressor:testDebugUnitTest :app:testDebugUnitTest
   ./gradlew :app:assembleDebug
   ./gradlew :app:assembleRelease
   ```

## Coding Guidelines

- Follow standard Kotlin style (`kotlin.code.style=official`).
- Use Material 3 components and theme tokens (`MaterialTheme.colorScheme`) in Compose UI.
- Preserve accessibility: meaningful `contentDescription` on icons/images and at least `48.dp` touch targets.
- Do not add `INTERNET` or broad media read permissions (`READ_MEDIA_IMAGES`, `READ_EXTERNAL_STORAGE`); use Android's Photo Picker and scoped storage.
- Never commit keystores, passwords, `.env` files, or API keys.

## Pull Requests

1. Create a focused branch from `main` (for example: `fix/exif-orientation` or `feat/batch-preset-summary`).
2. Add or update JVM unit tests for behavioral changes in `:image-compressor` or `:app`.
3. Confirm unit tests, debug build, and R8 release build pass locally (and CI checks stay green).
4. Open a pull request describing *what* changed, *why*, and screenshots for UI changes.

## Release Process (Maintainers)

1. Update `versionCode`, `versionName` in `app/build.gradle.kts`, and add a matching section to `CHANGELOG.md`.
2. Ensure these GitHub Actions Secrets are configured if publishing signed APKs:
   - `RELEASE_KEYSTORE_BASE64`
   - `RELEASE_KEYSTORE_PASSWORD`
   - `RELEASE_KEY_ALIAS`
   - `RELEASE_KEY_PASSWORD`
3. Tag and push the release:
   ```bash
   git tag v1.0.0
   git push origin v1.0.0
   ```
   The `.github/workflows/release.yml` workflow verifies unit tests, builds the release APK, generates a SHA-256 checksum, and creates a GitHub Release.
