# Safiir Motion-Design Engine Roadmap

## Product direction

Safiir is an autonomous motion-graphics authoring system, not a miniature clone of the After Effects interface. It should adopt the proven concepts behind professional compositing: compositions, independent layers, explicit timing, keyframe animation, spatial/easing control, effects, masks/mattes, asset footage, preview, and final rendering.

The target remains an Android-first workflow with local preview and export. Capabilities must be device-budgeted and must never be exposed to the agent before the renderer actually implements them.

## Reference workflow

Adobe's documented After Effects workflow is the reference sequence:
1. Import and organize footage/assets.
2. Create compositions and arrange layers in space and time.
3. Modify and animate layer properties with keyframes/expressions.
4. Apply effects and composite.
5. Preview and iterate.
6. Render and export.

Sources:
- Adobe, After Effects workflows: https://helpx.adobe.com/after-effects/desktop/get-started/understand-after-effects-workflow/workflows.html
- Adobe, Composition basics: https://helpx.adobe.com/after-effects/desktop/work-with-compositions/composition-settings/composition-basics.html
- Adobe, Creating layers: https://helpx.adobe.com/after-effects/desktop/work-with-layers/create-layers/creating-layers.html
- Adobe, After Effects help: https://www.adobe.com/support/aftereffects/

## Delivery principles
- Build capabilities as complete vertical slices: document model, validation, agent tool schema, deterministic evaluation, renderer, tests, preview/export parity.
- Use additive schema changes with defaults so existing saved projects continue to load.
- Keep preview and export on the same deterministic evaluator and renderer.
- Add device-specific quality tiers and degrade gracefully on the Helio G100/Mali-G57 class hardware.
- Do not claim visual quality from structural checks alone. A future visual-review loop must inspect actual rendered frames, with explicit user consent before remote frame transmission.
- Never expose unsupported effects or asset types in the model's tool catalogue.
- Keep main untouched; work in reviewable branches and pull requests.

## Milestone 1 — Timeline-aware composition layers

Status: In progress
- [x] Give each scene layer explicit startMs and endMs in the composition timeline.
- [x] Evaluate layer visibility deterministically at the current composition time.
- [x] Expose in/out points through create/update agent tools.
- [x] Include timing in scene inspection so the agent can verify layer schedules.
- [x] Validate layer timing ranges.
- [x] Add unit tests for timing boundaries and tool round-trips.
- [x] Confirm CI on the development PR for the initial timeline-only milestone.
- [ ] Confirm CI for vector path milestone.
- [ ] Verify preview and export parity on the TECNO CAMON 40.

## Milestone 2 — Professional 2D design primitives
- [x] Vector polyline stroke paths with bounded point counts, local-space geometry, validation and cached GPU tessellation.
- [ ] Cubic Bézier path authoring, smooth joins/caps, fills and boolean path operations.
- [ ] Shape groups and reusable shape geometry.
- [ ] Correct 2D composition coordinates, anchor points and transforms.
- [ ] Layer stacking and explicit compositing/blend modes.
- [ ] Masks and alpha/luma track mattes.

## Milestone 3 — Animation system
- [ ] Keyframe interpolation with independent spatial and temporal Bézier controls.
- [ ] Graph-editor-grade velocity/easing model and reusable motion presets.
- [ ] Parent/child transform inheritance and null/control layers.
- [ ] Animated text reveal, path trim, stagger, and per-character/word timing.
- [ ] Motion blur with a device-aware sample budget.

## Milestone 4 — Effects and compositing
- [ ] Render-to-texture composition pipeline with a bounded effect graph.
- [ ] Real bloom/glow, blur, vignette, color correction and distortion.
- [ ] Blend modes and precomposition/nested compositions.
- [ ] Quality tiers that adapt render resolution and effect samples to device capability.

## Milestone 5 — Footage and asset pipeline
- [ ] Import still images, vector assets and video clips with metadata.
- [ ] Texture atlas/cache, lifecycle-safe GPU upload and memory budgeting.
- [ ] Video frame decoding synchronized with composition time.
- [ ] User-approved asset discovery/download flow and licensing metadata.

## Milestone 6 — AI creative direction and visual review
- [ ] Brief analysis into audience, message, tone, visual metaphor and style.
- [ ] Storyboard/shot plan before scene construction.
- [ ] Scene/shot-level composition and pacing.
- [ ] Rendered-frame inspection on-device; optional remote vision only with consent.
- [ ] Automated checks for text legibility, safe areas, contrast, empty frames, clipping and temporal continuity.
- [ ] Revision loop that compares the rendered result with the brief, not merely the scene JSON.

## Acceptance standard
A task is not complete because a scene document exists or an MP4 was encoded. Acceptance requires:
1. The output communicates the requested subject and message.
2. All requested copy is visible and legible.
3. Composition, pacing and transitions have deliberate hierarchy.
4. The preview and exported video match.
5. Playback/export is stable within the device's thermal and memory budget.
6. The agent's completion statement accurately describes what was actually rendered.