# Clean Image Compressor Workspace

This repository contains two modular Android Gradle modules integrated end-to-end via Hilt DI:

1. **`:app` (`dev.pixelslim`)** — Open-source Jetpack Compose / Material 3 Android application (**PixelSlim**) with 8 screens, MVVM, Navigation Compose, Coroutines, Hilt DI, dark/light/dynamic themes, and scoped-storage saving to `Pictures/PixelSlim/`.
2. **`:image-compressor` (`dev.cleancompress`)** — Standalone, clean-room Kotlin image compression engine using standard Android platform codecs and AndroidX `ExifInterface`.

## End-to-End Integration Architecture

```mermaid
flowchart LR
    UI["Compose Screens (Editor / Batch / Select / Compare)"] --> VM["ViewModels (StateFlow&lt;ProcessingState&gt;)"]
    VM --> Repo["CompressionRepository (EngineCompressionRepository)"]
    VM --> Inspector["MediaUriInspector (Dispatchers.IO)"]
    Repo --> Mapper["CompressionMapper (Options & Errors)"]
    Repo --> Engine["ImageCompressor (:image-compressor)"]
    Engine --> Stage["Temp File (cacheDir/compression_staging)"]
    Stage --> Exif["Apply User-Edited EXIF Tags"]
    Exif --> MediaStore["MediaStoreOutputWriter (Pictures/PixelSlim)"]
    MediaStore --> Record["CompressionRecord (Real Sizes, Duration, URI)"]
```

- **DI Wiring (`AppModule.kt`):** `@Provides @Singleton ImageCompressor.create(context)` + `@Binds CompressionRepository -> EngineCompressionRepository`.
- **Processing States (`ProcessingState`):** `Idle`, `Loading`, `Processing`, `Success`, `Error`, and `Cancelled` — exposed directly from both `CompressionEditorViewModel` and `BatchCompressionViewModel` with cooperative `Job` cancellation and retry.
- **Scoped Storage & Permissions (`StoragePermissionHelper`, `MediaStoreOutputWriter`):**
  - Android 11+ Photo Picker (`PickVisualMedia` / `PickMultipleVisualMedia`) needs **no** read permission.
  - Android 10+ (API 29–35) saves to `Pictures/PixelSlim/` via `MediaStore` `IS_PENDING` with **no** write permission; pending rows are deleted on error or cancellation.
  - Android 7–9 (API 24–28) checks/requests `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion="28"`) and indexes outputs via `MediaScannerConnection`.
- **Real + Demo Inputs:** Device `content://` / `file://` URIs run `ImageCompressor.compress(uri, options)`. Built-in sample tiles render real `Bitmap`s via `SampleBitmapRenderer` and run `ImageCompressor.compress(bitmap, options)` so every flow produces real compressed files and stats.
- **Shared Dependencies:** Both modules are aligned on `kotlinx-coroutines-android:1.10.2` (for Kotlin `2.1.20`) and `androidx.exifinterface:exifinterface:1.4.2`.

---

## `:app` — PixelSlim Material 3 Compose App

### Screens (Navigation Compose)

| # | Screen | Route | Highlights |
|---|---|---|---|
| 1 | Home Dashboard | `home` | Total space saved hero card, theme quick-toggle, Compress/Batch CTAs, quick presets, recent activity |
| 2 | Image Selection | `select?mode={mode}&preset={preset}` | Single / Multiple toggle, gallery filter chips, numbered batch badges, GPS indicator, system Photo Picker launcher |
| 3 | Compression Editor | `editor/{imageId}?preset={preset}` | Live preview with inline Split Compare toggle, reactive estimated size bar, format selector, quality slider, width/height + aspect lock, EXIF policy |
| 4 | Batch Compression | `batch` | Collapsible uniform batch settings, overall progress bar, Pause/Resume/Re-run controls, per-item queue states |
| 5 | Before/After Comparison | `comparison/{recordId}` | Interactive draggable split curtain, Side-by-Side & Hold Original modes, actual stats grid, EXIF summary, Share & Re-adjust actions |
| 6 | Metadata Editor | `metadata/{imageId}` | EXIF export policy, GPS privacy switch & permanent strip, editable title/artist/copyright/date/camera/comment fields, read-only capture specs |
| 7 | Compression History | `history` | Search bar, format filter chips, summary metrics, grouped chronological list (`Today` / `Yesterday` / `Earlier`), delete & clear-all dialog |
| 8 | Settings and About | `settings` | System/Light/Dark theme, Material You dynamic color toggle, default compression rules, output prefix, mock cache clear, architecture & license info |

### `:app` Tech Stack

- **Kotlin** `2.1.20` + Compose Compiler Plugin
- **Jetpack Compose BOM** `2025.04.01` + **Material 3** + `material-icons-extended`
- **Navigation Compose** `2.8.9`
- **Lifecycle ViewModel & Runtime Compose** `2.8.7`
- **Hilt** `2.56.2` (with KSP `2.1.20-1.0.32`) + `hilt-navigation-compose` `1.2.0`
- **Kotlin Coroutines** `1.10.2`
- **Activity Compose** `1.10.1` (`enableEdgeToEdge()`, `PickVisualMedia`)
- **Min / Compile / Target SDK:** `24` / `35` / `35`

---

## `:image-compressor` — Clean-Room Compression Engine

An independent, clean-room, open-source-ready Kotlin image compression library for Android built solely on standard Android platform codecs and AndroidX `ExifInterface`.

Informed by the Phase 1 investigation ([reverse_engineering_report.md](reverse_engineering_report.md)), which verified that production Android image compression can be achieved entirely with standard platform APIs without bundling custom native codecs (`.so` libraries), this engine provides a cleanly decoupled, coroutine-first, pure-JVM unit-testable architecture with zero UI or proprietary dependencies.

---

## Architecture Overview

Every core responsibility is separated behind a small, focused contract inside package `dev.cleancompress`:

```mermaid
flowchart TD
    Caller["Caller (URI or Bitmap)"] --> IC["ImageCompressor (public suspend facade)"]
    IC --> Pipe["internal CompressionPipeline&lt;B&gt;"]
    Pipe --> Opt["CompressionOptions.validate()"]
    Pipe --> Dec["ImageDecoder (AndroidImageDecoder)"]
    Pipe --> MetaRead["MetadataProcessor.read()"]
    MetaRead --> Dec
    Pipe --> Orient["ImageResizer.applyOrientation()"]
    Orient --> Resize["ImageResizer.resizeToBounds()"]
    Resize --> Target{"targetFileSizeBytes?"}
    Target -->|Yes| Solver["internal FileSizeSolver (2D binary search)"]
    Solver --> EncProbe["ImageEncoder.measureEncodedSize()"]
    Target -->|No| Enc["ImageEncoder.encodeToFile()"]
    Solver --> Enc
    Enc --> Temp["internal SafeFileWriter (sibling .tmp file)"]
    Temp --> MetaWrite["MetadataProcessor.write()"]
    MetaWrite --> Commit["SafeFileWriter.commit() (atomic move/rename)"]
    Commit --> Res["CompressionResult"]
```

### Core Components

| Component | Role | Default Implementation |
|---|---|---|
| `ImageCompressor` | Public coroutine orchestrator accepting `Uri` or `Bitmap` inputs; provides `ImageCompressor.create(context)` and constructor DI. | `ImageCompressor` + internal `CompressionPipeline<B>` |
| `ImageDecoder` | Two-pass `BitmapFactory` decoding (`inJustDecodeBounds`), EXIF-aware power-of-two `inSampleSize`, pixel-count OOM ceiling, sRGB normalization (API 26+), and bounded `OutOfMemoryError` retry. | `AndroidImageDecoder` |
| `ImageResizer` | Aspect-ratio-preserving target-box resizing, upscale guard, proportional scaling, progressive halving downscale (> 2x shrink) to reduce aliasing, and EXIF matrix orientation transforms. | `AndroidImageResizer` |
| `ImageEncoder` | API-aware encoding for `JPEG`, `PNG`, `WEBP_LOSSY`, and `WEBP_LOSSLESS` (API 30+), JPEG alpha flattening onto configurable background color, and zero-allocation `CountingOutputStream` size probing. | `AndroidImageEncoder` |
| `MetadataProcessor` | Allowlist-based EXIF reading/filtering/writing (`STRIP`, `PRESERVE_NON_LOCATION`, `PRESERVE`), orientation normalization (`Orientation = 1`), and synchronization of `PixelXDimension` / `PixelYDimension` / `ImageWidth` / `ImageLength`. | `AndroidExifMetadataProcessor` |
| `CompressionOptions` | Immutable, pure-JVM-validatable configuration covering format, quality, max bounds, orientation, EXIF policy, target byte budget, output destination, pixel config, and bitmap ownership. | `CompressionOptions`, `OutputFormat`, `ExifPolicy`, `OutputSpec`, `PreferredPixelFormat` |
| `CompressionResult` | Immutable output summary with `spaceSavedBytes`, `spaceSavedPercent`, `compressionRatio`, warnings, and sealed `CompressionException` error hierarchy. | `CompressionResult`, `CompressionException` |

### Internal Helpers (`dev.cleancompress.internal`)

- **`CompressionPipeline<B>`** — Generic pure-Kotlin orchestration engine parameterized on bitmap handle `B` so end-to-end pipeline unit tests run on the pure JVM with zero Robolectric or mocking frameworks.
- **`FileSizeSolver`** — Clean-room memoized 2D binary search over `(scalePercent, quality)` (bounded to `<= 49` probes worst case for lossy formats, `<= 8` for lossless formats) maximizing resolution first, then quality.
- **`FileNameSanitizer`** — Strips path traversal segments, forbidden characters (including `%`), and duplicate image extensions; resolves collision-safe unique filenames (`_1`, `_2`, ...).
- **`SafeFileWriter`** — Writes and post-processes EXIF on a sibling `.tmp` file before atomic replacement (`Files.move` with `ATOMIC_MOVE` on API 26+, POSIX `renameTo` fallback on API 23–25, cross-volume copy fallback), guarantees cleanup on error/cancellation, and maps `ENOSPC` to `InsufficientStorageException`.

### Design Differences vs. Common Pitfalls

1. **Zero-allocation size probing:** Target-size trial encodes stream into a `CountingOutputStream` instead of allocating repeated `ByteArrayOutputStream` buffers and re-decoding pixels.
2. **Sibling temp file + atomic commit:** EXIF is written to a local seekable temp file *before* moving to the destination, avoiding corrupt partial files and `ContentProvider` seekability failures.
3. **Privacy-first EXIF defaults:** Defaults to `ExifPolicy.STRIP`, with `PRESERVE_NON_LOCATION` (strips GPS tags) and `PRESERVE` explicitly selectable.
4. **JPEG transparency safety:** Flattens transparent pixels onto `jpegBackgroundColor` (default white) before encoding JPEG so alpha areas do not turn black.
5. **Cooperative cancellation & bitmap safety:** Calls `ensureActive()` between every phase, recycles intermediate/owned bitmaps immediately in `finally`, and never recycles caller-supplied `Bitmap`s unless `recycleInputBitmap = true`.

---

## Dependency List

No proprietary libraries, UI frameworks, or native `.so` image codecs are used.

### Runtime Dependencies (2 total)

| Dependency | Version | License | Purpose |
|---|---|---|---|
| `org.jetbrains.kotlinx:kotlinx-coroutines-android` | `1.11.0` | Apache-2.0 | `suspend` APIs, `Dispatchers.IO`/`Default`, cooperative cancellation |
| `androidx.exifinterface:exifinterface` | `1.4.2` | Apache-2.0 | Standard AndroidX EXIF read/write for JPEG, PNG (`eXIf`), and WebP (`VP8X`) |

### Unit Test Dependencies (2 total)

| Dependency | Version | License | Purpose |
|---|---|---|---|
| `junit:junit` | `4.13.2` | EPL-1.0 | Pure-JVM unit testing |
| `org.jetbrains.kotlinx:kotlinx-coroutines-test` | `1.11.0` | Apache-2.0 | `runTest` and `StandardTestDispatcher` for coroutine tests |

---

## Supported Android API Levels

- **`minSdk`:** **23** (Android 6.0) — required by `androidx.exifinterface:exifinterface:1.4.2`.
  *(If you need API 21–22 support, downgrade `androidx.exifinterface:exifinterface` to `1.3.7` and set `minSdk = 21`.)*
- **`compileSdk`:** **35** (Android 15; `exifinterface:1.4.2` requires `compileSdk >= 34`).
- **Java / Kotlin bytecode target:** JVM 17.

| Feature | API 23–25 | API 26–29 | API 30–35 |
|---|---|---|---|
| JPEG encode (`Bitmap.CompressFormat.JPEG`) | Supported | Supported | Supported |
| PNG encode (`Bitmap.CompressFormat.PNG`, lossless) | Supported | Supported | Supported |
| Lossy WebP encode | `WEBP` (legacy) | `WEBP` (legacy) | `WEBP_LOSSY` |
| Lossless WebP encode | Throws `UnsupportedFormatException` | Throws `UnsupportedFormatException` | `WEBP_LOSSLESS` |
| EXIF read/write (`JPEG`, `PNG`, `WEBP`) | Supported | Supported | Supported |
| Wide-gamut → sRGB decode normalization | Not needed / skipped | `ColorSpace.Named.SRGB` | `ColorSpace.Named.SRGB` |
| Atomic file commit | POSIX `File.renameTo` + copy fallback | `Files.move(..., ATOMIC_MOVE)` + fallback | `Files.move(..., ATOMIC_MOVE)` + fallback |

> **Note on PNG & Lossless WebP `quality`:** Android's `PNG` encoder ignores the `quality` integer parameter (a non-fatal warning is added to `CompressionResult.warnings` when `quality < 100` without `targetFileSizeBytes`). On API 30+, `WEBP_LOSSLESS` interprets `quality` as an encoding effort hint rather than lossy visual quality.

> **Note on `ImageDecoder` backend:** The default `AndroidImageDecoder` uses `BitmapFactory` for uniform API 23–35 behavior, explicit `inSampleSize` control, and avoidance of `HARDWARE` bitmap pitfalls. Consumers targeting API 28+ who need HEIF/AVIF still decoding can supply a custom `ImageDecoder` implementation backed by `android.graphics.ImageDecoder` via `ImageCompressor`'s primary constructor.

---

## Project Layout

```text
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── image-compressor/
│   ├── build.gradle.kts
│   ├── consumer-rules.pro
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   └── kotlin/dev/cleancompress/
│       │       ├── CompressionOptions.kt
│       │       ├── CompressionResult.kt
│       │       ├── ImageCompressor.kt
│       │       ├── ImageDecoder.kt
│       │       ├── ImageEncoder.kt
│       │       ├── ImageResizer.kt
│       │       ├── MetadataProcessor.kt
│       │       └── internal/
│       │           ├── CompressionPipeline.kt
│       │           ├── FileNameSanitizer.kt
│       │           ├── FileSizeSolver.kt
│       │           └── SafeFileWriter.kt
│       └── test/
│           └── kotlin/dev/cleancompress/
│               ├── CompressionOptionsTest.kt
│               ├── FileNameSanitizerTest.kt
│               ├── FileSizeSolverTest.kt
│               ├── ImageCompressorTest.kt
│               ├── ImageDecoderTest.kt
│               ├── ImageEncoderTest.kt
│               ├── ImageResizerTest.kt
│               └── MetadataProcessorTest.kt
└── samples/
    └── UsageExamples.kt
```

---

## Quick Usage

See [samples/UsageExamples.kt](samples/UsageExamples.kt) for full examples covering JPEG, PNG, API-aware WebP, EXIF privacy policies, target byte budgets, in-memory `Bitmap`s, and bounded-concurrency batch processing.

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

// result.outputFile, result.outputSizeBytes, result.spaceSavedPercent, result.warnings
```

---

## Running Unit Tests

All unit tests run on the pure JVM with no emulator, device, or Robolectric required:

```bash
./gradlew :image-compressor:testDebugUnitTest
```
