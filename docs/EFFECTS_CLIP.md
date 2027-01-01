# Scene effects clips

Effects now run before the unified screen overlay pipeline in both film preview and camera playback/export. Images, videos, hotbars, boss bars and subtitles are composed afterwards and are not sampled by scene postprocessing or covered by its masks.

## Editing

Each existing effect category has direct numeric/color controls, an enable switch and a reset action. Sections use the shared editor layouts and persistent section preferences. Intensity multiplies the envelope. The seed controls deterministic grain variation.

Static values and animated channels are stored separately. Turning animation off snapshots the currently sampled values into static storage. Turning it back on retains existing curves and seeds only missing tracks. Opening the keyframe editor enables animation. Resetting an animated category inserts neutral values at the current local cursor; static reset leaves retained curves intact. Transactions apply to each selected compatible clip and participate in undo/redo.

## Timing and composition

Time-driven effects use film time, not the system clock. The same time and seed produce the same grain pattern when paused, seeking or exporting. Clips combine in evaluation order: a partial envelope/intensity fades the **strength** of each effect only, so its shape (sizes, angles, thresholds, colors) stays as authored down to nothing (`EffectsBlend`). Two clips with the same effect mix its shape by their strengths. Effects without a strength (grade, lens, colors) blend each authored parameter with the previous active value or its neutral default. At full intensity a later authored channel replaces the preceding value, matching the prior priority rule. Parameters absent from a clip remain untouched.

## Compatibility and architecture

Existing channel IDs and curves are preserved. Data without the new animation flag loads in animated mode. New clips start in static mode. `EffectsParameters` centralizes control limits and neutral values in pure Java; `EffectsClip` evaluates persistent Value data. `EffectsPropertyEditor` composes existing controls and transactions. Shader resources live in GLSL files; the client adapter owns and frees programs, buffers and textures. `HudRenderScope` restores framebuffer bindings, viewport, projection and graphics state around the pipeline.

Image/video drawing also uses the shared graphics scope and flushes its geometry before restoring projection or changing texture filters. Scene shader binding updates Minecraft's GL program cache so later overlays remain visible with Iris. Lens sharpening now performs its advertised filter; neutral configurations skip the GPU pass.
