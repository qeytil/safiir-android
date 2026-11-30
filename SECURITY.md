# Security

## API key handling

- Provider API keys are encrypted with AES-256-GCM using a non-exportable key in the Android Keystore (alias `safiir_secret_key_v1`).
- Ciphertext (IV length + IV + ciphertext, Base64) is written to app-private storage. Only non-secret metadata is stored in the provider JSON file.
- Plaintext keys exist only in memory immediately before an HTTPS request and are never written to logs, crash reports, exports, or the repository.
- Logs never include `Authorization` headers or key substrings.
- If the Keystore key is invalidated (for example after a lock-screen change on some devices), decryption fails and the user must re-enter affected keys; secrets are never silently replaced.
- Android backup is disabled (`android:allowBackup="false"`) and secret directories are excluded from cloud backup and device transfer.

## Network

- Provider endpoints must be `https://`. Cleartext HTTP is rejected by validation.
- Rendered frames are never transmitted by default. The optional image-input capability flag does not send anything on its own.

## Repository policy

Never commit:

- API keys, bearer tokens, passwords, or provider secrets
- Signing keys (`*.jks`, `*.keystore`, `*.p12`), `keystore.properties`, `secrets.properties`, `.env`, `local.properties`
- Generated APKs, MP4 exports, or device logs that may contain private data

The `.gitignore` enforces these exclusions.

## Reporting a vulnerability

Open a GitHub issue with reproduction steps that do **not** include any secret value, or contact the maintainer privately. Do not disclose live credentials in an issue.
