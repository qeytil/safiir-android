# Implementation log

Owner-facing checklist of what exists, what is verified, and what remains. The authoritative build health is the GitHub Actions `Android CI` run.

## Environment note

The authoring environment is an Android phone shell with no JDK/Gradle/git. Source was committed through the GitHub Git Data API. Builds, lint, and unit tests run in GitHub Actions; **no build has been executed locally by the authoring agent.** Hardware (CAMON 40) acceptance is not done.

## Phase status

| Phase | Status | Evidence / notes |
|---|---|---|
| 0 Repository bootstrap | Done | Public repo created; Gradle/AGP/Kotlin pinned; CI workflow committed. |
| 0 Hardware proof (Filament + encoder on device) | Partial | Encoder capability probe implemented (`DeviceCapabilities`); shared preview/export GLES pipeline implemented. Not device-verified. Filament not used (see deviations). |
| 1 Main UI shell | Done (code) | Workspace layout, playback, conversation, composer, export dialog; single `safeDrawing` insets strategy. Screenshot/device gate pending. |
| 2 Provider profiles + encrypted keys | Done (code) | Profiles, multiple keys, Keystore AES-GCM, SSE client, rotation policy; unit tests for classification/ordering. |
| 3 Scene document + graphics | Done (code) | Versioned document, validator, evaluator, GLES renderer (meshes/text/particles/lights/fog), checkpoints. Unit tests for determinism + round-trip. |
| 4 Agent runtime + tools | Done (code) | Native tools + JSON envelope fallback, registry/handlers, guardrails, stop/cancel. Needs real-endpoint test. |
| 5 Live preview + refinement | Done (code) | Preview reads live document; follow-ups patch the same document. Device test pending. |
| 6 Final export | Done (code) | MediaCodec/MediaMuxer local H.264, MediaStore publish, profiles, progress. Device verification pending. |
| 7 Hardening + release | Pending | 10x cycle, thermal/memory, secret scan, tag `v0.1.0-mvp`. |

## Deviations (recorded per PRD rule)

1. **Renderer:** OpenGL ES 3.0 custom pipeline instead of Google Filament. Rationale: one self-contained native pipeline that can render to both a preview surface and a MediaCodec input Surface, with no extra native SDKs, and verifiable by the build. Filament remains the planned upgrade.
2. **App identity:** Product renamed to **Safiir**, package `com.safiir.android`, repo `safiir-android` (PRD working title was motion-agent).
3. **Persistence:** Room is not used. Provider metadata and project snapshots are stored as atomic JSON files; secrets are separately AES-GCM-encrypted. The PRD permits "another local database" for key metadata; this trades Room/KSP build risk for a simpler, fully controlled store.
4. **Gradle wrapper JAR:** cannot be committed as binary through this environment; CI runs `gradle wrapper` before `./gradlew`. `gradlew` scripts are not committed.
5. **Visual inspection (FR-17):** not wired; flag stored only.
6. **Line/path nodes:** rendered as a default box placeholder; dedicated line/path geometry is a follow-up.

## Unit tests present

- Deterministic position track interpolation.
- Scene JSON round-trip.
- 429 quota vs rate-limit and 401 classification.
- Eligible-key ordering skips disabled and sorts by priority.
- Tool registry: creates node, rejects unknown tool, rejects out-of-range format.
- SSE chunk parsing of tool-call fragments.

## Known limitations

- No device-verified performance/FPS/export-time numbers.
- Preview pauses are not fully lifecycle-managed; GLSurfaceView relies on Compose hosting.
- Point/spot lights are approximated as directional in the shader.
- Text is a camera-facing-planar quad in world space.
- No audio track in exports (out of scope).

## Next exact actions

1. Watch the `Android CI` run; fix any compile/lint/test errors reported.
2. Install the debug APK on the CAMON 40; open the preflight screen and record `docs/device-profile-camon40.md`.
3. Run the four end-to-end creative prompts with a real provider; log pass/fail in `DEVICE_TEST_MATRIX.md`.
4. Run export/thermal/memory cycles; then tag `v0.1.0-mvp` only if all P0 gates pass.
