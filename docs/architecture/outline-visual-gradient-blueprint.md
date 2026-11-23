# Outline (Visual): the custom gradient of the Geometry outline — blueprint

> **Status:** **OVG0 ✅ (analysis and decisions), OVG1 ✅ (the data, section 7; not seen in game: nothing is drawn yet).** OVG2 onwards not implemented. Phases **OVG0–OVG5**; one phase per request.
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
| **OVG2** ⬜ | **High** | **Render.** Transport of the gradient by style id to `outline_composite` (Q-VG2), the screen coordinate (axis angle, offset, cycles) and the lookup with the repeat, as `OutlineGradient#colorAt`. The rainbow path is untouched. | A gradient outline draws on a form with and without a shader pack; two styles with different gradients on one screen keep their own; the rainbow still works. |
| **OVG3** ⬜ | **High** | **UI.** Extract `UIOutlineGradientEditor` to a shared package; the Visual panel mounts it in a section of its own with the mode selector and the screen transform rows; relayout when the count changes. | The section edits colors, positions and count in the form editor and in a film. |
| **OVG4** ⬜ | **High** | **Tracks, variables, strings.** One keyed subgroup per color in the timeline (only the added ones), `showsDopeParam` / `dopeLayoutKey` for the Visual type, rule variables with names and descriptions, the column (`check_formula_column`-style check), a tip on every option, strings in the 22 languages. | A color keyed in a film plays; a rule writes a position; moving a key moves its column; language switch. |
| **OVG5** ⬜ | **Low** | **Closure.** Checklist, rows in `how-to-modifier.md` and the README line, table of limits. | Checklist verified. |

## 5. Open questions (answered before OVG1)

- **Q-VG1 (answered: like Geometry, a stored `color_mode`; see section 7). How is the mode selected?** Proposal: a new held bool `gradient` ("Gradient", off by default) that takes precedence over `rainbow` when on, and the rainbow stays exactly as it is (D-VG3). The alternative, a three-state mode (Solid / Rainbow / Gradient) like Geometry's `color_mode`, is cleaner to read but changes how the rainbow is stored.
- **Q-VG2 (left to the implementer; decided at the start of OVG2). Transport by style id.** Proposal: a small lookup texture written once per frame with one row per style that has a gradient (reusing the idea of the gradient texture the Geometry pass already has, `OutlineGradientTexture`, if it fits); uniform arrays are simpler but cap the number of gradient styles on screen. To be decided with a look at that class at the start of OVG2.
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
