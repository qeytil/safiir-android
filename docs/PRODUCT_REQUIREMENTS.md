# Product requirements (summary)

This is a condensed restatement of the Safiir MVP requirements. The authoritative source is the owner's PRD (`MOTION_AGENT_MVP_PRD`), whose working title was "Motion Agent"; the shipped identity is **Safiir**.

## Promise

A portrait-first Android creative workstation. The user describes a motion-graphics video in natural language. An AI agent plans, builds a procedural 2D/3D scene with low-level tools, animates it, previews it live on-device, refines it conversationally, and exports an MP4 rendered entirely on the phone.

## In scope (MVP)

- Single workspace: preview, playback, conversation, composer, top bar.
- OpenAI-compatible provider profiles; multiple keys per profile; encrypted at rest.
- Deterministic key rotation/failover; streaming; native tool calling + JSON fallback.
- Local 2D/3D procedural engine; deterministic animation; live preview.
- Conversational refinement of the current scene.
- Local H.264 MP4 export (Draft/Standard; High gated by device probe).
- Local persistence with checkpoints.
- GitHub Actions debug APK.

## Out of scope

Timeline/layers/asset panels; custom skill upload; external asset download; MCP management; cloud/remote rendering; 4K; audio; arbitrary code execution.

## Key requirements (P0)

FR-01 natural-language create; FR-02 tool-driven scene edits; FR-03 local preview; FR-04 play/pause; FR-05 refinement; FR-06 provider config; FR-07 multiple providers; FR-08 key rotation; FR-09 encrypted secrets; FR-10 tool calling; FR-11 JSON fallback; FR-12 local MP4 export; FR-13 selectable quality; FR-14 keyboard-safe UI; FR-15 persistence; FR-16 stop/cancel.

## Non-functional

- No cloud rendering; inference only via the user's endpoint.
- HTTPS only; Keystore AES-GCM; no secrets in logs/source/backups.
- Adaptive layout with IME insets; responsive UI; resource release; thermal awareness.
- Deterministic frame evaluation so preview and export match.

See `docs/ARCHITECTURE.md`, `docs/DEVICE_TEST_MATRIX.md`, and `docs/IMPLEMENTATION_LOG.md` for how this is realized and what remains unverified.
