# Outline (Visual): the custom gradient of the Geometry outline — blueprint

> **Status:** **OVG0 ✅ (analysis and decisions), OVG1 ✅ (the data, section 7), OVG2 ✅ (the render, section 8; the shader is not validated here), OVG3 ✅ (the panel, section 9), OVG4 ✅ (tracks, variables and names, section 10), OVG5 ✅ (closure, section 11; in-game verification pending).** All phases implemented. Phases **OVG0–OVG5**; one phase per request.
> Related: [outline-geometry-modifier-blueprint.md](outline-geometry-modifier-blueprint.md) (sections 48 and 49: the data and the shader of the Gradient mode), [outline-modifier-blueprint.md](outline-modifier-blueprint.md) (the Visual outline), [how-to-modifier.md](how-to-modifier.md).

## 1. Problem

The **Geometry** outline (`bbs:outline_geometry`) has a **Gradient** color mode: up to 8 colors (each with color, alpha and position), a count, a transform of the gradient and a number of cycles, an editor widget in its panel (`UIOutlineGradientEditor`), one keyed group of tracks per color, rule variables and a shader that looks the color up. The **Visual** outline (`bbs:outline`) only has a plain color and a **rainbow** (speed, scale, deterministic clock). The author wants the custom gradient in the Visual outline too, for parity between the two modifiers.

## 2. Decisions (agreed)

| # | Decision |
|---|---|
| D-VG1 | **Screen space.** The Visual outline is a post-process on the silhouette (`outline_composite.fsh`): it knows the pixel, not the position in the model. Its rainbow already runs in screen space (`hue = (uv.x * aspect + uv.y) * scale - time * speed`), and so does the new gradient. A gradient that follows the model (space of the form, like Geometry) is a possible later phase, not part of this series. |
| D-VG2 | **What is ported:** the color **editor** (up to 8 colors, positions, count), the **tracks per color** (`gradient_<i>_r/g/b/a/pos`, one subgroup per color, only the added ones shown), the **transform** of the gradient (reduced to what makes sense on the screen, see D-VG4), rule **variables** and the strings in the 22 languages. |
| D-VG3 | **The rainbow is not touched.** It is already adapted to the Visual outline; the series does not migrate it nor change its parameters or its saved data. |
| D-VG4 | **The transform on the screen.** The nine numbers of Geometry (translation, rotation, pivot in the space of the form) become: an **angle** of the axis on the screen, an **offset** along the axis (in cycles, as the translation in heights) and the **cycles** (`gradient_scale`). The pivot has no meaning on a screen axis and is not offered. Final names and ranges are settled in OVG1. |

## 3. Findings (OVG0)

1. **The data and the domain are reusable.** `OutlineGradient` (zero-UI: stops sorted by position, `colorAt(t)` with the repeat and the last-to-first blend, `withOpacity`, `isVisible`) and the keyed parts per color (`GRADIENT_PARTS`, `gradientParamId`, `remapGradientStops`, `gradientCount`) live in the `outlinegeometry` package with nothing specific to cubes. They should be **shared, not copied** (rule "extend, never duplicate"): the neutral piece moves to a package both outlines use, and `OutlineGeometryModifier` keeps its behaviour. The 9-number transform is Geometry-only.
2. **The Visual outline has no color mode.** It has `color_*`, `thickness`, `rainbow`, `rainbow_speed`, `rainbow_scale`, `deterministic`. The rainbow is a held bool. The gradient needs a way to be selected that leaves the rainbow as it is (open question Q-VG1).
3. **The render path is the hard part.** The Visual outline draws the silhouette of each style into a mask with `OutlineColor` and `OutlineStyle = (id, thickness, speed, scale)`; `outline_composite.fsh` then reads the style of the selected pixel (`selectedStyle`, `selectedColor`) and, for a rainbow (`selectedStyle.z >= 0`), replaces the color. Eight colors and eight positions **cannot ride in the mask pixel**. The shader must get them **by style id**: either a small lookup texture (one row per style id: 8 colors, 8 positions, count, angle, offset, cycles) sampled in the composite pass, or uniform arrays indexed by id with a limit of styles that have a gradient. This is the one new mechanism; everything else reuses Geometry (open question Q-VG2).
4. **The editor and the panel.** `UIOutlineGradientEditor` (476 lines) is the widget; `UIOutlineGeometryModifierPanel` mounts it in its own `UISection` and handles the relayout when the count changes and the hiding of the color groups in the timeline (`showsDopeParam`, `dopeLayoutKey` of the type). The widget must be **extracted to a shared package** and parametrised (the Geometry transform grid is not used here), and the Visual panel and type get the same two hooks.
5. **Variables and column.** Every new keyed track is an exposed variable (`OutlineVariables`) and a child row of the package (the column rule of the how-to); the colors and positions already have the naming the Geometry panel uses (`var.gradient_<i>_r`...).
6. **Style equality.** `OutlineStyle` is a record that merges equal styles (two styles that look the same are equal, even over time). The gradient is a new component, **empty outside the gradient mode**, so a style without a gradient is unchanged and merges as before.

## 4. Phases

| Phase | Level | Content | Done when |
|---|---|---|---|
| **OVG0** ✅ | Medium (read-only) | This analysis and the decisions D-VG1 to D-VG4. | The questions of section 5 are answered. |
| **OVG1** ✅ | **Medium** | **Data (domain).** Move `OutlineGradient` and the per-color part naming to a shared package; `OutlineGeometryModifier` keeps working. The Visual outline gets the keyed parameters (`gradient_count`, the colors, positions, angle, offset, cycles) and the way to select the mode (Q-VG1); `OutlineStyle` gets the gradient component. Check `check_outline_gradient_visual.py`. | A check proves the style with and without gradient (equality), the defaults, the range of every number, the sorting, and that the Geometry outline still passes its checks. |
| **OVG2** ✅ | **High** | **Render.** Transport of the gradient by style id to `outline_composite` (Q-VG2), the screen coordinate (axis angle, offset, cycles) and the lookup with the repeat, as `OutlineGradient#colorAt`. The rainbow path is untouched. | A gradient outline draws on a form with and without a shader pack; two styles with different gradients on one screen keep their own; the rainbow still works. |
| **OVG3** ✅ | **High** | **UI.** Extract `UIOutlineGradientEditor` to a shared package; the Visual panel mounts it in a section of its own with the mode selector and the screen transform rows; relayout when the count changes. | The section edits colors, positions and count in the form editor and in a film. |
| **OVG4** ✅ | **High** | **Tracks, variables, strings.** One keyed subgroup per color in the timeline (only the added ones), `showsDopeParam` / `dopeLayoutKey` for the Visual type, rule variables with names and descriptions, the column (`check_formula_column`-style check), a tip on every option, strings in the 22 languages. | A color keyed in a film plays; a rule writes a position; moving a key moves its column; language switch. |
| **OVG5** ✅ | **Low** | **Closure.** Checklist, rows in `how-to-modifier.md` and the README line, table of limits. | Checklist verified. |

## 5. Open questions (answered before OVG1)

- **Q-VG1 (answered: like Geometry, a stored `color_mode`; see section 7). How is the mode selected?** Proposal: a new held bool `gradient` ("Gradient", off by default) that takes precedence over `rainbow` when on, and the rainbow stays exactly as it is (D-VG3). The alternative, a three-state mode (Solid / Rainbow / Gradient) like Geometry's `color_mode`, is cleaner to read but changes how the rainbow is stored.
- **Q-VG2 (decided in OVG2: a float texture of one row per style id, section 8). Transport by style id.** Proposal: a small lookup texture written once per frame with one row per style that has a gradient (reusing the idea of the gradient texture the Geometry pass already has, `OutlineGradientTexture`, if it fits); uniform arrays are simpler but cap the number of gradient styles on screen. To be decided with a look at that class at the start of OVG2.
- **Q-VG3. Names in the UI.** "Gradient" and the transform rows reuse the Geometry strings where the meaning is the same (colors, position, count); the screen angle and offset need new strings.

## 6. Risks and limits

| # | Limit / risk | Note |
|---|---|---|
| L-VG1 | The gradient is in **screen space**: it does not follow the model when it turns or the camera moves (as the rainbow). | D-VG1; a model-space version is a later phase. |
| L-VG2 | The shader is **not validated here** (no GLSL validator; the game reads the program when it loads). | In-game verification per phase, as for Geometry. |
| L-VG3 | A style with a gradient costs a few more samples in the composite pass. | Only styles in the gradient mode; the others take the old path. |
| L-VG4 | Moving `OutlineGradient` to a shared package touches the Geometry outline imports. | Behaviour-preserving; its checks must keep passing. |

## 7. OVG1 — what was built (the data)

- **Q-VG1 decided: a stored `color_mode`, as the Geometry outline.** The Visual outline gets `color_mode` (`OutlineColorMode`: `solid` the default, `gradient`). The rainbow is **not** a value of the mode: it stays the keyed, rule-writable `rainbow` switch it always was, so nothing already saved or keyed changes. The panel (OVG3) will show **one selector of three** (Solid, Rainbow, Gradient): Rainbow sets the switch on, Solid sets it off, Gradient sets the mode; the gradient takes the place of the rainbow when the mode is Gradient (the style then carries no rainbow and no clock).
- **Shared code, not copied.** `OutlineGradient` moved to a new package `modifiers.outlinegradient` (its `fade` is now public there, `OutlineFaceColors.fade` delegates). New `OutlineGradientStops` holds what both outlines had in common: the stored `gradient_count`, the keyed `gradient_<i>_r/g/b/a/pos` (colors from 1, up to 16), the ids, defaults, `stopOf`, `shown`, `getColor` / `setColor`, `remap` and `resolve` (the colors at a tick, keyed or driven by a rule). `OutlineGeometryModifier` now builds its colors with it and keeps its public API (`gradientParamId`, `gradientStopOf`, `gradientPart`, `gradientCount`, `remapGradientStops`, `get/setGradientColor`) as thin delegates, so the panel, the type, the variables and the checks of Geometry did not change.
- **Visual data.** `OutlineModifier`: `color_mode`, `gradientStops`, and the keyed `gradient_angle` (degrees, 0 left to right, 90 bottom to top), `gradient_offset` (cycles) and `gradient_scale` (0 to 100; half cycles, as in Geometry, so 1 shows two colors once). `style(...)` resolves them only in the gradient mode. `OutlineScreenGradient` (colors with their cycles, angle, offset, `active`) is the new component of `OutlineStyle`; a plain style carries `OutlineScreenGradient.NONE`, so styles that look the same stay equal and merge as before. `withOpacity` fades the colors; `isVisible` looks at the colors of a gradient.
- **Not done on purpose (later phases).** The new values are **not** in `getAnimatableParams`, the dope tracks or the exposed variables yet: that, with the names, descriptions and strings, is OVG4. Nothing draws the gradient (OVG2) and the panel has no section (OVG3).
- **Check:** `python tools/check_outline_visual_gradient.py` (`OutlineVisualGradientCheck`): the ids and defaults, the count and its range, color storage and remap, the mode by id, the equality of styles with and without gradient (the rainbow switch does not matter in the gradient mode), the angle / offset / cycles, a non-finite angle, the opacity, a transparent gradient being invisible, and that the Geometry outline keeps its ids and parts through the shared stops. All 73 checks pass, among them the Geometry, Outline, render-layers and contract ones.

## 8. OVG2 — what was built (the render)

- **Transport (Q-VG2): a float texture, one row per style id.** `OutlineGradientRows` (client, `forms/renderers/outline`) keeps one `RGBA32F` texture and writes it again each frame that has a gradient style (nothing is uploaded otherwise: the slot is filled with the mask texture). Row `id - 1`; a row is 34 texels of four floats: the axis (`cos`, `sin` of the angle), the cycles and the offset; the count of colors; the 16 colors (rgba, with their own alpha); the 16 positions (in the red). Floats keep the positions exact and let the shader do the same lookup as `OutlineGradient#colorAt` with up to 16 colors (the Geometry program has 8 uniforms; this one has no such limit). `OutlineView#addGroup` takes the gradient of the style, so the extra ids a render-layer shell gets (`idOf`) carry it too; `reset` and `close` clear and free it.
- **Which style is a gradient.** The mask already carries `OutlineStyle = (id, thickness, speed, scale)` per pixel. A gradient entry sends the **speed -2** (a plain color -1, a rainbow its speed >= 0), so the composition tells the three apart with no new mask channel. Its mask color is white with the opacity of the draw: the alpha of the gradient is in its colors (already faded for a copy by `OutlineStyle#withOpacity`), and the alpha of the mask color is only the opacity of the draw (a translucent bone of a mob), so the two are multiplied once.
- **The shader** (`outline_composite.fsh`, new `Sampler6` in the program definition): `gradientColor(row, uv, aspect)`. The coordinate is the position along the axis, 0 to 1 across the **whole screen** along it (so the colors always span the picture whatever the angle), times the cycles, plus the offset, then `fract`; between two colors it mixes, before the first and after the last it mixes through the wrap, as `colorAt`. 0 degrees runs left to right, 90 bottom to top. The rainbow branch is untouched.
- **Check:** `check_outline_visual_gradient.py` now also guards the layout between the renderer and the shader (colors from texel 2, positions after the last color, `Sampler6`, the -2 marker).

**Not verified, and the shader is not validated here (no GLSL validator; the game reads the program when it loads):** that the program links with `Sampler6`; the gradient on a form (nothing in the UI turns the mode on until OVG3: edit `color_mode` to `gradient` in the saved data to try it); two outlines with different gradients on one screen; a gradient and a rainbow outline together; a translucent copy; the direction of the angle (if 90 runs top to bottom on screen, flip the sign in `outline_composite.fsh`); that a float texture bound to the seventh slot does not disturb the Iris / Sodium paths.

**Limits.** (L-VG5) The gradient spans the screen, not the form: two forms far apart on the screen see different parts of it. (L-VG6) Up to 16 colors, as the data. (L-VG7) The gradient of an outline of a **mob** or any other style that reaches the composition goes the same way (it is one pass); a style that is drawn by another route (the Geometry shells) is not affected.

## 9. OVG3 — what was built (the panel)

- **The editor of the colors is shared.** `UIOutlineGradientEditor` of the Geometry panel was split: the bar with its colors as handles, the picked color and its position, adding and removing colors with their keys moving as one undo step, and the remembered pick are now `UIOutlineGradientColors` (client, `modifiers/types/outlinegradient`), written against `OutlineGradientStops` and a small `Host` interface (trackpad, read, sink, relayout, write channels) that each panel implements. The Geometry editor keeps only what is its own (the scale and the grid of the transform) and delegates the colors; its behaviour did not change.
- **The Visual panel.** The rainbow switch row is replaced by a **Color mode** selector of three (Solid, Rainbow, Gradient), as in Geometry (the labels reuse the ones of Geometry): Gradient sets the stored `color_mode`; Solid and Rainbow set it to solid and turn the keyed `rainbow` switch off or on (keyed at the playhead in a film, as the toggle did), so what was keyed before still plays. A new foldable section **Gradient** (folded by default) holds the colors editor, the scale, the **angle** and the **offset**. The rainbow rows (speed, scale, clock) stay in the main section.
- **Strings.** Eight keys under `outline.*`: the selector (`mode`, `tip.mode`), the rows (`gradient_row.scale/angle/offset`) and the tips of the scale, angle and offset. The colors and positions reuse the tips of the Geometry gradient. **They are written in English and Spanish only**, as the strings of the whole Outline (Geometry) series are (the other languages fall back to English); the 22-language pass is left for the closure.
- **No code of the render or the data changed.** All 73 checks pass.

**Not verified in game:** the selector and its three choices in the form editor and in a film (keying the rainbow with it, the undo), the Gradient section opening and the relayout when the count of colors changes, the bar, adding and removing a color with a keyed track, that the angle and the offset write, and that the section looks the same in the Geometry panel as before the split.

**Not yet (OVG4).** The new values are not declared as tracks of the type nor as variables of the rules. In a film the panel still writes them as keys at the playhead (the sink makes the channel of any keyable value), and they play, but **no track shows them in the timeline** and the column of the package does not know them (moving or deleting the parent key leaves them). Until OVG4, edit the gradient in the form editor (stored values) or accept those hidden keys; that phase adds the tracks, the groups per color, the variables, the names and the descriptions.

## 10. OVG4 — what was built (tracks, variables, names)

- **Tracks.** `OutlineModifierType` declares the 80 tracks of the colors (`gradient_<i>_r/g/b/a/pos`, up to 16 colors) and the three of the transform (`gradient_scale`, `gradient_angle`, `gradient_offset`) as animatable and as **child rows of the package** (the column rule of the how-to). The nine tracks the outline always had keep their order and stay flat; only the gradient is grouped: one **subgroup per color** and one **Gradient** subgroup for the transform (`getDopeParamGroups`). `showsDopeParam` shows only the colors the gradient has and `dopeLayoutKey` is the count, so the timeline rebuilds when it changes, exactly as in Geometry. This closes the gap of OVG3: a key written by the panel now has a row, and moves, is copied and is deleted with its parent key.
- **Variables.** Every new track is an exposed variable (`OutlineVariables.GRADIENT`), so a Variables rule can write a color, a position, the scale, the angle or the offset. The colors are the ones of the Geometry outline (same ids, same meaning), so they **share its names and descriptions**; the scale, the angle and the offset have their own (`var.outline.gradient_scale/angle/offset` and their descriptions).
- **Names of the tracks** (`OutlineModifierClientDescriptor`): the channel inside its color's group (Red, Green, Blue, Alpha, Position), the group of a color (`Color n`, as Geometry), the group of the transform (Gradient) and the labels Scale, Angle and Offset. No new key was needed for them.
- **Strings.** Six keys (`var.outline.gradient_scale/angle/offset` and their descriptions), **English and Spanish only**, as in OVG3 (the other languages fall back to English).
- **Check:** `check_outline_visual_gradient.py` now also covers the tracks (child rows, animatable, the old nine in place, the groups, hiding by count and the layout key, variables) and the column against the real type (a key of a color seeds its parent; moving the parent moves it). All 73 checks pass, among them the contract one.

**Not verified in game:** the subgroups per color in the timeline and their folding, adding or removing a color in a film (the groups appearing and going), keying a color / position / angle, a rule on a position, moving and copying the parent key with its colors.

**Not done (OVG5).** Closure: the checklist, the rows in `how-to-modifier.md`, the table of limits, and the pass of the strings of the series over the 22 languages if wanted.

## 11. OVG5 — closure

**Verification list, by what proves each item.**

| # | Item | Proof |
|---|---|---|
| 1 | The ids, defaults, count, remap and range of the colors, shared with Geometry | `check_outline_visual_gradient.py` ✅ |
| 2 | Style with and without gradient: equality, rainbow switch ignored in the gradient mode, opacity, invisible when transparent | same ✅ |
| 3 | The Geometry outline keeps its ids, parts and colors through the shared stops | same ✅ and `check_outline_geometry.py` ✅ |
| 4 | Tracks as child rows, groups per color, hiding by count, variables, the column | same ✅ |
| 5 | The layout the renderer writes is the one the shader reads | same ✅ (a text guard) |
| 6 | The shader links and draws the gradient (angle, offset, cycles, repeat, several styles, with a rainbow, a translucent copy, Iris / Sodium) | **in game ✅** (verified by the author, 2026-11-23) |
| 7 | The panel: selector, section, bar, adding / removing colors, relayout, Geometry panel unchanged | **in game ✅** (verified by the author, 2026-11-23) |
| 8 | The timeline: subgroups, folding, keying, a rule on a position, moving / copying the parent key | **in game ✅** (verified by the author, 2026-11-23) |
| 9 | Save and reload, undo, language switch | **in game ✅** (verified by the author, 2026-11-23) (the strings of the series are in the 22 languages; parity 100%) |

**In-game verification for the user.** (1) Add an Outline (Visual), choose **Gradient** in the color mode and open the Gradient section: see the colors run across the screen; add and move colors in the bar. (2) Change the angle (if 90 runs top to bottom, flip the sign of the axis in `outline_composite.fsh`), the offset and the scale; animate the offset from 0 to 1. (3) Two outlines with different gradients, one with a rainbow, a translucent copy. (4) In a film: key a color and a position, see the subgroups, fold them, add and remove a color, write a position with a rule, move the parent key. (5) The Geometry outline gradient as before. (6) Save, reload, undo, change the language.

**Table of limits.**

| # | Limit | Where |
|---|---|---|
| L-VG1 | The gradient is in screen space: it does not follow the model (as the rainbow). A model-space version is a later phase | §6 |
| L-VG2 | The shader is not validated here; the game reads the program when it loads | §6 |
| L-VG3 | A gradient style costs a few more samples in the composition pass | §6 |
| L-VG4 | `OutlineGradient` moved to a shared package; Geometry keeps its API as delegates | §6, §7 |
| L-VG5 | The gradient spans the whole screen along its axis: two forms far apart see different parts of it | §8 |
| L-VG6 | Up to 16 colors (the Geometry shader has eight uniforms; this program reads them from a table) | §8 |
| L-VG7 | The mode is stored and the rainbow stays the keyed switch: a rule can write the switch but not the mode | §7 |
| L-VG8 | The strings of the series are in the 22 languages (done after the tests; the texts of the angle, the offset and the scale speak of the form, not the screen). The Geometry-only strings (its transform rows, tips and variables, about 40) are still English outside English and Spanish | §9, §10 |

## 12. The gradient lies on the form (after the first tests)

- **Change.** The gradient no longer spans the whole screen: it lies on the **box of the model of the form** (`ModelColorBounds`, the geometry of the model alone, so the body parts attached to the form do not make it taller, as in Geometry). `OutlineGradientFrame` projects the eight corners of that box to the screen with the matrices the mask program gets (projection x model view x the stack of the model); `OutlineGradientRows` carries them in the row of the style (a flag and eight (u, v) texels, after the positions); the shader measures them along the axis and runs the coordinate from the bottom of that extent to its top, so the colors repeat beyond it. The shells of other render layers take the frame of their entry.
- **Defaults** are now as Geometry: angle 90 and scale 1 (once over the form). They were 90 and 6 while the gradient was measured against the screen.
- **Falls back to the screen** (the old behaviour) when the form gives no frame: a form that is not a model (no box), or a corner of the box behind the camera.
- **Limits.** (L-VG9) The frame is the projection of the box at rest, so it follows the form and the camera but not an animation that moves limbs out of it (as Geometry's box). (L-VG10) Only the owner's own model gives a frame; a form attached to the owner draws with the screen fallback. (L-VG11) Not verified in game, and the shader and the matrices are not validated here: if the gradient is displaced or flipped, check the composition of the matrices in `OutlineGradientFrame` and the sign of the axis in the shader. L-VG1 and L-VG5 are replaced by this section for the forms that give a frame.

**Adjustment (a shift against Geometry).** The frame is now the **center line** of the box (its bottom center and its top center on the screen), not the eight corners: the corners spread with the perspective, so the extent measured along the axis was larger than the height of the form and the colors did not land where Geometry puts them. The row of the table has two texels for the frame instead of eight. The cause of the shift was **not reproduced here** (no game); if the colors are still displaced, the next suspects are that the form gave no frame (the screen fallback shows the colors across the whole screen, so a form in the middle sees the middle of the gradient) and the composition of the matrices in `OutlineGradientFrame`.
