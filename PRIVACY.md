# Privacy Policy

**Effective date:** January 1, 2027

PixelSlim is built around one core rule: **your photos never leave your device.**

## Data Collection

PixelSlim collects **no** personal information, analytics, crash telemetry, advertising identifiers, or usage logs.

- No accounts or sign-in required.
- No remote servers, cloud storage, or third-party SDK trackers.
- No `INTERNET` permission is declared in `AndroidManifest.xml`.

## Image Processing & Metadata

- All decoding, resizing, encoding, and EXIF metadata editing run locally on your device using Android platform codecs and AndroidX `ExifInterface`.
- By default, compressed images strip unnecessary EXIF metadata to reduce file size and protect privacy. You can explicitly choose to preserve non-location tags, preserve all supported tags, or edit tags manually before export.
- Temporary staging files are stored in the app's private cache directory and removed automatically after saving or via **Settings → Temporary Cache → Clear**.

## Permissions Used

- **Android Photo Picker (`PickVisualMedia`)**: Used to select single or multiple photos with **no** broad media read permissions (`READ_MEDIA_IMAGES` and `READ_EXTERNAL_STORAGE` are not declared).
- **`WRITE_EXTERNAL_STORAGE` (`maxSdkVersion="28"`)**: Used only on Android 7–9 (API 24–28) to save compressed copies to `Pictures/PixelSlim/`. Android 10 and newer save outputs via scoped storage (`MediaStore`) with zero storage permissions.
- **Trash / Replace Original (optional)**: Only triggered when you disable *Keep original files* and explicitly confirm Android's system Trash dialog after a smaller compressed copy is verified.

## Contact

If you have privacy questions about PixelSlim, please open an issue in the GitHub repository:
https://github.com/imsudip1107/pixelslim/issues
