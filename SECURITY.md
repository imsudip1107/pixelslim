# Security Policy

## Supported Versions

| Version | Supported |
|---|---|
| `1.0.x` | Yes |
| `< 1.0.0` (pre-release) | No |

## Reporting a Vulnerability

If you discover a security or privacy issue in PixelSlim or `:image-compressor` (for example: unintended metadata leakage, path traversal in file naming, unsafe URI handling, or accidental secret exposure), **please do not open a public issue**.

Instead, report it privately via **GitHub Security Advisories**:
1. Go to the repository's **Security** tab on GitHub.
2. Select **Advisories → Report a vulnerability**.
3. Include a clear description, affected version, reproduction steps, and Android API level if applicable.

You can expect an initial acknowledgment within **5 business days**, followed by a coordinated fix and release note once verified.

## Security Design Notes

- **Zero Network Surface**: No `INTERNET` permission is declared; all image decoding, resizing, encoding, and EXIF processing happen strictly offline.
- **Safe File Handling**: Output filenames are sanitized by `FileNameSanitizer`, and writes stage through sibling `.tmp` files before atomic commits (`SafeFileWriter`).
- **Signing Hygiene**: Production release keystores and passwords must never be committed to Git. Automated releases load signing credentials exclusively from encrypted GitHub Actions Secrets.
