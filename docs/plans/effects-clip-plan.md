# Effects clip modernization

## Approved scope

Apply effects to the scene before all screen clips (image, video, hotbar, bossbar and subtitle). Preserve existing effect channel identifiers and curves. Improve direct property editing, animation, envelope evaluation, deterministic playback and graphics resource management.

## Architecture

- `EffectsParameters`: pure Java parameter defaults and valid control ranges.
- `EffectsClip`: static values, retained animation, category enablement and weighted replacement over previous active clips. At full intensity the existing last-channel-wins behavior remains; partial envelope blends with the preceding value or the neutral default.
- `EffectsPropertyEditor`: direct controls using existing labels, section persistence and editor transactions. Static edits do not overwrite animation curves; animated edits insert at each selected clip's local cursor.
- `UIEffectsClip`: orchestrates property controls and existing categorized keyframe editor.
- `EffectsShader`: instance-owned GPU resources; GLSL in resource files; film time and stable seed instead of wall clock.
- `UIEffectsRenderer`: scoped postprocessing and existing geometry passes.
- `BBSRendering`: effects before shared screen overlay rendering in preview and playback/export.

No Gradle configuration changes. No source copied from CML 2.2. Existing translations will be reused where their meanings match.

## Verification

Compile after domain and adapter changes. Verify undo/redo, multi-selection, split, legacy load, static/animated switching, pause/seek determinism, envelope blending and unmodified screen overlays. Run the isolated client with shaders disabled and enabled; inspect export and GL state restoration. Organize Java imports and verify localization parity.

## Integration findings

Image/video rendering also needed to finish queued draws before restoring projection and texture sampling state. It now uses the shared graphics scope. Scene shader program binding uses Minecraft's cache-aware GL adapter; raw program binding had left the cache inconsistent and could hide subsequent overlays with Iris. The existing lens sharpening uniform was unused; sharpening is now evaluated, and neutral shader configurations bypass GPU work.

## Completed verification

Isolated client checks passed static and animated evaluation, neutral/intensity/overlap blending, zero envelope, legacy loading, serialization, category disabling, property undo/redo, animation retention and mixed selection with local animated cursors. All 22 languages resolved the new controls. Identical film time/seed rendered identical grain; changing film time changed it. Neutral configurations skipped postprocessing and sharpening compiled and executed. Both shader pipelines exported 20-frame MP4 files. Final visual checks showed image, video, HUD, bossbar and subtitle retaining their colors together over a blackened scene with shaders disabled and enabled. Image/video draws and shader program restoration were corrected during this verification.
