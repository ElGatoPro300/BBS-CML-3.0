# Modifier inspector UI (ideas from the particle editor) — blueprint

> **Status:** **Signed off as written (2026-12-03), P-A to P-D as recommended. **All phases implemented (MI1–MI7 ✅); in-game verification pending** (checklist in section 8).** Phases **MI1–MI7**, one per request. Written from a read of the code of both editors; neither was looked at in game.
> Related: [how-to-modifier.md](how-to-modifier.md) (authoring contract of the modifier panels), [code-organization.md](code-organization.md) (shared widgets, no god objects), [modifiers-core-blueprint.md](modifiers-core-blueprint.md).

## 1. Problem

The inspector of a modifier (the panel shown when a key of a modifier track is selected in the timeline, and the same panel in the form editor) is built from `UI.labelRow` rows, `UICirculate` buttons for every choice and `plain()` sections. It works, but:

- **Choices are hidden.** About 20 `UICirculate` buttons in `modifiers/types/` and no `UIIcons` at all: the user has to click through a choice to see its options.
- **Axes are not marked the same way everywhere.** Array colors its X/Y/Z inline (`UIArrayModifierPanel` lines 110–112), the transform grids color them, the origin of Texture Transition does not (`UITransitionTextureModifierPanel#origin`, only a tooltip).
- **Expressions are flat.** A keyed value driven by an expression is drawn by `TrackpadSliderRenderer` in one colour (`EXPRESSION_COLOR`, red on an issue). `UIFormulaBox` (Math / Replace) is a plain textbox.
- **Rows that do nothing stay on screen.** Outline shows the rainbow speed and scale in Solid and Gradient modes; Glint shows the rainbow speed with the rainbow off.
- **Long sections.** The "style" section of Glint has 11 rows in one block.
- **Nothing says where the keys are.** A section looks the same whether its values are keyed or not.

## 2. Idea

Take the patterns that make the particle editor easy to read and apply them to the modifier inspectors, **through shared helpers**, not per panel:

| Particle editor pattern | Where it lives | Use in the modifiers |
|---|---|---|
| Mode as an icon strip, label left, strip right | `UIParticleSchemeModeSection`, `UIIconStrip#labelRow` | Short choices (MI2) |
| Axis icon and colour bar per X/Y/Z field | `UIMolangExpression#icon / barColor` | Every loose X/Y/Z triple (MI1) |
| Syntax-coloured expression shown in the field | `UIMolangExpression#renderCode`, `MolangSyntaxHighlighter` | Keyed expressions and formulas (MI5) |
| Fields of other modes removed | `fillData()` of the shape, motion and lighting sections | Mode-dependent rows (MI3) |
| Short sections by topic | `UIParticleScheme*Section` | Split long sections (MI4) |

Plus one thing the framework already has and the modifiers do not use: `UISection#accent(color, badge)` (settings overlay, film effects), to mark the sections that hold keys (MI6).

**Not taken:** the timer-based snapshot undo of the particle editor (the modifiers already group undo through the sink), and the MoLang dock panel (modifier expressions are edited in place).

## 3. Decisions (to sign off)

| # | Decision |
|---|---|
| D-M1 | **Shared panels.** The inspector panel is the same in the timeline and in the form editor, so MI1–MI5 change both. MI6 only shows in the timeline (it needs the sink). This is the reading of "only the UI of the modifiers": no other editor changes, except where a framework widget gets an opt-in hook (MI5). |
| D-M2 | **Icon strip only when it reads better.** A choice becomes a strip when it has **≤ 5 options** and **each option has an icon that means it**. Abstract or long lists stay `UICirculate` (Glint blend: 8 modes; Outline Geometry texture mode: 6; PBR formats: names, not pictures). |
| D-M3 | **Same data path.** A strip writes and reads exactly what the button did (`readChoice` / `writeFloat` for keyed choices, the stored value otherwise). No parameter, id or saved value changes; films and forms load as they are. |
| D-M4 | **Hide or dim.** A row that the current mode does not use is **removed** when the mode is stored, and **dimmed (disabled, with a tooltip)** when the mode is keyed, so the panel does not change height while the playhead moves between keys of different modes. |
| D-M5 | **No new setting.** Every change is the new look; nothing is behind an option. |
| D-M6 | **Strings.** Tooltips of the strips reuse the label keys of the buttons they replace. New keys (MI3 tooltip, MI4 section titles) go in the 22 languages in the same phase, with `python tools/organize_lang.py --parity`. |

## 4. Findings that shape the design

1. **`UIIcons` is a drop-in for `UICirculate`.** Same `getValue` / `setValue`, a tooltip per item (`add(Icon, IKey)`), and `UIIconStrip#labelRow(IKey)` already builds the "label left, strip right at its preferred width" row.
2. **Choices in the modifier panels** (from the code):

   | Panel | Choice | Options | Proposed |
   |---|---|---|---|
   | Outline | mode | solid / rainbow / gradient | strip: `COLOR`, `SPHERE`*, `FADING` |
   | Outline Geometry | color mode | solid / faces / rainbow / gradient | strip: `COLOR`, `SHAPES`, `SPHERE`*, `FADING` |
   | Outline Geometry | texture mode | 6 | stays |
   | Glint | blend | 8 | stays |
   | Glint | mapping | form / UV | strip: `MORPH`, `IMAGE` |
   | Color Tint | mode | multiply / add / replace | strip: `REMOVE`*, `ADD`, `EXCHANGE` |
   | Color Alpha | mode | multiply / replace | strip, same icons |
   | Color Mask | shape | box / ellipsoid / triangle / texture | strip: `SQUARE`, `SPHERE`, `TRIANGLE`, `IMAGE` |
   | Color Mask | op | union / intersect / subtract | strip: `ADD`, `FILTER`*, `REMOVE` |
   | Color Mask | space | form / model / world / replay | strip: `MORPH`, `SPACE_LOCAL`, `SPACE_GLOBAL`, `FILM` |
   | Material | culling | model / on / off | strip: `MORPH`, `VISIBLE`, `INVISIBLE` |
   | Material | format | LabPBR / SEUS | stays |
   | Array | fit type | count / length | strip: `LIST`, `SCALE` |
   | Array | space | local / world | strip: `SPACE_LOCAL`, `SPACE_GLOBAL` |
   | Array | object mode | form / members | strip: `MORPH`, `LIMB` |
   | Trail | spacing | time / distance | strip: `TIME`, `SCALE`* |
   | Trail | anchor | world / follow position / follow rotation / follow all | strip: `GLOBE`, `MOVE_TO`, `REFRESH`, `ALL_DIRECTIONS` |
   | Trail | freeze mode | full / position | strip: `SNOWFLAKE`, `MOVE_TO` |
   | Texture Transition | mode | off / color / pixel dissolve / dissipation | strip: `DISABLED`, `COLOR`, `CHECKBOARD`, `PARTICLE` |
   | Texture Transition | PBR format | labpbr / seuspbr / both | stays |
   | Texture Transition | origin source | numbers / replay | strip: `POINTER`, `FILM` |

   *Weak icons*; the final choice is P-A. Every name above exists in `Icons`.
3. **Axis colouring is duplicated.** Three places set `textbox.setColor(RED/GREEN/BLUE)` by hand (`UIArrayModifierPanel`, `UIOutlineTransformGrid`, `UIOverlayTransformGrid`); the Transition origin has none.
4. **Expressions in a trackpad.** `TrackpadExpressionSupport#getText` gives the text and `TrackpadSliderRenderer` draws it in one colour. The trackpad expression is used **only** by `UIModifierPanel#wireAnimatableTrackpad` and `UIModifierReplayBindingRow`, so an opt-in hook on the trackpad touches nothing else.
5. **The grammar is not MoLang.** Modifier formulas compile with `ModifierMathBuilder` (extends `TimelineMathBuilder`; adds `ease`, `rand`, the `var.*` namespace and timeline variables, drops non-deterministic functions). `MolangSyntaxHighlighter` cannot be reused as it is; a `ModifierFormulaHighlighter extends BaseSyntaxHighlighter` takes its keyword sets **from the builder** (functions, built-in variables) so it never drifts. `UITextbox` has no highlighter (only `UITextEditor`), so `UIFormulaBox` needs its own render of the segments while not focused.
6. **Knowing what is keyed.** `ModifierAnimatableSink#getMaps()` gives the keyframe maps of the modifier; `wireAnimatableTrackpad` knows the `paramId` of each trackpad. A small registry (widget → param id) filled by the wiring helpers lets a section count its keyed parameters without each panel listing them.
7. **`UISection#accent` takes a fixed badge.** It is set once (`accent(color, count)`); a live count needs a setter that only changes the number.

## 5. Design

All of it is **adapter / UI** (`src/client`); no domain change, no saved data change.

- **`ModifierAxisFields`** (`modifiers/ui/panel/`, MI1): `tint(UITrackpad x, UITrackpad y, UITrackpad z)` sets the axis colours (tooltips stay with each field, see "MI1 as built"). Replaces the three hand-written copies and is used by the Transition origin.
- **`UIModifierChoiceStrip`** (`modifiers/ui/panel/`, MI2): a `UIIcons` with `option(Icon, IKey)`; the panels keep their own callbacks, so keyed and stored writes are unchanged (see "MI2 as built").
- **Mode visibility** (MI3): `ModifierModeRows` (one per panel) lays a section out again without the rows a stored mode does not use and dims the label of the rows a keyed mode does not use; whole sections go through `UIModifierPanel#showsTypeControl` / `remountTypeControls()` (see "MI3 as built").
- **Sections** (MI4): new `stateId`s for the split sections (`glint.color`, `glint.motion`, `glint.options`...); old saved states are simply unused.
- **`ModifierFormulaHighlighter`** and an **opt-in `TrackpadExpressionSupport#highlighter(...)`** (MI5): when set, `TrackpadSliderRenderer` draws the cached segments (as `UIMolangExpression#renderCode` does) instead of one colour; the issue state still turns it red. `UIFormulaBox` draws the segments while unfocused.
- **Key markers** (MI6): `UIModifierPanel` records `paramId` per wired widget; `UIModifierSections.section(...)` returns a section that, in the timeline (sink present), counts the params of its rows that have keys and shows `accent(primary, count)`; no accent when the count is 0 or in the form editor. `UISection` gets `badge(int)`.

## 6. Phases

One phase per request; each compiles (`compileClientJava`), keeps the import order (`python tools/organize_imports.py`) and is checked before the next. Level: **L** low / **M** medium / **H** high.

| Phase | Level | Claude effort | Content | Done when |
|---|---|---|---|---|
| **MI1** ✅ | **L** | low | `ModifierAxisFields`; Array, both transform grids and the Transition origin use it. No new strings. | Every X/Y/Z triple of a modifier is red / green / blue with its axis tooltip, and the three copies are gone. |
| **MI2** ✅ | **M** | medium | `ModifierChoiceStrip`; the choices of finding 2 marked "strip" move to it, in the icons signed off in P-A. Tooltips reuse the existing keys. | Each listed choice shows all its options; keyed choices still key, stored ones still store; a film and a form saved before load the same. |
| **MI3** ✅ | **M** | medium | Mode-dependent rows (D-M4) for Outline, Outline Geometry, Glint, Array, Trail and Texture Transition, after confirming in the code which row each mode uses (list written in "MI3 as built"). One new key in 22 languages. | Switching a stored mode removes the rows it does not use; a keyed mode dims them without changing the panel height. |
| **MI4** ✅ | **L** | low | Split Glint "style" into Color / Motion / Options; review Outline Geometry, Trail and Array and split any section over ~7 rows. New titles in 22 languages. | No modifier section has more than ~7 rows; open/closed state is remembered per new section. |
| **MI5** ✅ | **M** | medium | `ModifierFormulaHighlighter` from `ModifierMathBuilder`; opt-in highlighter on the trackpad expression; `UIFormulaBox` coloured while unfocused. | A keyed expression and a Math / Replace formula show coloured functions, variables and numbers; an invalid one is still red; no trackpad outside the modifiers changes. |
| **MI6** ✅ | **M** | medium | Widget → param registry, `UISection#badge(int)`, live accent and count on the sections in the timeline. | A section with keyed params shows a coloured header and their number; adding or removing a key updates it; the form editor shows no marker. |
| **MI7** ✅ | **L** | low | Closure: `how-to-modifier.md` (use the strip, the axis helper and `refreshModeRows` in new panels), README row, in-game checklist (section 8). | Docs updated; the checklist is ready for the user. |

### MI1 as built

- `modifiers/ui/panel/ModifierAxisFields`: `color(axis)`, `tint(pad, axis)` and `tint(x, y, z)`; red, green, blue from `Colors`, cycling past Z.
- Used by the relative and constant offsets of Array, the nine pads of `UIOutlineTransformGrid` (its own colour table is gone), the second rotation of `UIOverlayTransformGrid` and the **origin of Texture Transition** (new: it had no colours), tinted once in the constructor.
- **Tooltips not touched:** the fields already carry their own description (the origin names its parameter, the outline grid its row, the overlay grid "second rotation (X)"); replacing them with a bare "X" would lose information. The colour gives the axis.
- No strings, no saved data. `compileClientJava` passes; not seen in game.

### MI2 as built

- `modifiers/ui/panel/UIModifierChoiceStrip extends UIIcons`: `option(Icon, IKey)` adds an option; same `getValue` / `setValue` / callback as the `UICirculate` it replaces, so **every panel keeps its own write** (sink or stored) and nothing about saved data changes. The planned helper that also wired the sink was dropped: the panels already differ in how they write (stored only, keyed float, the replay check of Color Mask), and moving that into the strip would have changed behaviour for no gain.
- **Tooltips:** a strip only shows the tooltip of the hovered option. `tooltip(...)` on the strip is kept as the description of the choice and shown under the name of each option (`"%s

%s"`), so the existing `.tooltip(...)` calls of the panels work unchanged and no tip is lost.
- **Strips (icons of the signed-off table):** Outline mode; Outline Geometry color mode; Glint mapping; Color Tint and Color Alpha mode; Color Mask shape, op and space; Material culling; Array fit type, space and object mode; Trail spacing, anchor and freeze mode; Texture Transition mode and origin source.
- **Kept as buttons:** Glint blend, Outline Geometry texture mode, Material format, Texture Transition PBR format (D-M2).
- Layout unchanged: the strip sits in the value column of `UI.labelRow` (90 px, at most 4 icons of 20 px), pinned right as in the particle editor. Texture Transition got a `strip(...)` beside its `choice(...)` and a shared `writeChoice(...)`.
- No strings. `compileClientJava` passes; not seen in game (icons and tooltips to check there).

### MI3 as built

- **`modifiers/ui/panel/ModifierModeRows`** (an instance per panel, no static state): `layout(section, order, shown)` puts the rows of a section back in order without the refused ones and says whether anything changed (the inspector is laid out again only then, not on every fill); `dim(dimmed, rows...)` turns the label of a `labelRow`, a toggle or a section title grey with the tooltip "not used in the current mode" and gives back the colour and tooltip it had.
- **Dimmed, not locked.** D-M4 said "disabled"; a disabled control shows the lock and cannot be edited, but with a keyed mode the value still matters at the keys where the mode is on. So only the label is dimmed and the control stays editable.
- **Whole sections:** `UIModifierPanel#showsTypeControl(UIElement)` (default true) is asked by `ModifierPanelScopeChrome` when it mounts the type controls, and `remountTypeControls()` mounts them again keeping the scroll. Only called when the shown set changes.
- **`UISection`** draws its title in `title.color` instead of a fixed white (white by default, so nothing else changes).
- **Rules (read from the renderers):**

  | Panel | Mode | Stored / keyed | Rows |
  |---|---|---|---|
  | Outline | gradient | stored | gradient section only in gradient; color and rainbow rows left out in gradient |
  | Outline | rainbow switch | keyed | rainbow speed, rainbow scale, deterministic: dimmed when off in a film, left out in the form editor |
  | Outline Geometry | color mode | stored | rainbow, faces and gradient sections only in their mode; the main color stays (its alpha is the opacity in every mode) |
  | Glint | rainbow switch | keyed | rainbow speed, as the Outline rainbow |
  | Trail | limit life | stored | max life and life fade only with it on |
  | Trail | freeze | keyed | freeze interval, anchor, freeze mode: dimmed when off in a film, left out in the form editor |
  | Texture Transition | mode | keyed (film / state only) | blocks dimmed outside pixel dissolve and dissipation; reverse, replace, edge hardness and the origin section dimmed outside dissipation; flash and its color dimmed with no transition |

- **Already mode-dependent, not touched:** Array (count / length by fit type) and Trail (spacing rows by time / distance).
- **Not dimmed on purpose:** the Outline color in rainbow mode (the shader still takes its alpha), the Glint hue and deterministic switch (they apply without the rainbow), the PBR glow rows of the Transition (not tied to a mode).
- One key, `bbs.ui.forms.editors.modifiers.not_used_by_mode`, in the 22 languages; parity passes for it (the 4 `item_position_correction` keys missing in the other languages were already missing). `compileClientJava` passes; not seen in game.

### MI4 as built

Every modifier section was counted; the ones over ~7 rows were split, each part with its own `stateId` (the old saved open/closed state of a renamed section is simply unused):

| Panel | Before | After |
|---|---|---|
| Glint | "style": 11 rows | **Color** (color, hue, rainbow, rainbow speed, intensity) · **Motion** (speed, scale, angle, phase, deterministic) · the texture section gets "geometry only" at its end |
| Material | one section, 8 rows | **Material** (material, format, culling) · **PBR channels** (smoothness, metallic, SSS, emission, relief) |
| Trail | "copies": up to 11 rows | **Copies** (copies, spacing and its rows, time density, shadows, later copy time) · **Life** (limit life, max life, life fade), right after it |
| Outline Geometry | "rainbow": 5 rows + the 3-row transform grid | **Rainbow** · **Rainbow transform** (the grid); both follow the rainbow mode of MI3 |

- Titles reused where a translated one already says it: "Color" (`modifiers.color.color`), "Motion" (`modifiers.shake.section.motion`), "Rainbow transform" (`outline_geometry.rainbow_transform_group`, declared but unused until now).
- Two new keys in the 22 languages: `trail.section.life` and `material.section.channels`; parity passes for them.
- Not split: Color Mask volume (6), Outline Geometry faces (6, one row per face), Outline style (6). `compileClientJava` passes; not seen in game.

### MI5 as built

- **`modifiers/ui/panel/ModifierFormulaHighlighter extends BaseSyntaxHighlighter`**: its sets are read from a `ModifierMathBuilder` — the functions (`ease`, `rand` included, the non-deterministic ones already removed by the builder) as identifiers, the first part of the variable names (`var`, plus `bbs` for the timeline variables made on demand) as namespaces, and the constants (`PI`, `E`) as numbers. Function calls are not guessed (`identifyFunctions = false`, as the MoLang highlighter of the particles).
- **`SyntaxLine`** (framework, `input/text/highlighting`): one line drawn in the colours of a highlighter, segments and width cached until the text changes, cut at a right edge. Shared by the two widgets below.
- **Trackpad, opt-in:** `UITrackpad#expressionHighlighter(ISyntaxHighlighter)` stores a `SyntaxLine` in `TrackpadExpressionSupport`; `TrackpadSliderRenderer` draws the expression with it (centred while it fits, from the left and cut when not). Without a highlighter, or with an issue (red), it draws as before. Set by `UIModifierPanel#wireAnimatableTrackpad` (one highlighter per panel) and by `UIModifierReplayBindingRow#wireSinkTrackpad`; no other trackpad changes.
- **Formula field, opt-in:** `Textbox#setHighlighter(...)` draws the text with the colours while the field is not focused (typing shows the plain text and the cursor as before). `UIFormulaBox` sets it only while the formula is valid and names no unknown variable, so an invalid formula stays red.
- The particle `UIMolangExpression` was left as it is (out of the scope of this series), although it could use `SyntaxLine` later.
- No strings. `compileClientJava` passes; not seen in game (the colours of the default style to check on a keyed expression and in Math / Replace).

### MI6 as built

- **`ModifierAnimatableSink#hasKeys(paramId)`** (default false; the timeline sink answers from the channel on the write path of the parameter: keys, or a field expression).
- **`modifiers/ui/panel/ModifierKeyMarkers`** (one per panel): controls registered with the parameters they write; every 250 ms while the panel is drawn it counts, per nearest `UISection` under the panel, the **controls** with keys (a color is one control, four channels), puts the accent (primary color) and the count on those sections and clears the ones that no longer have any. Refreshing while drawn means a key added, moved or removed anywhere (dope sheet, undo) shows without the editors telling the panel. No sink (form editor): nothing is marked (P-D).
- **Registration:** `wireAnimatableTrackpad` registers every keyed trackpad (limb weight and Shake limb phase follow the focused limb through their supplier). `UIModifierPanel#keyedParams(control, params...)` for the rest, used in the shared toggle helpers (Array, Color, Trail, Texture Transition), the color pickers, the keyed choices (Material culling, Array fit type / offset space / object mode, Outline mode → `rainbow`, Texture Transition mode / PBR format / origin source), the keyed switches (Glint, Outline, Outline Geometry, Step groups, Overlay "hide below") and the texture pickers (Glint, Outline Geometry), the flash color and the origin replay.
- **`UISection`:** `badge(int)`, `clearAccent()`, `hasAccent()`; the accent bar keeps a title given its own color (the dimmed ones of MI3).
- **Badge meaning (P-C):** controls with any key on their track, not only at the playhead, so it does not change while scrubbing.
- **Not counted:** the colors of a custom outline gradient (the picker edits the stop that is picked, so it has no fixed parameters) and the per-binding rows of replay bindings (their own section chrome).
- No strings. `compileClientJava` passes; not seen in game.

## 7. Open points

| # | Question | Recommendation |
|---|---|---|
| P-A | **Icons of the strips** (finding 2), above all the weak ones (rainbow, multiply, intersect, distance spacing). | Sign off the table, or name the choices that should stay `UICirculate`. A choice with no good icon stays a button (D-M2). |
| P-B | **Framed sections** (recessed fill and outline, as the particle sections) instead of `plain()`. | Leave out of the series; decide after MI6 is seen in game. A framed look costs width in a narrow inspector. |
| P-C | **Badge meaning** in MI6: params with any key, or params with a key at the playhead. | Any key: it is stable while scrubbing. |
| P-D | **Scope of D-M1**: also change the form editor panels (same widgets) or only the timeline. | Both: two looks for one panel would cost more than it gives. |

## 8. Verification list (in game, pending)

Compilation and parity were checked at every phase; none of this was looked at on screen. Tick each one when verified.

- [ ] **1. Axis colors.** Array offsets, Outline Geometry gradient and rainbow grids, the second rotation of a Transform Overlay and the origin of Texture Transition are red / green / blue.
- [ ] **2. Icon strips.** Each strip of MI2 shows its four or fewer icons, the selected one marked; the tooltip of each icon gives its name and the description of the choice. The weak icons (multiply, intersect, rainbow, distance spacing) read well enough, or are named to change.
- [ ] **3. Strips keep the data.** A keyed strip (Material culling, Array fit type, Texture Transition mode) keys at the playhead in a film; a stored one stores. A film and a form saved before the series load the same.
- [ ] **4. Rows by mode, stored.** Form editor: Outline gradient hides color and rainbow rows; Outline Geometry shows only the sections of its mode; Trail life rows follow "limit life"; Glint rainbow speed follows the rainbow.
- [ ] **5. Rows by mode, keyed.** In a film the same rows are dimmed (grey label, tooltip) instead, still editable, and the panel does not jump while scrubbing across keys of different modes. Texture Transition dims per mode.
- [ ] **6. Short sections.** Glint (Color, Motion), Material (Material, PBR channels), Trail (Copies, Life), Outline Geometry (Rainbow, Rainbow transform); open / closed state is remembered.
- [ ] **7. Colored formulas.** A keyed expression in a trackpad and a Math / Replace formula show colored functions, `var` / `bbs` and numbers; a long one is cut cleanly; an invalid one is red; typing shows the plain text and the cursor.
- [ ] **8. Key markers.** In a film a section with keyed controls has the accent and the count; adding, removing or undoing a key updates it within a moment; the form editor shows none; a dimmed section title keeps its grey.
- [ ] **9. Languages.** The new strings ("not used in the current mode", "Life", "PBR channels") in a few languages, including a right-to-left one.
- [ ] **10. Narrow dock.** At the narrowest inspector width the strips, colored formulas and badges still fit.

## 9. Risks and limits

- **Icon meaning**: a strip with unclear icons is worse than a labelled button; tooltips help but need a hover. Mitigated by D-M2 and P-A.
- **Width**: a 4–5 icon strip needs ~100 px; in a very narrow inspector the label may shorten. `UIIconStrip#getCellWidth` already shrinks cells; to check at the minimum dock width.
- **Dimmed keyed rows** (D-M4) still take space; that is the price of a stable height.
- **Highlighter drift**: keywords come from the builder, so new functions are coloured without edits; custom timeline variables are coloured as identifiers, not checked.
- **Translations**: MI3 and MI4 add keys; each language reviewed, the least certain reported in the phase.
