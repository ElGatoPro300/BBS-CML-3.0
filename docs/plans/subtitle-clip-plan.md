# Subtitle clip modernization blueprint

Status: implemented and verified in the client. See [the screen clip contract](../SUBTITLE_CLIP.md).

## Findings

- `UISubtitleRenderer` blends the identity transform toward the stored transform with `1 - envelopeFactor`. At full visibility the stored transform has no effect. This is transition behavior, but the property panel presents it as a general transform.
- `SubtitlePlaceable` and the renderer independently measure text and image dimensions. Recorded placement bounds ignore the rendered transform. Resizing also uses only the horizontal ratio.
- Without automatic wrapping, the renderer treats the entire label as one line. Manual line breaks need a consistent layout path.
- The renderer fades the background before fading the composite, and restores only part of the graphics state. Surface dimensions are not safely constrained for all user values.
- Subtitle properties are static Values; the existing transform, text, image and layout controls need clearer responsibilities.

## Proposed behavior

Provide ordinary position, rotation, scale, anchor and screen-reference controls that always affect the subtitle. Keep entrance/exit transforms separate from ordinary placement. Organize properties into text, placement, background, effects and optional image sections using persistent UISections and the existing horizontal/vertical property layout.

Support explicit line breaks, configurable wrapping and text alignment, consistent line spacing and padding. The background must encompass the complete text/image content. Apply envelope opacity once to the composite. Retain text shadow and existing blur/outline effects with accurate labels and bounded values.

Add optional animation channels for placement and visual properties, following the existing overlay binding and local-tick conventions. Editing through properties, keyframes and placement must share sampled state, multi-selection and undo/redo behavior. Do not reset text selection/cursor on every keystroke.

## Components and boundaries

- Extend `SubtitleClip` and `Subtitle`: retain existing serialized Value paths; add explicit placement/animation state and evaluate clip-local frames. Domain models and coordinate math remain independent of Minecraft.
- Introduce a focused subtitle content/layout component only for logic not already covered by existing HUD/overlay components. Define `sample(float localTick, boolean animated)` for content state and a measured layout containing line positions, image rectangle and content bounds. Font measurement stays in the client adapter.
- Refactor `UISubtitleRenderer` into orchestration over shared surface/state handling and a focused subtitle painter. Reuse `HudSurfaceRenderer`/`HudRenderScope` where compatible; preserve specialized subtitle shader effects through an explicit composition pass.
- Update `SubtitlePlaceable` to consume the same measured layout and evaluated transform as rendering. Reuse existing overlay geometry and placement helpers; eliminate duplicate text/image sizing.
- Update `UISubtitleClip` using `UIOverlayTransform`, existing property bindings and grouped controls where their contracts fit. Extend track registration and centralized UIKeys/locales for new properties.

This exceeds five files and affects preview, fullscreen playback, export and shader composition. Avoid changes to unrelated clips or Gradle configuration. No legacy CML 2.x source is required or copied.

## Approved compatibility decision

Preserve the existing serialized `transform` as the entrance/exit transform for old films and add a distinct ordinary placement transform. Following the developer's subsequent request, the entrance/exit subsection is removed from the editor; legacy transition values remain playback compatibility data. This avoids silently changing existing transition animations.

Recommend retaining optional images and advanced effects rather than deleting functioning features. New animation toggles default off so existing static films preserve their appearance.

## Delivery and verification

1. Separate ordinary placement from transition evaluation and establish shared geometry; compile.
2. Improve text/image layout, opacity and scoped rendering; compile.
3. Wire grouped controls, optional keyframes, localization and placement/undo integration; compile.
4. Verify old film loading, save/reload, text cursor behavior, multiline/wrapped text, image loading, transformed gizmo bounds, resizing, envelope fades and multiple subtitles in a copied test world.
5. Check preview, fullscreen and export with shaders disabled/enabled; organize imports and validate/review all changed locale strings and language switching.

The developer approved separating ordinary placement from transition effects and sharing the screen clip architecture, including optional images and animated properties.

## Delivered structure and verification

`SubtitleClip` now extends `HudOverlayClip`, with `HudLayout`, `SubtitleContent` and independent content/layout animation. Root legacy fields and `transform` remain available for loading old data. Native surface dimensions persist when legacy placement is converted. `HudOverlayClip.layoutValue`, `nativeWidth`, `nativeHeight` and the optional `IImageOverlayClip.prepareLayoutEdit` hook keep shared controls aware of that conversion without moving font measurement into the domain.

`UISubtitleClip` composes `UIHudLayout`, a multiline editor, content bindings, persistent sections and a categorized keyframe editor. `SubtitleTracks` centralizes labels and semantic track groups. `SubtitleTextLayout` replaces duplicated sizing; `SubtitlePlaceable` was removed in favor of the common placement adapter. `ScreenOverlayRenderer` now orders subtitles with all the existing screen overlays. The scoped renderer and specialized shader retain the advanced subtitle effects.

Runtime checks in an isolated copy of the world passed for explicit/trailing newlines, paragraph wrapping, text cursor retention, independent clip title, content/layout keyframes, disabling animation, mixed selection modes, per-clip local ticks, content undo/redo, legacy conversion/save/reload and conversion undo. Transformed bounds and displacement-based dragging were checked against their expected geometry. Dedicated surface captures verified text/background alpha and optional images on both sides, with soft and solid shadow variants. Horizontal/vertical property captures were inspected.

Preview, fullscreen playback and actual 20-frame MP4 exports passed with shaders off/on. The shader-enabled checks confirmed an Iris rendering pipeline with Complementary Reimagined. New labels were supplied/reviewed in all 22 locales and verified through runtime language switching; JSON, key parity and formatting checks passed. Follow-up surface checks verified hidden near-zero text alpha, independent background visibility and ordinary opaque text with both pipelines. Native size, original aspect and fit commands were verified before/after legacy conversion; hotbar and boss bar native aspects remain unchanged. The final full Gradle build passed.

Ignored runtime artifacts: `build/hotbar-check/subtitle-verification.txt`, `subtitle-extra-verification.txt`, `subtitle-alpha-verification.txt`, `subtitle-native-verification.txt`, subtitle PNG captures and exported MP4 folders. Final build log: `build/subtitle-complete-build.log`.
