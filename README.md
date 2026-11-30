# Safiir

Safiir is a portrait-first Android creative workstation for motion graphics. You describe a sequence in natural language; an AI agent plans it, builds a 2D/3D scene with low-level procedural tools, animates it with deterministic keyframes, shows it in a live on-device preview, and exports an MP4 rendered locally on the phone.

No cloud renderer. The only remote component is the owner-configured, OpenAI-compatible inference endpoint.

## Status

This repository is an early MVP implementation. The application is structured around the PRD's phases, and the code for every layer is present. It has **not yet been verified on the TECNO CAMON 40 hardware** (see `docs/DEVICE_TEST_MATRIX.md`); hardware preflight and acceptance results are pending. CI is the source of truth for build/lint/unit-test health.

Current app version: **0.1.4-mvp** (versionCode 5).

### Implemented

- Portrait Compose workspace: top bar, live preview, playback strip, conversation, composer, single `WindowInsets.safeDrawing` strategy for IME/status/navigation.
- Provider profiles (add/edit/delete/select/disable) with multiple API keys per profile.
- Android Keystore AES-256-GCM encryption of API keys; only ciphertext is stored on disk.
- Deterministic key rotation/failover (401 invalid, quota 429, rate-limit 429 with cooldown, 400 unsupported-tools fallback, config errors stop).
- Streaming Chat Completions (SSE) with partial tool-call assembly and cancellation.
- Native function tool calling plus a JSON-tool envelope fallback for models without native tools.
- Versioned `SceneDocument` (kotlinx.serialization) with validation and out-of-range rejection.
- Deterministic animation evaluator (linear, ease, step, cubic Bezier; loop; camera/light/transform/material tracks).
- Timeline-aware composition layers with per-layer in/out points, deterministic time visibility, agent editing tools and validation.
- Vector PATH layers with local-space polyline geometry, stroke width, closed paths, CPU tessellation, GPU mesh caching and lifecycle cleanup.
- OpenGL ES 3.0 renderer shared by preview and export: primitive meshes, text, particle systems, directional/point/spot/ambient lighting, fog, perspective/orthographic cameras.
- Agent orchestration loop with round/tool-call/time guardrails and a Stop button that cancels the stream and queued tools.
- Local H.264 MP4 export via MediaCodec input Surface + MediaMuxer, published to `Movies/Safiir` through MediaStore, with Draft/Standard/High profiles (High gated by an encoder capability probe).
- Transactional local project persistence with rolling checkpoints.
- GitHub Actions pipeline producing a debug APK artifact.

### Known limitations and deviations

See `docs/IMPLEMENTATION_LOG.md` for the full list. Highlights:

- The renderer is a self-contained OpenGL ES 3.0 pipeline rather than Google Filament. This keeps preview and export on one native pipeline that builds without extra native SDKs. It supports primitive meshes, text, point particles, directional/point/spot lighting, fog and basic material response. Full post-processing bloom, depth of field, image/video layers, vector path import and visual-frame feedback are not implemented yet; the agent must not claim those effects are rendered.
- Visual-frame inspection (FR-17) is not wired into the loop yet; the image-input flag is stored but previews are never transmitted.
- The Gradle wrapper JAR is materialized by CI with `gradle wrapper` (binary artifacts cannot be committed through this environment). `gradlew` scripts are not committed; use CI or run `gradle wrapper` locally.
- App identity is **Safiir** (`com.safiir.android`). The PRD's `motion-agent` naming was the working title; the owner renamed the product to Safiir.
- Release builds are only signed when signing secrets are configured in the repository; otherwise the debug-signed artifact is the deliverable.
- Device-dependent performance numbers (preview FPS, export time, thermal behavior) are unmeasured.

## Install (debug APK)

1. Open the repository's **Actions** tab and choose the latest successful `Android CI` run.
2. Download the `safiir-debug-apk` artifact.
3. Enable install from unknown sources for your file manager/browser and open the APK.
4. Minimum Android 8.0 (API 26); built for API 35.

**Upgrade note:** Debug APKs built on separate GitHub-hosted runners may have different Android debug signing certificates. Android permits an in-place update only when the installed app and new APK are signed by the same certificate. Configure a persistent release keystore through the repository signing secrets for repeatable upgrades.

## Configure a provider

1. Tap the gear icon.
2. Add a provider: a friendly name, an HTTPS Base URL (API root such as `https://api.example.com/v1`, **not** the `/chat/completions` path), and the exact model ID.
3. Save, then add one or more API keys and reorder them for failover priority.
4. Use **Test** on a key (this sends a tiny request and may be billed by your provider).

The app never shows a saved key again; secrets are encrypted at rest.

## Build locally

Requirements: JDK 17+ and the Android SDK (compileSdk 35).

```
gradle wrapper --gradle-version 8.9
gradle assembleDebug
```

Output: `app/build/outputs/apk/debug/app-debug.apk`. See `docs/BUILD_GUIDE.md` for CI details.

## Architecture

See `docs/ARCHITECTURE.md`. Same `SceneDocument` and evaluator drive both the preview and the export encoder Surface.

## Security

See `SECURITY.md`. Do not commit API keys, keystores, or `local.properties`.

## License

No license is granted. Public visibility does not imply a license.
