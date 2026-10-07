# BossBar clip implementation blueprint

Status: implemented. Roadmap: Block C in [the port checklist](cml2-to-cml3-port-roadmap.md). See [the delivered clip and shared HUD architecture](../BOSS_BAR_CLIP.md).

## Product behavior

Create a draggable BossBar/HUD clip with an editable title, progress, vanilla color/style presets, custom tint, text color/size, opacity and screen transforms. Support fixed properties and animated keyframes, clip envelopes, multiple bars and timeline layer ordering. Preview, fullscreen playback and export use the same evaluated state. The visual baseline is Minecraft's 182 by 5 pixel boss bar with correctly spaced centered text, proportional scaling and optional 6/10/12/20 segment overlays.

Reuse the new horizontal/vertical property editor, nested persistent `UISection` groups, semantic track categories/colors and overlay gizmo. Editing through properties, keyframes or the gizmo must preserve multi-selection and undo/redo. Defaults display a usable bar with an empty user-editable title; built-in labels, tooltips, presets and enum descriptions resolve through `UIKeys` in every supported locale.

## Impact and existing components

This feature touches shared camera clip data/registration and client HUD drawing, property UI, timeline presentation, placement and localization. It does not require Gradle changes. Reuse `IImageOverlayClip`, existing image overlay layout/coordinate conventions, `UIOverlayTransform`, `OverlayPropertyBinding`, `UIClipProperties`, `UISection` preferences and the existing overlay rendering/order integration. Examine `HotbarLayout` for reusable layout extraction before creating a second layout implementation; its hotbar content/recording adapters remain specialized.

The CML 2.x `BossBarClip`, `BossBarState`, `UIBossBarClip` and `UIBossBarRenderer` in the local reference repository define behavior only. The legacy renderer contains independent coordinate math and graphics state changes; rebuild it using the current shared overlay pipeline rather than copying it. No Minecraft imports belong in new clip models, sampled content or layout math.

## Responsibilities and API

- `camera/clips/hud/BossBarClip`: Value-backed clip model and `IImageOverlayClip` contract; evaluates content/layout at the clip-local tick and collects a frame in `ClipContext`. API: `frames(ClipContext)` and a `Frame` record, following Hotbar's context-scoped collection pattern.
- `camera/clips/hud/BossBarContent`: static content and animation channels for title, progress, tint, style and text appearance, plus a sampled state. Progress remains normalized 0–1 in storage and displays 0–100% in the editor. Discrete styles use discrete interpolation.
- Shared HUD/overlay layout component, if extraction is necessary: position, size, rotation, anchor/window reference and opacity; retain existing Hotbar serialized paths and behavior. Avoid duplicating its layout seeding/binding logic.
- `client/hud/BossBarRenderer` and, if needed, a focused painter: draw the sampled frame using vanilla assets, the shared overlay transform and scoped render state. A shared compositor should order HUD/media frames together where the current integration requires it.
- `ui/film/clips/UIBossBarClip`: wire shared controls to clip values, preset selection and keyframe editors. Do not duplicate layout/animation binding logic or place rendering in this panel.
- Existing clip registry, UI factory/menu, overlay placement dispatch and track presentation registration: register the new clip without introducing a parallel editor or gizmo system.
- `UIKeys` and all supported localization JSON files: supply and linguistically review every new label, tooltip, enum description and preset name together.

The shared extraction consists of `HudLayout`, `HudOverlayClip`, `HudProperty`, `HudContent`, `UIHudLayout`, `HudPropertyBinding`, `HudSurfaceRenderer` and `HudRenderScope`. Existing Hotbar Value paths, surface dimensions and specialized content/recording adapters remain compatible. Registration, save/load and graphics state were reviewed explicitly.

## Completed delivery sequence

1. Audit existing overlay/HUD frame ordering and layout reuse; finalize the shared extraction boundary.
2. Add pure Value-backed content/model and registry integration. Verify copy/save/load and independent multiple bars.
3. Add the client renderer and overlay placement using the existing coordinate contract. Check default bar/text proportions, progress extremes, segments and tint.
4. Add the shared property/keyframe UI, presets, track metadata and all locale strings.
5. Verify static/animated mode transitions, multi-selection, undo/redo, draggable transforms and persisted section choices.
6. Run the full build and client checks in preview, fullscreen and exported frames with Iris shaders on/off. Check different aspect ratios and GUI scales, clipping, envelopes, overlapping HUD layers and graphics state restoration.
7. Mark the BossBar roadmap rows complete only after those checks pass and document the landed behavior.

## Agreed scope

- The clip is an authored visual HUD element whose progress/title are edited or animated on the timeline. Automatic linking to a live boss entity would require a separate source/capture contract.
- Vanilla colors and segmented styles coexist with custom tint/text appearance.
- Screen transform units and placement behavior match the existing image/video/Hotbar overlay controls.
- Existing clips keep their serialized formats, visual dimensions and runtime behavior when extracting shared layout/rendering helpers.

## Risks

Shared HUD ordering can affect existing image/video/Hotbar overlays; validate mixed layers and equal-order ties. Boss bar segment sprites and text must scale consistently without stretching the visual baseline unexpectedly. Shader state must be scoped so the bar cannot alter the film UI or later overlays. Sampling must remain deterministic during scrubbing, looping and export. Legacy 2.x file import is a separate compatibility decision; this blueprint does not claim that old BossBar files already deserialize into the new clip.

## Verification evidence

- `gradlew build`: full build, remapping and access-widener validation pass.
- `gradlew runClient` in an isolated game directory: all registered clip property editors checked in both orientations at narrow/wide sizes; existing Hotbar/image/video binding and gizmo regression checks pass.
- BossBar fixed/animated content, discrete presets, clip-local multi-selection, retained curves, normalized progress, save/load/copy, actual property undo/redo and gizmo aspect checks pass.
- Supplemental client checks pass for a 4:3 window at GUI scale 3, out-of-range palette/style keyframes and fully transparent bar/title pixels read back from the HUD texture.
- All seven palettes and five styles sampled; multiple independent bars rendered alongside Hotbar. Screenshots inspected in the editor and fullscreen playback.
- Actual one-second 1280×720 FFmpeg exports complete with Iris shaders disabled and enabled. The test saves the Iris configuration before reload and asserts the active pipeline matches the requested state. Extracted video frames are inspected, rather than relying on output-file existence alone.
- All 22 locale files have valid JSON, key and placeholder parity; new strings reviewed for target-language text, with runtime language switching for clip names and preset formatting. Import organization and whitespace checks pass.

Runtime artifacts are local, ignored files under `build/hotbar-check/`: `boss-bar-verification.txt`, `boss-bar-editor-*.png`, `boss-bar-fullscreen-*.png` and `boss-export-*`.

## Follow-up: vanilla composition and color controls

Reported full bars show transparent interiors with segmented styles; choosing a palette is masked by the previous custom tint. Correct the client painter to compose background plus background notches before progress plus progress notches, with explicit blending for sprite draws. Accumulate destination alpha: default HUD blending replaces destination alpha, so transparent notch texels erased the bar beneath them on the offscreen surface. Preserve the shared HUD surface and graphics-state scope.

Update the BossBar editor so vanilla palette selection restores a neutral tint, custom color selection uses the white palette, and dragon/Wither appearance presets select their verified vanilla palette and continuous style. Keep authored title, progress and layout; use existing content bindings for local keyframes, multi-selection and undo. Add localized preset labels to all 22 locales. Verify actual surface pixels at 0/50/100% for every style and immediate UI color changes, including animation and undo.

Frames retain local sampling time rather than a stale content snapshot. This follows the Hotbar frame contract and lets paused/manual-camera previews sample current content on each draw.

Delivered and checked in the isolated client: 0/50/100% surfaces for all five styles with shaders off/on; every previously filled pixel remains filled at 100%. Vanilla colors clear old tints, custom colors select white, both boss presets match Minecraft 1.21.1, animated changes use the local cursor, and cached paused frames sample current colors. Preset labels resolve in all 22 locales. Full build passes. Local evidence: `build/hotbar-check/boss-presets-verification.txt` and `boss-style-*.png`.
