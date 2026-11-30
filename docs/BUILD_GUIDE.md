# Build guide

## CI (GitHub Actions)

`.github/workflows/android.yml` runs on push/PR to `main`, on `v*` tags, and on manual dispatch:

1. Checkout
2. Set up JDK 21 (Temurin)
3. Set up Gradle 8.9 via `gradle/actions/setup-gradle@v4`
4. Materialize the Gradle wrapper (`gradle wrapper --gradle-version 8.9`)
5. `./gradlew testDebugUnitTest`
6. `./gradlew lintDebug`
7. `./gradlew assembleDebug`
8. Upload `app/build/outputs/apk/debug/app-debug.apk` as artifact `safiir-debug-apk`

The wrapper JAR is generated in CI because binary files cannot be added through this environment. To build locally, run `gradle wrapper --gradle-version 8.9` once, then use `./gradlew`.

## Release signing (optional)

On tag pushes, the `release` job builds a release APK. If these repository secrets exist, it signs with them:

- `ANDROID_SIGNING_KEYSTORE_BASE64`
- `ANDROID_SIGNING_STORE_PASSWORD`
- `ANDROID_SIGNING_KEY_ALIAS`
- `ANDROID_SIGNING_KEY_PASSWORD`

Without them, the job produces an unsigned/debug-signed artifact and states so; it is not a production-signed build.

## Local build

Requirements: JDK 17+ and Android SDK with platform 35.

```
gradle wrapper --gradle-version 8.9
gradle testDebugUnitTest
gradle assembleDebug
```

Or open the project in Android Studio (Ladybug or newer) and sync.

## Versions (pinned)

See `gradle/libs.versions.toml`. AGP 8.7.3, Kotlin 2.0.21, Compose BOM 2024.10.01, OkHttp 4.12.0, kotlinx.serialization 1.7.3, coroutines 1.9.0.
