# Subtitle screen clip

Subtitles share the screen clip placement editor with images, video, hotbar and boss bars. Position, screen reference, anchors, three rotation axes, width/height and opacity affect ordinary placement. Width and height are percentages of the authored 960 by 540 reference frame; offsets use its logical pixels. The reference frame fits inside the output with one uniform scale. Wider formats extend the logical canvas horizontally; portrait and square formats extend it vertically. Switching from landscape to Shorts preserves overlay proportions without changing stored sizes or animation curves. Screen-reference anchors still follow the actual output edges and center. Native-size, original-aspect, fit and placement edits use the same reference frame. This retains the former 1080p coordinate reference; older files do not record their authoring resolution, so offsets authored at other resolutions may need adjustment. The default native surface is 480 by 100 canvas units, centered near the bottom of the screen.

## Content and editing

The text field is separate from the timeline clip title. It supports multiple lines and colored text syntax. Maximum width wraps each paragraph independently; zero disables automatic wrapping while preserving explicit line breaks. Text alignment ranges from zero (left) through one half (center) to one (right). Text size, line height, text color/shadow, background color/padding, outer shadow and an optional left/right image are independently editable.

The content surface expands when text or an image needs more room, so its content is not truncated or shrunk to fit the authored frame. The authored screen dimensions define its base scale. Text is rasterized at intrinsic size and scaled during composition, keeping glyph positions and raster dimensions stable while text size is animated. Background padding encompasses the combined text/image content. Text and background retain independent alpha; envelope and placement opacity fade the whole composite once.

The old entrance/exit transform is retained as compatibility data, without a property subsection. It is blended toward identity as the envelope reaches full visibility. Ordinary placement transforms remain active at full visibility.

Placement and content have independent animation toggles. Their channels use the clip-local tick, preserve curves when disabled, and snapshot the currently displayed value into static properties. The keyframe editor uses the same semantic groups and track presentation registry as other screen clips. Property and gizmo edits share selection and undo bindings. UISections retain the usual expansion preferences in horizontal and vertical editors.

## Compatibility

Old subtitle data retains all its serialized fields. On full legacy load, the former title and visual properties populate the new content group; the old pixel placement and natural text/image sizing remain active. Editing placement or enabling placement keyframes converts its currently rendered dimensions into the shared layout. The converted native surface dimensions are stored with the clip so save/reload does not change its text scale. The old transition transform stays in its original serialized path.

New films store content and layout explicitly. Changing the clip name does not change subtitle text. No legacy CML implementation was copied and no Gradle configuration is changed.

## Rendering boundaries

`SubtitleContent` owns static/animated data without Minecraft imports. `SubtitleTextLayout` measures paragraphs and resolves images in the client adapter. `UISubtitleRenderer` paints that layout into a bounded, dedicated surface, composes the transition and ordinary placement, and restores graphics state through `HudRenderScope`. The compositor uses premultiplied surface colors and accumulated alpha.

`ScreenOverlayRenderer` orders subtitles together with image/video/HUD frames. Preview, fullscreen and export consume the same sampled content. Placement uses `ImageOverlayPlaceable`; there is no independent subtitle sizing implementation. Rendered placement bounds include rotation and transition transforms.

Validation results are recorded in [the completed implementation plan](plans/subtitle-clip-plan.md), including preview, fullscreen, MP4 export and shader-enabled checks.
