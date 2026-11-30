# Implementation log

Owner-facing checklist of what exists, what is verified, and what remains. Build health is the GitHub Actions `Android CI` run.

## Environment note

The authoring environment is an Android phone shell without JDK/Gradle/git. Source was committed through the GitHub Git Data API. Builds, lint, and unit tests run in GitHub Actions only; no local build was possible for the authoring agent.

## Current CI status

- `Android CI` is **green** (unit tests, lint, assemble).
- Debug APK artifact `safiir-debug-apk` is produced on every push to `main`.
- Hardware acceptance on the TECNO CAMON 40 has **not** been run yet.

## Phase status

| Phase | Status | Evidence / notes |
|---|---|---|
| 0 Repository bootstrap | Done | Public repo, pinned toolchain, CI. |
| 0 Hardware proof | Done (code) | In-app preflight runs an H.264 encoder proof (MediaCodec Surface -> MP4 -> MediaExtractor) and a 3s GLES FPS + renderer probe. Device numbers still to be recorded. |
| 1 Main UI shell | Done (code) | Workspace regions, IME `safeDrawing` insets, lifecycle pause/resume of the GL preview. Screenshot/device gate pending. |
| 2 Provider profiles + keys | Done (code) | Profiles, multiple keys, Keystore AES-GCM, rotation/failover, duplicate-name validation, key rename/replace, test connection. |
| 3 Scene + graphics | Done (code) | Versioned document, validator, evaluator, GLES renderer, checkpoints. Unit tests for determinism + round-trip. |
| 4 Agent runtime + tools | Done (code) | Native tools + JSON envelope fallback, 60s local-time guardrail, one-shot malformed tool-JSON repair. |
| 5 Live preview + refinement | Done (code) | Live document, follow-up patching. |
| 6 Export | Done (code) | MediaCodec/MediaMuxer H.264, MediaStore publish, profiles, progress, cancel, Play/Share. |
| 7 Hardening + release | Partial | CI green; 10x cycle/thermal/memory/secret-scan and tag still pending (need device). |

## Storyboard quality gate for video briefs

- The agent prompt now requires an opening hook, development beats and a resolved ending/CTA for ads, explainers, documentaries and promotional videos.
- Completion validation rejects these video briefs when they contain fewer than three visible text beats, fewer than three supporting visual layers, or no staggered text timing. The orchestrator feeds the failed checks back to the agent for a corrective tool-call pass.
- Added unit tests for weak one-object/title outputs and a valid staggered narrative structure.
- This is a structural floor, not a semantic visual-review system: rendered-frame relevance, layout quality and actual storytelling still need visual inspection.

## Vector path layer milestone

- Added serializable `PathSpec` geometry for local-space polyline strokes.
- Added bounded path creation through `scene.create_node` (`2..128` points, finite coordinates, bounded stroke width).
- CPU tessellation produces triangle ribbons; the OpenGL renderer caches GPU meshes by layer and geometry and releases stale path meshes.
- Scene inspection reports path point count, stroke width and closed state; completion validation recognizes paths as renderable content.
- Added unit tests for agent path creation, malformed path rejection and tessellation output.
- This is a polyline-stroke foundation, not yet cubic Bézier editing, fills, advanced joins/caps, masks or track mattes.

## After Effects-inspired composition foundation

- Added backward-compatible timeline in/out points to scene layers (`startMs`, `endMs`).
- The deterministic evaluator now hides layers outside their active composition interval; preview and export both consume this evaluated scene.
- Agent tools can create and update timed layers, and scene inspection reports their timing.
- Document validation rejects invalid layer intervals.
- See `docs/MOTION_DESIGN_ENGINE_ROADMAP.md` for the staged professional motion-design engine roadmap. This is the first vertical slice; it is not full After Effects parity.

## P0 hardening closed in this pass

- `Retry-After` header parsed into the rate-limit cooldown (seconds or HTTP date).
- One bounded retry for HTTP 5xx before failing.
- 403 falls through to the next key once, then surfaces the message.
- 60s orchestration guardrail measured excluding provider wait time.
- Malformed tool-call JSON triggers a one-shot repair instruction while preserving the last valid scene.
- Export dialog shows progress, allows cancel, and offers Play/Share for MediaStore URIs.
- Preview GL surface pauses on lifecycle ON_PAUSE and resumes on ON_RESUME.
- Thermal listener pauses preview and shows a clear warning at THERMAL_STATUS_SEVERE.
- Provider settings: duplicate-name validation, key Rename/Replace, Test connection, billing disclosure.

## Deliberately deferred (documented, not silent)

- **FR-17 visual inspection (P1):** the image-input capability flag is stored, but preview frames are never transmitted. This keeps the default privacy posture and avoids sending frames until the feature is fully implemented; the agent is not told it can see images.
- Compose UI / instrumentation tests: only JVM unit tests are present (no emulator in this environment).
- Phase 7 endurance numbers (10x cycles, memory, thermal), dependency/license report, and the `v0.1.0-mvp` tag: await device testing.

## Deviations

1. **Renderer:** OpenGL ES 3.0 custom pipeline instead of Google Filament (one self-contained pipeline for preview + encoder Surface; Filament remains the upgrade path).
2. **App identity:** Safiir / `com.safiir.android` / `safiir-android` (PRD working title was motion-agent).
3. **Persistence:** atomic JSON files instead of Room (secrets separately AES-GCM-encrypted).
4. **Gradle wrapper JAR:** generated in CI via `gradle wrapper` (binary not committable here); `gradlew` scripts not committed.

## Next exact actions

1. Install the `safiir-debug-apk` artifact on the CAMON 40.
2. Open Device preflight; run the encoder proof and FPS probe; record values in `docs/device-profile-camon40.md`.
3. Run the four end-to-end creative prompts and export cycles; log pass/fail in `DEVICE_TEST_MATRIX.md`.
4. Tag `v0.1.0-mvp` only after all P0 gates pass.
