# Render layers — blueprint

> **Status:** **Blueprint. Decisions D-RL1 to D-RL10 were signed off in conversation (2026-11-14); the proposals P-RL1 to P-RL7 (section 4) were added by the assistant while reading the code and are waiting for the author. Nothing is implemented.** RL0 ✅ (this read-only study, section 2). Next: RL1.
> Related: [outline-geometry-modifier-blueprint.md](outline-geometry-modifier-blueprint.md) (D-OG24 and D-OG27 left this series for later), [enchant-glint-modifier-blueprint.md](enchant-glint-modifier-blueprint.md), [color-modifiers-blueprint.md](color-modifiers-blueprint.md), [modifier-effects-architecture-blueprint.md](modifier-effects-architecture-blueprint.md) (capabilities), [how-to-modifier.md](how-to-modifier.md) (authoring contract, section "Render layers").

## 1. Problem

A modifier that draws an effect (a Glint, a colour tint, a paint, a mask, an alpha) acts on **everything the form draws**. The effects are redraws of the geometry of the form, so they cover whatever that geometry holds: the base model and, since the Outline (Geometry), its shell as well (D-OG24, D-OG25, D-OG26). The author cannot say "glint only on the outline" or "tint the base and leave the outline alone", and the opacity of a form always fades its outline too (D-OG27). Both outline blueprints left this open as "the render layers, later".

## 2. What the code does today (RL0, read-only)

**Every effect is a table read per form and per frame.** `ColorModifierPlans.planOf(form)`, `GlintModifierPlans.tableOf(form)`, `OutlineModifiers.tableOf(form)` and `OutlineGeometryModifiers.tableOf(form)` read `form.modifierPlayback`, walk the stack with `ModifierStackWalk.walk` (it asks for a capability: `IColorModifier`, `IGlintModifier`, `IOutlineModifier`, `IOutlineGeometryModifier`) and fill a pure-Java table (`ColorPassPlan` with its `Step`s, `GlintTable` with its `GlintLayer`s, `OutlineTable`, `OutlineGeometryTable`). What a modifier reaches inside the form is decided by `LimbReach` (Form scope or limbs). Nothing in the tables knows about anything but limbs.

**The renderers consume the tables in about twenty places** (`BillboardFormRenderer`, `BlockFormRenderer`, `ExtrudedFormRenderer`, `FramebufferFormRenderer`, `ItemFormRenderer`, `LabelFormRenderer`, `MobFormRenderer`, `ParticleFormRenderer`, `StructureFormRenderer`, `ModelFormDrawPipeline`, `ModelFormWorldDraw`, `OutlineRecordedHulls`, `VanillaFormColorPass`). None of them asks "does this effect reach this **element**?".

**The decisive finding: the second thing that gets drawn is already a separate draw.** In `ModelFormDrawPipeline` (1210 lines) the shell is redrawn by `OutlineGeometryRenderer.redraw(...)` **from inside the passes of the effects** (the colour `first` and `added` draws, the glint `onOutline` and `glintOver` runnables, the soft and No-shading replays). Each of those calls is exactly the point where "does this effect also reach the shell?" becomes a runtime choice. The mob has its own twins (`OutlineMobShells`, `OutlineMobGlint`), and the forms without cubes use the recorded hulls (`OutlineRecordedHulls`, which also reads the glint table). So the work is **not** in the tables; it is in telling each of these calls which element it is drawing.

**Four kinds of element exist today:**

| Element | What it is | Drawn by |
|---|---|---|
| Base form | The model, mob, billboard, block, etc. | The form renderer |
| Geometry shell | The Outline (Geometry): one or more nested layers | `OutlineGeometryRenderer`, `OutlineMobShells`, `OutlineRecordedHulls` |
| Visual halo | The Outline (Visual): screen-space post-process from a mask | `ModelOutlineRenderer` (captures the layers the base draws; `RenderLayerMixin` and `GlintContext#isActive` keep redraws out of the capture) |
| Copies | The copies of a Trail or Array: each is the **whole form again**, with its own tables | `CopyRenderer` |

**Word collision.** "layer" already means three other things in the code: `GlintLayer`, `OutlineGeometryLayer` and the nesting `layer` of `OutlineTable#Contribution`; and `RenderLayer` is the vanilla class. The new concept is always called **render layer** in prose and `RenderLayers…` in code (`RenderLayerSet`, `RenderLayerReach`), never "layer" alone.

**Storage.** `Modifier` (`modifiers/model/Modifier.java`) already holds the common values (`targetFilter`, `componentMask`, `replayBindings`). There is no int-set value in `settings/values` (`ValueStringKeys`, `ValueList`, `ValueInt` exist). Contract item 12 of the how-to demands a variable for every parameter a rule can reach; a render layer set is structural (it changes what is drawn, not a number that animates), so it is declared **exempt** (D-RL8) and the contract check must learn about the exemption.

## 3. Signed-off decisions

| # | Decision |
|---|---|
| D-RL1 | **A render layer is a free integer.** There is no registry of layers, no creation or deletion: a modifier stores the numbers it is given and nothing is checked against other modifiers. A layer "exists" only in the sense that someone points at it. |
| D-RL2 | **Layer 0 is the base form.** The base form belongs to `{0}` and that is not editable. |
| D-RL3 | **Every type that draws or repaints gets one section, "Render layers",** with two lists of integers: **included** and **excluded**. Types without a visual effect (Shake, Step, the Overlays, Variables) do not show it. The exact list of types is the inventory of section 5. |
| D-RL4 | **A new modifier is created with included `{0}` and excluded `{}`.** With that default every effect reaches the base form and every other element that is in `{0}` (the shells are in `{0}` too by default), which is today's behaviour: no film, form or replay changes when this series lands. |
| D-RL5 | **The rule.** An effect reaches an **element** when the element shares at least one layer with the **included** list of the effect **and** the element has **no layer in the excluded** list. The exclusion wins at element level (not by subtracting layers): an element in `{0,1}` is excluded by an excluded `0`. |
| D-RL6 | **One concept, not two.** There is no separate "layer of output": the included layers of a modifier are the layers it belongs to and the ones it acts on, as the author defined. An element that is produced by a modifier (a shell) belongs to the included layers of that modifier. |
| D-RL7 | **The empty lists are allowed.** A modifier with no included layers reaches nothing and belongs nowhere; the panel shows a small notice then, so it does not look broken. 0 is not required (the author may put an outline only in `{1}`). |
| D-RL8 | **Render layers are not animatable and are not variables** (they are structural, as the scope button is). `ModifierTypeContractCheck` gets an explicit exemption. |
| D-RL9 | **UI: a list of numbers per section, with an add icon and a remove icon.** Adding picks an integer with a numeric chooser that **suggests** the numbers already used by the other modifiers of the same stack (and 0). The chooser accepts any integer in the range of D-RL10. No names for layers. |
| D-RL10 | **Range: 0 to 255, no negatives.** Enough for any use and keeps the serialization and the chooser simple. |

## 4. Proposals to confirm (found while reading the code)

| # | Proposal | Why |
|---|---|---|
| P-RL1 | **Two roles.** A type is an **effect** (it acts on elements: Glint, the colour modifiers), a **source** (it produces an element: Outline Geometry), or both. The section shows both lists for an effect and **only "included"** for a source (an outline does not act on other elements, so its excluded list would do nothing). | D-RL6 says included is membership for a source and scope for an effect; this makes the excluded list honest. |
| P-RL2 | **The Visual outline (halo) is an effect with a twist:** its lists decide **which elements are in its silhouette** (so a halo can outline only the base, or only the shell). It is not a source: it produces a post-process, not geometry that other effects redraw. Phase RL7 decides how much of this is worth it. | The halo is built from the captured layers of the draw; selecting elements is what its capture could filter. |
| P-RL3 | **Trail and Array do not get the section in this series.** A copy is the whole form again with its own tables, so a copy's effects already carry their layers. A per-copy layer would be a different feature. | Avoids a second axis of scope before the first one is verified. |
| P-RL4 | **Mask modifiers do not get the section.** A mask restricts the colour effects that point at it; layers apply to the effect, and the mask follows it. | The link effect-mask lives in `ColorTable`; filtering both would double the rule. |
| P-RL5 | **Layers are read per form draw, never across forms.** A body part (a form inside a form) has its own tables and its own `{0}`; its effects do not reach the elements of the parent. | The tables are per form and per prefix already. |
| P-RL6 | **Alpha (the opacity of the form) is an effect like the others** and follows the rule, which is the answer to D-OG27: an alpha modifier excluded from `{0}` fades only the shell. The soft and No-shading opacity of the form itself stays on the base. | It is the only way to settle D-OG27 without a special case. |
| P-RL7 | **A saved form or film written by this version, read by an older one, ignores the field.** New values are omitted from the data while they are the default, so nothing changes for existing data. | Compatibility with every existing file with no migration. |

## 5. Inventory of types (to be confirmed in RL1)

| Type | Role | Gets the section | Note |
|---|---|---|---|
| Glint | effect | yes | Draws over the base, the shells and the recorded hulls |
| Colour: tint, paint, grade, glow, alpha | effect | yes | One `Step` of the plan each; glow is HDR post-composite (see RL5) |
| Colour: mask | none | no (P-RL4) | Follows the effect that points at it |
| Outline (Geometry) | source | yes (included only) | Its shell is the element |
| Outline (Visual) | effect (P-RL2) | yes, in RL7 | |
| Trail, Array | none | no (P-RL3) | |
| Shake, Step, Overlay Pose/Transform, Variables | none | no (D-RL3) | |

## 6. Design

### 6.1 Domain (zero Minecraft imports)

- `RenderLayerSet`: immutable set of integers 0..255. `RenderLayerSet.BASE = {0}`.
- `RenderLayerReach(included, excluded)`: `reaches(RenderLayerSet element)` implements D-RL5. Pure Java, unit-testable.
- `ValueRenderLayers extends ValueGroup` with two ordered lists, serialized only when not the default (P-RL7), and held by `Modifier` like `targetFilter`.
- `IModifierType#getRenderLayerRole()` returns `NONE` (default), `EFFECT`, `SOURCE` or `BOTH`; the panel reads it to show the section and the lists.

### 6.2 Tables carry the reach

Each contribution already has its limb reach. It gets the `RenderLayerReach` of its modifier too (`GlintLayer`, `ColorPassPlan.Step`, the outline contributions). The tables expose a filtered view per element, next to `ColorPassPlan#forLimb`: `forElement(RenderLayerSet)` for the colour plan, and the same for the glint table. A table with every reach at the default returns itself, so the default path allocates nothing and costs one comparison.

### 6.3 Renderers tell each draw which element it is

An `ElementLayers` value (base `{0}`, a shell = the included set of its outline) is passed to the draws that today do not know the difference. The calls to `OutlineGeometryRenderer.redraw(...)` and the glint and colour redraws ask the filtered view for **their** element. The base draw asks for `{0}`. Nothing else in the renderers changes.

### 6.4 Why the cost is not uniform

- **Glint, colour tint/paint/grade:** one redraw per effect per element. Filtering is a choice of which redraws run. Cheap and well understood.
- **Alpha:** a multiplication applied to the draw colour; the base and the shell are separate draws, so it is the same choice.
- **Glow and luminous:** HDR capture, post-composite and Iris handling (see the Soft Transparency and shader-pack notes). Their sources are collected from draws; each draw must be tagged before it is collected. The hardest piece.
- **Soft and No-shading queued draws:** the queued entry replays with a snapshot of the table taken at submit (see `ModelFormDrawPipeline#meshDraw`). The snapshot must carry the filtered views, or a replay would apply the whole table.
- **Forms drawn by vanilla through vertex consumers** (`GlintVanillaPass`, `CustomVertexConsumerProvider`): a layer cannot be tagged inside the consumer; the pass has to be run once per element, with the element known before the draw starts.

## 7. Phases

One phase per request. Each keeps the output identical until the first phase that changes what is drawn (RL4), and each ends with the compile and the checks of the project. **Difficulty is for the implementing agent**: it says how much context and care the phase needs, not how long it takes.

| Phase | Difficulty | Content | Reasoning and traps for the agent |
|---|---|---|---|
| **RL0 ✅** | Medium | This study. | Read-only. |
| **RL1** | Low–Medium | Domain: `RenderLayerSet`, `RenderLayerReach`, `ValueRenderLayers` on `Modifier`, `getRenderLayerRole()` on `IModifierType` with the inventory of section 5, defaults omitted from the data (P-RL7), the contract-check exemption (D-RL8). No UI and no renderer. | Pure Java; the risk is **serialization**: a `ValueGroup` that writes its defaults would change every saved form and film. Read how `targetFilter` is stored and prove, with a round trip of an existing file, that nothing is written for the default. A small pure-Java check of `reaches` with the examples of section 8 (`tools/check_render_layers.py` or a Java fixture as `check_java_fixture.py` does). |
| **RL2** | Medium | Tables carry the reach: `RenderLayerReach` on `GlintLayer`, `ColorPassPlan.Step`, the outline contributions; the walks fill it from the modifier; `forElement` on the colour plan and the glint table. The renderers still ask for `{0}` for everything, so **the output is identical**. | The code has four `Step` constructors and several record copies (`delayFrom`, `visibleIn`, `forLimb`, `weighted`): every copy must keep the reach or it is silently reset to the default. Grep every `new GlintLayer(` and `new ColorPassPlan.Step(`. The `ColorTable` mask link must not lose the reach of the effect it points at. |
| **RL3** | Medium | UI: the "Render layers" section in `UIModifierPanel` with the two lists, add and remove icons, the numeric chooser with suggestions, the empty-list notice, a tip on every control (rule "a tip on every option"), `UIKeys` and the 22 languages, the track or section in the form editor and the film. No effect on the draw yet. | The localization rule of `AGENTS.md` applies in full: keys in every language, reviewed in the target language, `python tools/organize_lang.py --parity`. Follow `UIModifierSections.section(...)` and the folding state id. The panel is embedded in the form editor, the replay and the modifier timeline: check all three. |
| **RL4** | **Very high** | The Glint on the **cubic model form** reaches base and shell by the rule: the base draw asks for `{0}`, each shell for its set. Covers the opaque, translucent, soft and No-shading (queued) paths of `ModelFormDrawPipeline`. | The hardest entry point: 1210 lines with many branches that each call the shell redraw. List every call of `OutlineGeometryRenderer.redraw` and `GlintModelPass.render` first and decide each one in a table before editing. Keep the **snapshot at submit** of the queued draws. The glint must stay out of the outline capture (`GlintContext#isActive`). Verify with a form that has an outline and a glint in all four combinations. |
| **RL5** | **Very high** | Colour effects (tint, paint, grade, alpha) on the model form, then glow and luminous as a separate sub-phase (RL5b). Settles D-OG27 (P-RL6). | Alpha multiplies the draw colour (`SoftTransparencyBrightness.plan(plan, color.a)`): do not apply the form opacity twice. Glow is post-composite and under Iris depends on the pack: tag each captured draw with its element before it reaches the HDR target. Make RL5b optional if it forces a change in the glow capture. |
| **RL6** | High | Parity rule: the other forms (mob with `OutlineMobShells`/`OutlineMobGlint`, the forms drawn through the recorded hulls, the vanilla pass of items, blocks, structures, label, billboard, extruded, framebuffer, particle). | The form parity rule of the how-to: no renderer keeps its own version. For the vanilla route one pass per element (section 6.4). Write each gap that cannot be closed in the table of limits (section 9). |
| **RL7** | Medium | The Visual outline as an effect: its lists choose the elements in its silhouette (P-RL2). Only if the author confirms it. | The capture in `RenderLayerMixin` is global to the outline scope; a filter needs the element known at capture time. May turn out to be out of reach; then document the limit. |
| **RL8** | Low | Docs and verification: `how-to-modifier.md` (done with this blueprint), the verification list below run in game by the author, the README entry, the changelog. | The memory notes say the author tests in game; mark each item as "not seen" until then. |

## 8. Examples (the rule of D-RL5)

Base form `{0}`. Outline (Geometry) shell: included `{1}`. Glints below.

| Glint included / excluded | Reaches the base | Reaches the shell |
|---|---|---|
| `{0}` / `{}` (default) | yes | no (the shell is in `{1}`) |
| `{0,1}` / `{}` | yes | yes |
| `{1}` / `{}` | no | yes |
| `{0,1}` / `{0}` | no | yes |
| `{0,1}` / `{1}` | yes | no |
| `{}` / `{}` | no | no |

**Note on the default.** In today's code a glint reaches the shell. With the default `{0}` for both the glint and the shell (D-RL4) it still does: a **new Outline (Geometry) is created in `{0}`**, so it shares the layer with the base and the glint. The table above uses `{1}` for the shell to show the separation; the author moves the outline to `{1}` to split it.

## 9. Table of limits (to be filled as phases land)

| Case | Limit | Reason |
|---|---|---|
| (empty) | | |

## 10. Verification list (for the author, in game)

1. An outline with a glint, all of the combinations of section 8, on a model, a mob, an item, a block, a structure and a label.
2. A form without any render layer data (a film saved before this series): identical in look.
3. A tint excluded from `{0}` on an outlined form: only the shell is tinted.
4. An alpha excluded from `{0}`: only the shell fades (D-OG27).
5. A Soft and a No-shading form with the above.
6. A Trail of an outlined form with a glint in `{1}`: each copy shows the same split.
7. Shader pack on and off.
8. An empty included list: the notice shows and the effect does nothing.
9. Language switch: the section and its tips in several languages.
