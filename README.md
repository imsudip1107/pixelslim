# PixelSlim

**Clean, private, offline image optimization for Android.**

[![License: Apache 2.0](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)
[![Release](https://img.shields.io/badge/Release-v1.0.0-0D9488.svg)](CHANGELOG.md)
[![Android API](https://img.shields.io/badge/API-24%2B-3DDC84.svg)](https://developer.android.com/about/versions)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.1.20-7F52FF.svg)](https://kotlinlang.org)

PixelSlim is an open-source Material 3 Android application (`:app`) paired with a standalone, clean-room Kotlin compression engine (`:image-compressor`). Everything runs **100% on-device** using standard Android codecs and AndroidX `ExifInterface`—no internet permission, no telemetry, no ads, and no bundled proprietary native codecs.

---

## Features

- **Single & Batch Compression** — Compress one image with instant size estimates or queue a batch with uniform presets, progress tracking, pause/resume, cancellation, and retry.
- **Format & Target-Size Control** — Export to JPEG, PNG, lossy WebP, or lossless WebP (API 30+), adjust quality, cap dimensions with aspect-ratio lock, or target an exact byte budget via a 2D binary search solver.
- **Interactive Before/After Comparison** — Inspect results with a draggable split curtain, side-by-side mode, hold-to-view-original, real byte-savings metrics, and sharing.
- **Privacy-First EXIF Metadata Editor** — Default to stripping metadata, preserve non-location tags, or edit title, artist, copyright, date, camera, and comment fields while stripping GPS coordinates.
- **Scoped Storage & Photo Picker** — Select photos through Android's zero-permission Photo Picker (`PickVisualMedia`). Compressed outputs save cleanly to `Pictures/PixelSlim/`.
- **Compression History & Search** — Browse grouped history (`Today`, `Yesterday`, `Earlier`), filter by format, search by filename, undo deletions, or clear records.
- **Adaptive Material 3 UI** — Supports Light, Dark, System theme, and Material You dynamic color (Android 12+).

---

## Modules

| Module | Package | Responsibility |
|---|---|---|
| `:app` | `dev.pixelslim` | Jetpack Compose + Material 3 UI (8 screens), MVVM, Navigation Compose, Hilt DI, scoped-storage `MediaStore` writer, and Photo Picker integration. |
| `:image-compressor` | `dev.cleancompress` | Standalone coroutine-first compression engine with `ImageDecoder`, `ImageResizer`, `ImageEncoder`, `MetadataProcessor`, `FileSizeSolver`, and atomic `SafeFileWriter`. |

---

## Privacy & Permissions

PixelSlim declares **no `INTERNET` permission** and **no broad media read permissions** (`READ_MEDIA_IMAGES` / `READ_EXTERNAL_STORAGE`).

| Permission | Scope | Why |
|---|---|---|
| `WRITE_EXTERNAL_STORAGE` | `maxSdkVersion="28"` (Android 7–9 only) | Required on legacy Android versions to save outputs into `Pictures/PixelSlim/`. Not requested on Android 10+. |

See [PRIVACY.md](PRIVACY.md) for the full privacy policy.

---

## Getting Started

### Prerequisites

- Android Studio (Koala Feature Drop or newer)
- JDK 17 (or 21)
- Android SDK 35

### Build & Run

```bash
# Clone the repository
git clone https://github.com/imsudip1107/pixelslim.git
cd pixelslim

# Run pure-JVM unit tests for both modules
./gradlew :image-compressor:testDebugUnitTest :app:testDebugUnitTest

# Build debug APK
./gradlew :app:assembleDebug

# Build R8-shrunk release APK (unsigned unless release env vars are set)
./gradlew :app:assembleRelease
```

### Signed Release Builds

Release signing credentials are never stored in this repository. Provide these environment variables locally or via GitHub Actions Secrets:

- `RELEASE_KEYSTORE_PATH` (or `RELEASE_KEYSTORE_BASE64` in CI)
- `RELEASE_KEYSTORE_PASSWORD`
- `RELEASE_KEY_ALIAS`
- `RELEASE_KEY_PASSWORD`

See [CONTRIBUTING.md](CONTRIBUTING.md) for workflow details and the [Release workflow](.github/workflows/release.yml) for automated tag builds (`git tag v1.0.0 && git push origin v1.0.0`).

---

## Using `:image-compressor` Directly

```kotlin
val compressor = ImageCompressor.create(context)

val result = compressor.compress(
    uri = selectedImageUri,
    options = CompressionOptions(
        format = OutputFormat.JPEG,
        quality = 80,
        maxWidth = 1920,
        maxHeight = 1920,
        autoOrient = true,
        exifPolicy = ExifPolicy.PRESERVE_NON_LOCATION,
    ),
)
```

Full examples live in [samples/UsageExamples.kt](samples/UsageExamples.kt).

---

## Tech Stack

- **Kotlin** `2.1.20` with Compose Compiler plugin
- **Jetpack Compose BOM** `2025.04.01` & **Material 3**
- **Navigation Compose** `2.8.9` & **Lifecycle** `2.8.7`
- **Hilt** `2.56.2` (KSP `2.1.20-1.0.32`)
- **Kotlin Coroutines** `1.10.2`
- **AndroidX ExifInterface** `1.4.2`
- **Min / Compile / Target SDK:** `24` / `35` / `35` (`:image-compressor` supports `minSdk 23`)

---

## Documentation

- [CHANGELOG.md](CHANGELOG.md) — Release history
- [PRIVACY.md](PRIVACY.md) — Offline processing and permission details
- [SECURITY.md](SECURITY.md) — Vulnerability reporting policy
- [CONTRIBUTING.md](CONTRIBUTING.md) — Setup, testing, and PR guidelines

---

## License

Copyright 2026–2027 Sudip Garain and PixelSlim Contributors.

Licensed under the [Apache License, Version 2.0](LICENSE).
