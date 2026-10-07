# Boss bar / HUD clip

The `bbs:boss_bar` camera clip is an authored screen overlay. Add it through the camera clip menu, select it, and edit its bar, title, transform, opacity and keyframe sections. Multiple clips have independent content and follow timeline layer order alongside image, video and Hotbar overlays.

## Content and placement

- Progress displays 0–100% and is stored as 0–1.
- Seven vanilla palettes remain available in the saved data and animation tracks. The bar properties expose boss presets and a custom color picker.
- Continuous style or 6, 10, 12 and 20 segments.
- Editing the custom RGBA tint automatically selects the white palette as its neutral base.
- Appearance presets for the Ender Dragon (pink) and Wither (purple) apply the vanilla continuous style and neutral tint. They retain the authored title, progress and layout.
- Editable title, RGBA text color, shadow and text size. Long titles shrink to fit the bar width.
- Position, size, rotation, anchor, window reference and opacity use the shared overlay controls and gizmo. Native size and proportional sizing are available.

The vanilla bar is 182×5 pixels. Its stable 182×48 transparent surface reserves room for enlarged titles, so changing text does not change gizmo bounds. The default places the surface at the top center with a 12-pixel offset in the existing overlay coordinate space. X/Y are overlay pixel offsets; width/height are percentages of the canvas. The title is empty until entered by the user. Bars are positioned independently rather than automatically stacked.

## Animation

Layout and content animation are separate switches. Enabling them seeds empty channels from the fixed values. Editing animated properties inserts keys at each selected clip's local cursor; editing fixed properties changes their stored values. Disabling animation captures the current sampled value while retaining curves for reuse.

Text, palette, segment style and shadow hold their values between keys. Progress, tint, text color, text size and transforms interpolate. Clip envelopes multiply overlay opacity. Keyframe tracks have semantic groups and colors; properties support multi-selection and undo/redo. Property sections retain their expansion preferences through the shared `UISection` system.

## Architecture

- `BossBarClip` and `BossBarContent` contain Value-backed data, deterministic sampling and context-local frame collection without Minecraft imports. Frames retain clip-local time and sample current content when drawn, so paused/manual-camera previews respond to edits.
- `HudLayout`, `HudProperty` and `HudOverlayClip` share the HUD data contract with Hotbar while retaining existing Hotbar serialized paths.
- `UIHudLayout` and `HudPropertyBinding` share transform controls and clip-local content editing; `UIBossBarClip` composes the specialized bar/title controls.
- `HudSurfaceRenderer` and `HudRenderScope` provide scoped offscreen composition. `BossBarRenderer` uses vanilla sprites and text; notch transparency accumulates over the underlying bar rather than replacing its alpha. `ScreenOverlayRenderer` orders HUD and media layers in the existing preview/playback/export pipeline.
- `BossBarTracks` registers timeline metadata. All built-in labels resolve through `UIKeys` and the 22 supported locale files.

This clip does not attach to a live boss entity or import legacy CML 2.x BossBar files. Those require separate capture/import contracts.
