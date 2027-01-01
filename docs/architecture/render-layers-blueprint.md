# Render layers — blueprint

> **Status:** **Implemented RL1–RL8; verified in game by the author (2026-11-23); the series is closed.** Decisions D-RL1 to D-RL16 and the proposals P-RL1, P-RL2, P-RL6 and P-RL7 were signed off in conversation (2026-11-14). RL0 ✅ study (section 2), RL1 ✅ domain (11), RL2 ✅ tables (12), RL3 ✅ inspector and strings (13), RL4 ✅ glint on the model form (14), RL5 ✅ colour, masks and alpha on the model form (15), RL6 ✅ every other form, per-group effects, alpha of every layer (16), RL7 ✅ Visual outline (17), RL8 ✅ close (18). RL9 (a body part in another render layer) is discarded for this series and kept as future research. The remaining limits are in section 9; the in-game checklist is section 10.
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
| Visual contour | The Outline (Visual): screen-space post-process from a mask | `ModelOutlineRenderer` (captures the layers the base draws; `RenderLayerMixin` and `GlintContext#isActive` keep redraws out of the capture) |
| Copies | The copies of a Trail or Array: each is the **whole form again**, with its own tables | `CopyRenderer` |

**Word collision.** "layer" already means three other things in the code: `GlintLayer`, `OutlineGeometryLayer` and the nesting `layer` of `OutlineTable#Contribution`; and `RenderLayer` is the vanilla class. The new concept is always called **render layer** in prose and `RenderLayers…` in code (`RenderLayerSet`, `RenderLayerReach`), never "layer" alone.

**Storage.** `Modifier` (`modifiers/model/Modifier.java`) already holds the common values (`targetFilter`, `componentMask`, `replayBindings`). There is no int-set value in `settings/values` (`ValueStringKeys`, `ValueList`, `ValueInt` exist). Contract item 12 of the how-to demands a variable for every parameter a rule can reach; a render layer set is structural (it changes what is drawn, not a number that animates), so it is declared **exempt** (D-RL8) and the contract check must learn about the exemption.

## 3. Signed-off decisions

| # | Decision |
|---|---|
| D-RL1 | **A render layer is a free integer.** There is no registry of layers, no creation or deletion: a modifier stores the numbers it is given and nothing is checked against other modifiers. A layer "exists" only in the sense that someone points at it. |
| D-RL2 | **Layer 0 is the base form.** The base form belongs to `{0}` and that is not editable. |
| D-RL3 | **Every type that draws or repaints gets one section, "Render layers",** with a list of integers (**included**; the Excluded list was removed, D-OL3; an outline adds the **output** list). Types without a visual effect (Shake, Step, the Overlays, Variables) do not show it. The exact list of types is the inventory of section 5. |
| D-RL4 | **A new modifier is created with included `{0}` and excluded `{}`.** With that default every effect reaches the base form and every other element that is in `{0}` (the shells are in `{0}` too by default), which is today's behaviour: no film, form or replay changes when this series lands. |
| D-RL5 | **(Superseded by D-OL3: there is no excluded list; an element is reached when it shares a layer with the included list.) The rule as it was (revised after the in-game tests, see D-RL18).** The **excluded** layers are taken away from the **included** ones, and an effect reaches an **element** when the element shares at least one layer with what is left. An element that is also in another included layer is still reached through that one. |
| D-RL6 | **One concept, not two.** There is no separate "layer of output": the included layers of a modifier are the layers it belongs to and the ones it acts on, as the author defined. An element that is produced by a modifier (a shell) belongs to the included layers of that modifier. |
| D-RL7 | **The empty lists are allowed.** A modifier with no included layers reaches nothing and belongs nowhere; the panel shows a small notice then, so it does not look broken. 0 is not required (the author may put an outline only in `{1}`). |
| D-RL8 | **Render layers are not animatable and are not variables** (they are structural, as the scope button is). `ModifierTypeContractCheck` gets an explicit exemption. **The number fields of the lists accept only plain integers: no variables and no written formulas**, one of the few exceptions among the trackpads of the modifier timeline. For now, not animatable; this may be revisited later. |
| D-RL9 | **UI: a list of numbers per section, with an add icon and a remove icon.** Adding picks an integer with a numeric chooser that **suggests** the numbers already used by the other modifiers of the same stack (and 0). The chooser accepts any integer in the range of D-RL10. No names for layers. |
| D-RL10 | **Range: 0 to 255, no negatives.** Enough for any use and keeps the serialization and the chooser simple. |
| D-RL11 | **Placement: the section is the first one of the inspector,** right under the title section (name, id and the "?" icon) and before every other section and option, in the types that show it. It is common to many modifiers, so it goes where the user always finds it. |
| D-RL12 | **A render layer only decides where an effect is drawn.** Moving an effect from `{0}` to another number must never cost more than drawing the same effect on that smaller area; the filtering chooses which redraws run and does not add work. The exceptions (glow and luminous, the vanilla route, the queued draws) are written in the table of limits when found. |
| D-RL13 | **Trail and Array do not get the section.** A copy is the whole form again with its own tables. No use case; left out. |
| D-RL14 | **The colour masks get the section.** A mask has its own **included** and **excluded** lists and acts as an effect on the element. Where the mask **does not reach** an element that the effect it points at does reach, **the mask does not restrict there: the effect is applied in full** (it is not cancelled). Example: a red tint in `{0}` for the whole base, and a second red tint in `{1}` with a mask on the upper half, gives a whole red base and an outline that is red only on its upper half. |
| D-RL17 | **The Outline (Geometry) is one of the things the Visual outline can reach** (the author, after RL7): the contour of the Visual outline, which was limited to the body, now includes the shells by the plain rule of D-RL5, the layer 0 included. See section 17. |
| D-RL18 | **Excluding is subtracting (the author, after the sixth test in game).** The first version of D-RL5 made the exclusion win **per element** (an element in `{0,1}` was out when `0` was excluded). In the test, a glint in `{0,1}` excluding `{0}` on an Outline (Geometry) in `{0,1}` never showed: the shell is in `{0}` too, so it was excluded, and the author expected the glint to show there since the outline belongs to layer 1. The rule is now **included minus excluded** (`RenderLayerSet#minus`), which is how a user reads the two lists. The excluded list does the same as leaving those layers out of the included one (it is a convenience: a new modifier starts with `{0}` and excluding `0` is one click). Changed in `RenderLayerReach#reaches`, the checks, the tip of the Excluded list in the 22 languages (`render_layers.tip.excluded`) and the examples of section 8. |
| D-RL15 | **The reach travels with the contribution.** A modifier of a parent with Limb scope that reaches a body part fills the table of the child with its render layer reach, and the child checks it against **its own** elements. So a parent can already drive its children by Limb scope with no extra feature. |
| D-RL16 | **A body part always belongs to its form's base layer `{0}`.** The membership of a body part in another render layer (set from the parent) is **out of the first prototype** to keep it simple; it stays as a possible later study (RL9). |

## 4. Proposals (found while reading the code; all signed off)

| # | Proposal | Why |
|---|---|---|
| P-RL1 | **Two roles.** A type is an **effect** (it acts on elements: Glint, the colour modifiers), a **source** (it produces an element: Outline Geometry), or both. The section shows both lists for an effect and **only "included"** for a source (an outline does not act on other elements, so its excluded list would do nothing). | D-RL6 says included is membership for a source and scope for an effect; this makes the excluded list honest. |
| P-RL2 | **The Visual outline is an effect with a twist:** its lists decide **which elements are in its silhouette** (so its contour can follow only the base, or only the shell). It is not a source: it produces a post-process, not geometry that other effects redraw. Phase RL7 decides how much of this is worth it. | The contour is built from the captured layers of the draw; selecting elements is what its capture could filter. |
| P-RL6 | **Alpha (the opacity of the form) is an effect like the others** and follows the rule, which is the answer to D-OG27: an alpha modifier excluded from `{0}` fades only the shell. The soft and No-shading opacity of the form itself stays on the base. | It is the only way to settle D-OG27 without a special case. |
| P-RL7 | **A saved form or film written by this version, read by an older one, ignores the field.** New values are omitted from the data while they are the default, so nothing changes for existing data. | Compatibility with every existing file with no migration. |

## 5. Inventory of types (to be confirmed in RL1)

| Type | Role | Gets the section | Note |
|---|---|---|---|
| Glint | effect | yes | Draws over the base, the shells and the recorded hulls |
| Colour: tint, paint, grade, glow, alpha | effect | yes | One `Step` of the plan each; glow is HDR post-composite (see RL5) |
| Colour: mask | effect | yes (D-RL14) | Own lists; where it does not reach an element the effect is drawn in full |
| Outline (Geometry) | source | yes (included only) | Its shell is the element |
| Outline (Visual) | effect (P-RL2) | yes (RL7) | Its lists choose the elements in its silhouette |
| Leash, Fishing line | source | yes (included only) | The rope and its bobbers, in layer 1 by default (RP6) |
| Motion Lines | source | yes (included only) | The lines, in layer 1 by default. Effects of the Limb scope reach the ones of those bones (ML3, ML3b) |
| Trail, Array | none | no (D-RL13) | |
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
- **Colour masks:** a mask is read per element together with its effect (D-RL14). The mask measures its box against the form, so the "upper half of the outline" of the example is the upper half of the same box as the base; check that the shell uses the same bounds as the base in each renderer.
- **Cost (D-RL12):** the filtering only chooses which redraws run. Where an effect that used to run once over the whole form now runs once per element (the vanilla route, the queued draws), it may cost a pass more; that case is a row of the table of limits, not a surprise.

## 7. Phases

One phase per request. Each keeps the output identical until the first phase that changes what is drawn (RL4), and each ends with the compile and the checks of the project. **Difficulty is for the implementing agent**: it says how much context and care the phase needs, not how long it takes.

| Phase | Difficulty | Content | Reasoning and traps for the agent |
|---|---|---|---|
| **RL0 ✅** | Medium | This study. | Read-only. |
| **RL1 ✅** | Low–Medium | Domain: `RenderLayerSet`, `RenderLayerReach`, `ValueRenderLayers` on `Modifier`, `getRenderLayerRole()` on `IModifierType` with the inventory of section 5, defaults omitted from the data (P-RL7), the contract-check exemption (D-RL8). No UI and no renderer. | Pure Java; the risk is **serialization**: a `ValueGroup` that writes its defaults would change every saved form and film. Read how `targetFilter` is stored and prove, with a round trip of an existing file, that nothing is written for the default. A small pure-Java check of `reaches` with the examples of section 8 (`tools/check_render_layers.py` or a Java fixture as `check_java_fixture.py` does). |
| **RL2 ✅** | Medium | Tables carry the reach: `RenderLayerReach` on `GlintLayer`, `ColorPassPlan.Step`, the outline contributions; the walks fill it from the modifier; `forElement` on the colour plan and the glint table. The renderers still ask for `{0}` for everything, so **the output is identical**. | The code has four `Step` constructors and several record copies (`delayFrom`, `visibleIn`, `forLimb`, `weighted`): every copy must keep the reach or it is silently reset to the default. Grep every `new GlintLayer(` and `new ColorPassPlan.Step(`. The `ColorTable` mask link must not lose the reach of the effect it points at. |
| **RL3 ✅** | Medium | UI: the "Render layers" section in `UIModifierPanel` with the two lists, add and remove icons, the numeric chooser with suggestions, the empty-list notice, a tip on every control (rule "a tip on every option"), `UIKeys` and the 22 languages, the track or section in the form editor and the film. No effect on the draw yet. | The localization rule of `AGENTS.md` applies in full: keys in every language, reviewed in the target language, `python tools/organize_lang.py --parity`. Follow `UIModifierSections.section(...)` and the folding state id. The panel is embedded in the form editor, the replay and the modifier timeline: check all three. |
| **RL4 ✅** | **Very high** | The Glint on the **cubic model form** reaches base and shell by the rule: the base draw asks for `{0}`, each shell for its set. Covers the opaque, translucent, soft and No-shading (queued) paths of `ModelFormDrawPipeline`. | The hardest entry point: 1210 lines with many branches that each call the shell redraw. List every call of `OutlineGeometryRenderer.redraw` and `GlintModelPass.render` first and decide each one in a table before editing. Keep the **snapshot at submit** of the queued draws. The glint must stay out of the outline capture (`GlintContext#isActive`). Verify with a form that has an outline and a glint in all four combinations. |
| **RL5 ✅** | **Very high** | Colour effects (tint, paint, grade, alpha) **and their masks (D-RL14)** on the model form, then glow and luminous as a separate sub-phase (RL5b). Settles D-OG27 (P-RL6). | The `ColorTable` link effect-mask must carry both reaches: where the mask does not reach an element the effect draws in full. Alpha multiplies the draw colour (`SoftTransparencyBrightness.plan(plan, color.a)`): do not apply the form opacity twice. Glow is post-composite and under Iris depends on the pack: tag each captured draw with its element before it reaches the HDR target. Make RL5b optional if it forces a change in the glow capture. |
| **RL6 ✅** | High | Parity rule: the other forms (mob with `OutlineMobShells`/`OutlineMobGlint`, the forms drawn through the recorded hulls, the vanilla pass of items, blocks, structures, label, billboard, extruded, framebuffer, particle). | The form parity rule of the how-to: no renderer keeps its own version. For the vanilla route one pass per element (section 6.4). Write each gap that cannot be closed in the table of limits (section 9). |
| **RL7 ✅** | Medium | The Visual outline as an effect: its lists choose the elements in its silhouette (P-RL2). Only if the author confirms it. | The capture in `RenderLayerMixin` is global to the outline scope; a filter needs the element known at capture time. May turn out to be out of reach; then document the limit. |
| **RL8 ✅** | Low | Docs and verification: `how-to-modifier.md` (done with this blueprint), the verification list below run in game by the author, the README entry, the changelog. | The memory notes say the author tests in game; mark each item as "not seen" until then. |
| **RL9 (deferred)** | Medium (study first) | **Membership of a body part in a render layer** (the child form of a parent is put in another render layer from the parent, so an effect in that layer touches only that part). Not designed: the phase starts as a read-only study that answers where the membership is set (a property of the body part, or a modifier of the parent with Limb scope), whether it replaces `{0}` or adds to it, whether it reaches the whole subtree, and whether the bones of a model form are elements or not. | A **form** property, not a modifier one; touches the form data model and the editor, and D-RL2 (the base form is `{0}`) becomes "`{0}` unless set". Decide in the study; implement only after RL6 is verified. |

## 8. Examples (the rule of D-RL5 and D-RL18)

Base form `{0}`. Glints below; the effective layers are the included ones minus the excluded ones.

| Glint included / excluded | Effective | Body `{0}` | Shell `{1}` | Shell `{0,1}` |
|---|---|---|---|---|
| `{0}` / `{}` (default) | `{0}` | yes | no | yes (it is in `{0}` too) |
| `{0,1}` / `{}` | `{0,1}` | yes | yes | yes |
| `{1}` / `{}` | `{1}` | no | yes | yes |
| `{0,1}` / `{0}` | `{1}` | no | yes | **yes** (reached through `1`) |
| `{0,1}` / `{1}` | `{0}` | yes | no | yes (reached through `0`) |
| `{0}` / `{0}` | `{}` | no | no | no |
| `{}` / `{}` | `{}` | no | no | no |

**Note on the default.** In today's code a glint reaches the shell. With the default `{0}` for both the glint and the shell (D-RL4) it still does: a **new Outline (Geometry) is created in `{0}`**, so the glint, the colour effects and the contour of a Visual outline reach it. To split the outline from the body, move it to `{1}` (or `{0,1}` if effects in `{0}` should also reach it).

## 9. Table of limits

Rows that were open and are now **resolved** (RL5 follow-up and RL6): glint, colour and alpha ignoring the render layers on every form that is not a model; the limb-scope alpha following the body on the shells; shells in different render layers sharing one colour plan and opacity. The ones that remain:

| Case | Limit | Reason |
|---|---|---|
| A glint that does not reach every element, on the model form | Its passes are split: the base first, then each group of shells; with several glints the order between elements is not interleaved per glint | Additive blends do not notice; a blend that depends on the order between a base and a shell would |
| The equipment of the base (held items, armor, head item) | Counts as the base form (`{0}`) | It is part of the base draw; a separate layer for it is not in this series |
| Groups of shells in different render layers on a form that is **not** a model (flat, recorded hull, the cuboids of a mob, the text) | Each group is drawn by its own pass of the family, so the depth rings of two groups are not sorted against each other as the rings of one group are | One pass per group keeps each family's code; with one group (the usual case) it is the old pass |
| The opacity of the form before the alphas, on a **queued mob** and on the **text** | Recovered from the opacity of the body: exact when the alphas that reach the body multiply, and the opacity of the body when one of them sets it | Those draws do not carry the opacity before the alphas (`ShellGroupPasses#formOpacityOf`) |
| A luminous paint deferred after a shader pack (`deferLuminous`) on a model whose groups of shells have other plans | The shells are left out of the deferred draw; their luminous paints go through the program of the pack | The deferral draws the body and the shells with one plan |
| The form editor preview (`ModelFormUiPreview`) | Does not apply the Color Alpha to the body (it did not before); a shell that an alpha reaches is faded | The preview never ran the alpha modifiers |
| Color Alpha with a Limb scope on the shells of a **BOBJ** model | The hull of a BOBJ mesh has one opacity for the whole mesh (it never had one per bone) | The hull is one draw of the mesh |

## 10. Verification list (for the author, in game)

Nothing of the series has been seen in game. Suggested order: the default first (it must not change), then each effect, then the forms.

1. **Nothing changes by default**, except the contour of the Visual outline around the shell of an Outline (Geometry) (D-RL17). Open a form and a film saved before the series, with Glint, colour, alpha and outlines: identical in look, in the editor and in a film. A new modifier is created with `{0}` / `{}`.
2. **The section.** It is the first under the title in Glint, every colour modifier (the mask too), Outline (Geometry) and Outline (Visual); Trail, Shake, Step, the Overlays, Array and Variables do not show it. Add and remove numbers, the menu (the layers in the stack and the next free one), the notice for an empty list, a drag on a number, only integers (a name is ignored), in the form editor, the replay and the modifier timeline. Language switch.
3. **Glint** on a model with an outline in `{1}`: glint `{0}` (body only), `{1}` (outline only), `{0,1}` (both), `{0,1}` excluding `{0}` (outline only); two outlines in different layers.
4. **Colour:** a tint excluded from `{0}` (only the outline), a red tint in `{0}` and a second one in `{1}` with a mask on the upper half (the body all red, the outline red only on its upper half; a mask that does not reach an element leaves the effect in full there), paint and grade, glow and luminous on the outline only.
5. **Alpha:** an alpha in `{1}` (only the outline fades), in `{0}` (only the body), in `{0,1}`; a limb-scope alpha on a model outline; two outlines in different layers with different alphas and tints.
6. **Soft and No shading**, a **shader pack** on and off, and a **BOBJ** model, with the above.
7. **Other forms**, each with an outline in `{1}` and a glint, a tint and an alpha in `{0}` / `{1}` / `{0,1}`: billboard, image, extruded, framebuffer, item (sprite and built-in), block (and one with a block entity), structure, label, mob, particle.
8. **A Trail** of an outlined form with a glint in `{1}`: each copy shows the same split.
9. **Outline (Visual) with an Outline (Geometry) (model forms):** both in `{0}` (the default): the contour wraps the shell (the one change of look of the series); Geometry in `{1}` and Visual in `{0}`: the contour follows the body only; Visual in `{0,1}`: two contours, one around the body and one around the shell; Visual in `{1}` or excluding `{0}`: the shell only. Turn the glow of the Geometry off while testing, so it is not confused with the contour.
10. **Things most likely to be wrong** (the least certain code): the colour pass of each group of shells before the body (`splitColor`), the shell capture into the contour of the Visual outline (mask program), the cuboid scope of mob/block/item/structure drawing one pass per group, and the label outline per group.

## 11. RL1 as implemented

Package `mchorse.bbs_mod.modifiers.renderlayers` (zero Minecraft imports): `RenderLayerSet` (immutable, 0 to 255, `BASE` = `{0}`), `RenderLayerReach` (the rule of D-RL5, `DEFAULT`), `RenderLayerRole`, `ValueRenderLayerSet` (a list of integers) and `ValueRenderLayers` (the pair `included` / `excluded`, key `render_layers`). `Modifier#renderLayers` holds it; `Modifier#canPersist` leaves the key out of the stored data while it is the default (a `ValueGroup` writes all its children otherwise, so the omission is explicit and checked). `IModifierType#getRenderLayerRole()` defaults to `NONE`; `EFFECT` for Glint and every colour type (the mask included, D-RL14), `SOURCE` for Outline (Geometry).

- **Outline (Visual) stays `NONE` on purpose** until RL7 decides what its lists do; with a role now, RL3 would show a section that does nothing.
- **The contract exemption (D-RL8)** needed no code in the variables check (it only looks at the declared lists); instead `ModifierTypeContractCheck` asserts for every type that the render layers are not animatable, start at `{0}` / `{}`, are not stored while default, and survive a round trip, an empty included list included (stored as `[]`, which is not the default `{0}`).
- **The rule** is checked with the examples of section 8 in the same file (`checkRenderLayerRule`), including the exclusion per element.
- **Limit of the check:** it round-trips the `render_layers` value, not a whole modifier, because the check harness does not register the keyframe factories a whole modifier needs.
- **Heads up for RL3:** until RL4 and RL5 make the draws read the reach, the section would change nothing on screen; RL3 can be built first, as the plan says, but the effect appears with RL4.

## 12. RL2 as implemented

Nothing that is drawn changes: no renderer asks for an element yet, and the default reach `{0}` / `{}` is what every modifier has.

- **Glint.** `GlintLayer` has a fifth component `reach` (no constructor without it, so a copy that forgets it does not compile); `GlintTable#contribute(..., reach)` (the old signature stays for the checks and uses the default), `delayFrom` and `forLimb` keep it, and `GlintTable#forElement(RenderLayerSet)` returns the same table when every layer reaches the element and a filtered one otherwise.
- **Colour.** `ColorPassPlan.Step` has `reach` and `maskReaches` (one per mask, same order; the constructor throws if the counts differ, so a mismatch is loud). The old constructors fill the defaults, which is what the synthetic glow steps of the outline renderers want. `Step#on` keeps both, `Step#forElement` drops the masks that do not reach the element (D-RL14: the effect is drawn in full there) and `ColorPassPlan#forElement` returns the same plan when nothing changes. `ColorTable` has an `add…` with a `reach` for each effect and for the mask (`Effect` and `Mask` carry it; the old methods use the default). The six colour modifiers and the mask pass `this.renderLayers.reach()`.
- **Outline (Geometry).** `OutlineGeometryLayer` has `membership` (the included layers of its modifier; no constructor without it) and the table keeps it through `withExtraGlow` and `OutlineFlatPass`. There is no `forElement` here: the shell is the element, RL4 reads its membership to ask each effect for **its** view.
- **Outline (Visual)** is untouched (role `NONE` until RL7).
- **Check:** `tools/check_render_layers.py` runs `RenderLayersCheck` (the views per element, the default returned as it is, the exclusion per element, the masks, the copies for a limb, `delayFrom`, `forLimb`, the membership). `check_glint`, `check_color_effects`, `check_color_migration`, `check_outline_geometry` and `check_modifier_type_contract` still pass.
- **Known failure not from this phase:** `check_color_modifiers` reports "color_mask: the Limb scope is for the effects, not the mask" (`ColorModifiersCheck` line 215 expects the mask to have no Limb scope, and the type has it). It fails the same without the changes of RL2.
- **Left for RL4/RL5:** the places that build a plan or a table outside the walks (`SoftTransparencyBrightness`, `ParticleColorPass`, the glow steps of the outline renderers) use the default reach; they ask for `forElement` only where an element is known.

## 13. RL3 as implemented

- **`UIModifierRenderLayersSection`** (`modifiers/ui/panel`): a foldable section "Render layers" (`UIModifierSections.section("render_layers", ...)`) with the list **Included** and, for a type whose role shows it, the list **Excluded** (D-RL3, P-RL1: a `SOURCE` shows only Included). Each list has a header with an add icon and one row per number: an integer trackpad (0 to 255) and a remove icon. The add icon opens a menu with the layers already used by the other modifiers of the stack (and 0) that the list does not have yet, and "Next free number".
- **First section (D-RL11).** `UIModifierPanel#mountLayout` adds it before the `enabled` row, so it is the first thing under the title; `fill` binds it from the role of the type (`IModifierType#getRenderLayerRole()`); a type with role `NONE` hides it.
- **Plain integers (D-RL8).** The trackpads of the numbers have no `expression(...)`, so they take no variable of the timeline. The trackpad still evaluates arithmetic without names (`1+1`) because the field does that for every trackpad; a text with a name is ignored. Not animatable: a change is written to the modifier (`renderLayers.included` / `excluded`) like the other values that are not keyed.
- **Notice for the empty list (D-RL7):** an orange text under the lists when the included list is empty, with its own sentence for a `SOURCE`.
- **A drag keeps its field:** the rows are rebuilt only when the list changes shape (add, remove, two numbers that merge); a drag on a number writes at every step without rebuilding, and `fill` does not rebuild rows that already match the value.
- **A tip on every control** (`UIKeys.FORMS_EDITORS_MODIFIERS_RENDER_LAYERS_TIP`: `included`, `included_source`, `excluded`, `add`, `remove`, `empty`, `empty_source`) plus the title, the two list names and "Next free number": 11 keys in the 22 languages, with no English copy in any of them (checked by script). The menu numbers are `IKey.raw` of the integer on purpose (data, not text).
- **Translations:** written for this change in each language; **not reviewed by a native speaker**. The terms follow what each file already uses (form, modifier). The least certain are the ones in scripts and registers I can check less (Arabic, Hebrew, Persian, Urdu, Thai, Vietnamese, Hungarian, Azerbaijani); worth a look by a speaker before release. `organize_lang.py --parity` still reports 505 missing keys in `zh_tw` and others that were there before this change (none of the 11 new ones).
- **Not seen in game.** It compiles and the client was launched, but the section was not opened in the editor in this session. To check: add a Glint and an Outline (Geometry) in the form editor and in the film (the lists, the add menu, the empty notice, that a Trail or a Shake shows no section, and the three hosts: form editor, replay and the modifier timeline).
- **Known until RL4:** the section changes the stored layers but nothing on screen yet.

## 14. RL4 as implemented

The Glint of a **cubic or BOBJ model form** reaches the base and each shell by the rule. Nothing else is read yet (colour is RL5; the other forms RL6).

**The decision table (every draw of a glint in `ModelFormDrawPipeline`, decided before editing):**

| # | Draw | Element | Decision |
|---|---|---|---|
| 1 | `GlintEquipmentPass.render` (held items, armor, head item of limbs without geometry) | base | the base view |
| 2 | `nearGlint` (the near pass of a soft BOBJ: surfaces and their glint) | base | the base view |
| 3 | `onOutline` (`SoftGlintDefer`: the glint over the outline of a form drawn in pieces) | shells | one pass per group of shells |
| 4 | `glintOver` (the glint over the outline, before the body) | shells | one pass per group, the group filter joined to `liveLayers` |
| 5 | `glint` (the glint of the body, with the shell redraw inside it when the shell has no pass of its own) | base and shells | whole: the old single pass; not whole: base pass, then one pass per group |
| 6 | the glint inside `shellColor` (the layers that are drawn after the pack) | shells | one pass per group, the group filter joined to `later` |

- **`GlintElementViews`** (`effects/glint/render`): `of(table, shells)` gives the glints that reach the base (`base()`) and, for each group of shells with the same membership, the glints that reach it. `isWhole()` is true when every glint reaches the base and every shell: **then every draw keeps its single pass, with the whole table and no filter, exactly as before** (a form with no render layer data is in this case). `eachShellGroup` runs a draw once per group with its view and the filter of its layers; `both` joins two filters.
- **`OutlineGeometryTable#memberships` and `#stylesOf`:** the groups and the filter of a group. The filter compares the style by identity and is applied by the redraw **after** the inflate of every shell is counted, so filtering does not move the shells.
- **Not touched:** the colour redraws on the shell (`shellEffects`, `first`, `added`, `shellOnly`, glow, luminous) draw as before; they are RL5. The soft gate (`glintTable != null` in the request of the soft queue) still uses the whole table: a glint that reaches nothing may still send the form through the queue, which costs nothing visible.
- **Queued draws:** the closures capture the glint table and the shell table at submit, and the views are made when the draw runs from those two, so a queued draw uses the snapshot of its frame.
- **Check:** `RenderLayersCheck` now also covers the groups, the filter, the views of a split and of a whole table, and the empty cases. `check_glint`, `check_outline_geometry`, `check_color_effects` and `check_modifier_type_contract` still pass.
- **To look at in game (not seen):** an outlined model with a glint in `{0}` and the outline in `{1}` (glint on the body only), the glint in `{1}` (outline only), in `{0,1}` (both, as today), and with the glint excluding `{0}`; then the same under Soft and No shading, with a shader pack, on a BOBJ model, and with two outlines in different layers.

## 15. RL5 as implemented

The colour effects (tint, paint, grade, alpha, their masks, and the glows and luminous paints of the live route) of a **cubic or BOBJ model form** reach the body (layer 0) and the shells by the rule. As with the glint, **when every effect reaches the body and the shells alike, nothing changes**: the old single pass runs.

- **`ColorElementPlans`** (`effects/color/render`): `of(formPlan, bounds, shells, formOpacity, bodyOpacity)` gives the plan of the body (`forElement(BASE)`), the plan of the shells (the first group of shells, see the limits), the opacity of the shells (`alphaOfForm` of their plan over the opacity the form had **before** the alphas) and `isWhole()`. `visibleIn(bounds)` is applied **after** the masks that do not reach an element were dropped, so an effect whose masks cannot reach the form costs nothing per element.
- **Alpha (D-OG27, P-RL6).** `ModelFormWorldDraw` applies to the draw colour only the alphas that reach the body (`ColorElementPlans.bodyOf`) and passes the opacity before them (`formOpacity`) to the pipeline, which fades the shells by the alphas that reach them: an alpha excluded from `{0}` fades only the outline, an alpha in `{0}` only the body. `renderModel` keeps its old signature (the opacity is then the colour's).
- **The pipeline (`ModelFormDrawPipeline`).** Each place that decided something about the shells now reads the plan and the opacity of the shells (`shellPlan`, `shellAlpha`, `shellTint`): the route of the outline (own pass or through the colour program), the glow of the outline, the glints over it (their opacity too), the silhouette of a translucent body, the pieces route (`shellEffects`, `shellColor`). When they differ from the body (`splitColor`):
  - the first draw is the body alone and the shells have **their own colour pass** (`shellFirstDraw`) before the body, followed by the glint over the outline, as the first draw put them;
  - the glows and luminous paints of the shells go before the body (`shellFirst`) or after it, with their own plan;
  - the body keeps its pass, its added passes and its luminous deferral.
- **Decision table (colour):** the plans at the head of `renderGeometry`; the soft request flags (the whole plan, conservative); the pieces callbacks (shell plan and tint); `meshDrawBody` (route of the outline, glow merge, added draw, first draw, own pass, glow opacity, glint timing and opacity, translucent silhouette, shell pass, shell added passes); the surfaces-only and brightness-only entries of a soft BOBJ (body: they draw the body).
- **Check:** `RenderLayersCheck` covers the plans of the body and the shells (default, `{1}`, `{0,1}`, no shells), the alpha of each element, and the mask that restricts only on the shell. The other checks still pass.
- **Limits** (section 9): limb-scope alpha follows the body, shells in different layers with different effects share one plan, the deferred luminous paint with a pack, and the editor preview. The first two are the ones worth deciding after RL6.
- **To look at in game (not seen):** the red tint in `{0}` and a second one in `{1}` with a mask on the upper half (blueprint verification 9); an alpha in `{1}` (only the outline fades) and in `{0}` (only the body); with the outline having a texture, Faces, rainbow; under Soft and No shading; with a shader pack; BOBJ; glow and luminous on the outline only.

## 16. RL6 as implemented

Done in two parts, since the author asked that the alpha reach every render layer and not follow the opacity of the body: **(a)** each group of shells of the model form has its own plan, opacity and limb opacities, and **(b)** every other form takes the render layers.

**(a) The model form, per group.**
- `ColorElementPlans` keeps the plan and the opacity of **each group** of shells (`groups()`), not of the first one; `isWhole()` is true only when the body and every group have the same effects and opacity (then the old single pass runs).
- `ShellOpacity` (a scoped source read by the shell renderer) gives each shell the opacity of the alphas that reach its render layers, **limb alphas included**: `ColorLimbAlpha#apply` returns the pose alpha each limb had before the body's limb alphas were written, and `ModelFormWorldDraw` passes it to the pipeline, which builds the source (`ColorElementPlans#shellOpacities`). So a Color Alpha in `{1}` fades only the outline, in `{0}` only the body, and the same on a limb. This is also the base for an opacity of its own for each outline later: it only needs a source that reads it.
- `ModelFormDrawPipeline` draws a colour pass per group (`shellFirstDraw`, `shellOnlyDraw`, the own pass of the outline per group with `shellColor(..., limit)`, `groupGlows` for the glow of the whole form per group), and the pieces route does the same (`shellPieces`). `OutlineGeometryTable#withExtraGlow(..., membership)` adds a glow to one group only.

**(b) The other forms.**
- **The body** reads `VanillaFormColorPass#planOf` (now the effects that reach layer 0), `GlintModifierPlans#bodyTableOf` and the body alpha: billboard, extruded, framebuffer, item, block, structure, label, mob and particle. The whole tables (`wholePlanOf`, `GlintModifierPlans#tableOf`) are read only by the shells and the model pipeline (checked by grep).
- **The shells** of every family are drawn once per group (once when nothing tells them apart) through `ShellGroupPasses#each`, which runs the family with the plan, opacity and glints of that group and makes `OutlineGeometryModifiers#tableOf` return only that group (`OutlineGeometryTable#onlyMembership`, which keeps the distance of the hidden shells). Families: the flat shell of billboard, extruded and framebuffer (`OutlineFlatPass`), the recorded hulls (block, item, structure: `OutlineRecordedHulls`), the text of the label (`LabelFormRenderer#drawOutline`), and the cuboids of a mob, block entity, item and structure (`OutlineMobShells`: its scope draws each group with its own layers, opacity, plan and glints, and `limbOpacity` takes the plan of the group).
- **Opacity before the alphas** is passed explicitly (`formOpacity`) to the hulls, the cuboid scopes of block, item and structure, and the model; the queued mob and the text recover it (`formOpacityOf`, see the limits).
- **Check:** `RenderLayersCheck` also covers the groups of plans and their opacities, the limb alpha of a shell, the table of one group at its distance and the recovery of the opacity. The other checks still pass.
- **Not seen in game.** Besides the cases of section 10: a billboard, an item, a block, a structure, a label and a mob, each with an outline in `{1}` and a glint, a tint and an alpha in `{0}` / `{1}` / `{0,1}`; two outlines in different layers with different tints; a limb alpha on a model outline.

## 17. RL7 as implemented

The **Outline (Visual)** is an effect (role `EFFECT`: both lists). Its lists choose which **elements** are in the silhouette its contour is made from. (Not to be confused with the glow of an Outline (Geometry), which is another thing and has its own halo.)

- **D-RL17 (the author, 2026-11-14): the Outline (Geometry) is one of the things the Visual outline can reach.** Until now the contour of the Visual outline was limited to the body of the form; from now on the shells of an outline (Geometry) are in its silhouette by the same rule as any effect, **the layer 0 included**. With the defaults (both in `{0}`) the contour of a form that has the two outlines now wraps the shell too: a **change of look that was asked for**, the only one of the series.
- **Body (layer 0).** `ModelOutlineRenderer` leaves the body out of the silhouette of an entry whose modifier does not reach layer 0 (the three captures: `captureModel`, and the two `captureLayer`). The default reach `{0}` reaches it.
- **Shells.** `captureShells` (called by `ModelFormDrawPipeline` after `captureModel`) draws the shells of an Outline (Geometry) with the mask program into the silhouette of the entries that reach their render layers, for the model form (cubic and BOBJ). An outline in `{0}` wraps the shells in `{0}` and the body; to keep a shell out of the contour, put it in a layer the Visual outline does not include, or exclude that layer.
- **One contour per render layer set (found in the first test in game).** The mask of the contour stores an id per silhouette and draws the contour of a root on the pixels that have another id; with the shells captured under the id of the body, body and shell were **one** silhouette and only its outer edge had a contour (the shell's). Now what belongs to the same render layers is one silhouette (the body and the shells in `{0}`: one contour around all, as in the default), and **each other set of layers has an id of its own** (`Entry#idOf`), so a Visual outline in `{0,1}` with the Geometry in `{1}` draws a contour around the body **and** another around the shell.
- **Lines inside the body (found in three tests in game).** They were not the overlays: they run along the **boundaries between the limbs** (shoulders, sides of the torso, waist, between the legs). The shell of a cube is an inverted box whose walls stand in front of the body, edge-on, along the edges of the cube; where two limbs touch, those edges are inside the silhouette. In the color pass of the outline (Geometry) the body is drawn over the shell, so they are hidden; in the mask of the contour, and in the glint over the shells when no glint reaches the body, nothing is drawn over them. Two attempts that looked at the texture (a cut by texel in the mask shader, commit `2100280c`, reverted; the shell built over the opaque texels for the plain redraws) did not remove them, because the texels there are opaque. The fix uses the mechanism the outline already has for a translucent body, **the silhouette of the body**: `outline_mask` has `UseMask` and `Sampler3` and discards where the silhouette is set, `ModelOutlineRenderer#captureShells` draws the shells with it. (The glint over the shells had the same idea added, `glintMask`, and it was **removed again**: once the real cause of its lines was fixed, see the next point, the glint of a layer that excludes the layer 0 stopped showing, and the mask was the only difference from the draw that works). Under a shader pack the body mask is not used (as for the color of the outline), so the lines may remain there. **Not seen in game.**
- **A bug of RL4 behind the glint lines (found in the fifth test in game, without a shader pack).** In the split glint draw (glints that do not reach the body and the shells alike) the shells were drawn **a second time, after the body, with the whole glint table and no mask**, even when their glint had been made before the body: `GlintElementViews#eachShellGroup` with no shells gives the whole table, and the draw was missing the guard `shellInGlint` that the whole path has. That after-body pass is what put the glint on the walls in front of the body (and on the shells of layers the glint does not reach). It is guarded now. The same pass ran with a shader pack, so the lines with a pack may be this too; the body mask of the glint is still not used under a pack (it would need the pack's program patched; the way without a patch would be to defer the glint of the shells to after the frame with the own program, as the layers of the outline do).
- **Domain.** `OutlineTable#contribute` takes the reach, `OutlinePart` carries it, and two outlines with the same style and a different reach are two parts (the limbs are no longer merged across reaches).
- **Check:** `RenderLayersCheck` covers the parts and their reach; `check_outline`, `check_outline_migration` and `check_outline_geometry` still pass.
- **Not implemented (not a limit of the system, see section 18).** The shells are captured for the cubic and BOBJ **model** form only; the other families (flat, hulls, mob cuboids, text) are not in the contour yet. The shells go through the mask program like the body, which has not been run.

## 18. RL8: close, and the study of the contour on the other families

**Close.** The limits of section 9 were walked: every row left is a decision or a reason, none is a form that ignores the render layers. The checklist of section 10 was rewritten as the one list for the in-game test. `how-to-modifier.md` (the section "Render layers") and the README say the series is implemented and not seen in game, and tell the author of a new draw path to read the **body** views and draw the shells **per group**.

**Study (read only): can the shells of the other families join the contour of an Outline (Visual)?** Yes, in principle; it is work that was not done, not a limit of the system.
- **Why it works for the model:** the mask of the contour is made by drawing geometry with `BBSPrograms::getOutlineMask`, a program of the vertex format of the model (`POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL`), and the shell renderer of a model takes the program as a parameter.
- **What the other families have:** each already has a path that draws its shells with **a program chosen by an effect pass** (`selected`), the one the glow uses for the halo capture and the redraws: `OutlineFlatPass#glowLayer(shader, ...)` (flat), `OutlineRecordedHulls#pass(...)` (hulls), the glow lambda of `OutlineMobShells` and `OutlineImmediateLayers#run` with its program (text). Supplying the mask program there would draw the shell into the mask.
- **Estimate:** flat shells: low to medium (a quad with the silhouette texture, as the framebuffer already captures a quad with `captureLayer(Supplier)`). Hulls: medium (own VAO, atlas UV, a mask for translucent forms). Mob, block, item and structure cuboids: medium to high (a long `drawLayer`, drawn at the close of a scope). Text: medium to high (grid geometry through `OutlineImmediateLayers`). Each needs the uniforms the mask program lacks to be guarded (the code mostly checks `getUniform(...) != null`), and none can be checked without the game.
- **Is it worth it?** Low to medium value (a Visual contour around a Geometry outline on a non-model form is a rare combination) and medium risk (GL state of four families, unverifiable here). **Recommendation:** do not implement before the in-game check of the model case (RL7): all of them share the idea, and if the mask draw of a shell fails there, the rest is wasted. If it works, start with the flat shells.

## 19. Next: the output layer and the invisible body

Implemented in [render-layers-output-layer-blueprint.md](render-layers-output-layer-blueprint.md) (OL1–OL6, every form family): a second list "Capa del contorno" for the outline modifiers, the removal of the Excluded list (D-OL3, which supersedes the Excluded column of section 8) and a form that is invisible but keeps its outlines.
