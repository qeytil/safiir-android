# Architecture

## Module boundaries

- `ui/` — Jetpack Compose screens and ViewModels. UI never performs HTTP or touches GL objects directly.
- `agent/` — orchestration, provider networking (OkHttp SSE), streaming, tool registry, prompts.
- `graphics/` — `document` (versioned scene model + editor + validator), `animation` (math + deterministic evaluator), `engine` (OpenGL ES renderer, shaders, meshes, EGL), `preview` (GLSurfaceView host).
- `export/` — MediaCodec/MediaMuxer encoder using the same renderer and evaluator as preview.
- `data/` — provider metadata store, project snapshot store and checkpoints.
- `security/` — Android Keystore AES-GCM crypto and secret repository.
- `platform/` — device capability and H.264 encoder probing.
- `app/` — `AppContainer` manual dependency container.

## Render pipeline

A single `SceneDocument` is the canonical state. `SceneEvaluator.evaluate(document, timeMs)` resolves animation tracks into an `EvaluatedScene` (world matrices, camera, lights, colors, particle field).

Preview: `PreviewGlView` (GLSurfaceView, GLES 3.0) evaluates the current document at the playback clock time each frame and calls `GlSceneRenderer.draw(...)`.

Export: `VideoExporter` creates a MediaCodec H.264 encoder, renders each deterministic frame (`frameIndex / fps`) to the encoder input Surface through the same `GlSceneRenderer` using `EglCore`, and muxes samples with MediaMuxer. Preview and export therefore share scene data, materials, camera math, animation, and effects.

## Agent loop

1. User prompt + recent history + project summary go to the selected provider profile.
2. The model streams text and either native tool calls or a JSON action envelope.
3. `ToolRegistry` validates every tool name and argument against the local registry and JSON schema, then applies changes through `SceneEditor`.
4. Tool results return to the model; the loop repeats under round/tool-call/time guardrails until done or stopped.
5. Scenes are checkpointed and persisted atomically.

## Key rotation

`KeyRotation.eligible` returns available keys ordered by priority. `ProviderGateway` classifies failures (`ErrorClass`) and advances through the key ring for invalid keys, quota exhaustion, and temporary rate limits, while configuration errors stop immediately. A `400` unsupported-tools response triggers one JSON-mode retry and records the working transport mode.
