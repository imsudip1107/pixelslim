# Changelog

All notable changes to PixelSlim will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.0.0] - 2027-01-01

First public open-source release of **PixelSlim** and the standalone **`:image-compressor`** engine under the Apache License 2.0.

### Added
- Complete 8-screen Material 3 Jetpack Compose app (`Home`, `Select`, `Editor`, `Batch`, `Comparison`, `Metadata`, `History`, and `Settings & About`).
- Standalone clean-room `:image-compressor` Kotlin module supporting JPEG, PNG, lossy WebP, and lossless WebP (API 30+), target byte-size solving, progressive downscaling, and atomic sibling temp-file commits.
- Privacy-first EXIF metadata handling (`STRIP`, `PRESERVE_NON_LOCATION`, `PRESERVE`) plus editable capture tags and one-tap GPS removal.
- Zero-permission Android Photo Picker (`PickVisualMedia` / `PickMultipleVisualMedia`) selection and scoped-storage saving to `Pictures/PixelSlim/`.
- Light, Dark, System, and Material You dynamic color themes.
- R8 code minification and resource shrinking enabled for release builds with explicit keep rules.
- Public repository essentials: `LICENSE` (Apache 2.0), `PRIVACY.md`, `SECURITY.md`, `CONTRIBUTING.md`, GitHub issue/PR templates, CI test/build workflow, and tag-based Release APK workflow.

### Changed
- Removed `READ_MEDIA_IMAGES` and `READ_EXTERNAL_STORAGE` manifest declarations so image selection relies exclusively on the system Photo Picker.
- Replaced pre-release alpha/scaffold labels and stale documentation references with production v1.0.0 copy.
- Configured optional environment-variable-backed release signing so release builds stay reproducible without committing secrets.
