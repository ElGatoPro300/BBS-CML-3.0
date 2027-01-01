# Render layers: the output layer ("Capa del contorno") and the invisible body — blueprint

> **Status:** **Blueprint. OL1 ✅ (domain, section 8), OL2 ✅ (UI and strings, section 9), OL3 ✅ (section 10), OL4 ✅ (section 11), OL5 ✅ (section 12), OL6 ✅ (sections 13 to 13.4: every other form). All phases are implemented and none has been seen in game.** Decisions D-OL1 to D-OL6 were signed off in conversation (2026-11-15); the proposals P-OL1, P-OL2 and P-OL4 (section 3) were confirmed by the author (P-OL3 withdrawn).
> Related: [render-layers-blueprint.md](render-layers-blueprint.md) (the series this extends: D-RL5, D-RL17, D-RL18, sections 15 to 17), [outline-geometry-modifier-blueprint.md](outline-geometry-modifier-blueprint.md), [how-to-modifier.md](how-to-modifier.md) (section "Render layers").

## 1. Problem

1. **A form cannot be invisible and keep its outlines.** The author wants a Color Alpha plus render layers to make the **base form 100% transparent** while keeping its **Visual outline** (the contour of its silhouette), the **Outline (Geometry)** and a glint on it. Today it fails twice: (a) the contour of the Visual outline now follows the opacity of the element it outlines (the body), so it fades with the body, and (b) a form with alpha 0 is not drawn at all (`ModelFormSoftDraw#submit` returns before any draw), shells and glint included.
2. **A modifier that outlines one thing and is another thing needs two answers.** The single list of the series says both which layers a modifier **acts on** and which layers it **belongs to**. For an effect that is fine; for the Visual outline they differ: it acts on the body (`{0}`) but its contour should be able to live elsewhere (`{1}`), or an alpha in `{0}` always fades it.
3. **The Excluded list is redundant.** Since D-RL18 the excluded layers are taken away from the included ones, so excluding a layer is the same as not including it. It only costs vertical space in every inspector.

## 2. Signed-off decisions

| # | Decision |
|---|---|
| D-OL1 | **Option B: a field "Capa del contorno" (output layer).** The Outline (Visual) gets a second list of layers, the layers its **contour belongs to**, apart from the list of the layers it **outlines** (its silhouette). The effects that reach elements by layer (a Color Alpha, a glint, a tint) reach the contour through this list. Its default is `{0}`, so by default the contour fades with the body, as it does today. |
| D-OL2 | **The Outline (Geometry) has no new field** in the data: its included list already is the layers its shells belong to (role `SOURCE`). Its inspector shows that list **with the same name, "Capa del contorno"**, so both outlines say the same thing in the same words. |
| D-OL3 | **The Excluded list is removed** from the data and from every inspector (it is the same as not including the layer). The space it took is given back. |
| D-OL4 | **Future modifiers.** Any modifier that **draws something of its own that other effects can reach** (a visual effect with an output: an outline, and, if one is added, a halo or a shell-like effect) takes the same field: a list for what it acts on and a list for the layer of what it draws. It is a rule of `how-to-modifier.md`, not only of the outlines. A modifier that only acts on what exists (a Glint, a tint, an alpha) keeps one list. |
| D-OL5 | **No migration of the Excluded list.** Nobody has used this version yet, so the list is simply removed from the data and the code: an old file with an `excluded` key is not read specially (the key is ignored). |
| D-OL6 | **It is for every form.** The output layer, the invisible body and the contour of the outlines are to work on **all the forms** once the whole blueprint is done (the model form first, then each other family: phase OL6). The limits of section 7 are the way there, not the end. |

## 3. Proposals to confirm

| # | Proposal | Why |
|---|---|---|
| P-OL1 | **Names.** In the Visual outline the first list is **"Capas que contornea"** and the second **"Capa del contorno"**; in the Geometry outline the only list is "Capa del contorno"; in an effect the only list is "Capas incluidas" (today's name). The role of the type picks the labels. | One list per concept, named for what it does. |
| P-OL2 | **Role `BOTH` is the Visual outline**, with the two lists; `SOURCE` (Geometry) shows one list named "Capa del contorno"; `EFFECT` shows one named "Capas incluidas". `RenderLayerRole` gets the labels. | The role already exists (D-RL3, P-RL1). |
| P-OL3 | *(withdrawn: no migration, see D-OL5)* | |
| P-OL4 | **Where the contour reads its opacity.** The opacity of the contour is the one of the **element that is its output layer** (`plan.forElement(output).alphaOfForm(...)`), not the one of the body. With the default `{0}` it is the body, as now. | It is the natural reading of "the contour belongs to these layers". |

## 4. Design

### 4.1 Domain

- `ValueRenderLayers` keeps `included` and gets `output` (a `ValueRenderLayerSet`, default `{0}`, stored only when not the default, as the rest). `excluded` and the subtraction go away: `RenderLayerReach` becomes the included set alone (`reaches` = the element shares a layer with it); nothing reads an old `excluded` key (D-OL5).
- `RenderLayerRole` gets the labels of P-OL1 and says which lists it shows: `EFFECT` (included), `SOURCE` (the layers of the output, stored in `included`), `BOTH` (included and output).
- `OutlineTable` carries the output layer of each contribution, as it carries the reach: `OutlinePart` gets `output`.

### 4.2 The contour and its opacity (client)

- `ModelOutlineRenderer` computes, when it begins, the opacity of the element of the output layer of each entry (`ElementOpacities` today holds the body and each group of shells; it gets one value per set of layers an entry can have as its output). The alpha of the contour is multiplied by it instead of by the opacity of the body.
- **The silhouette is captured even if the body is not drawn.** With a body at alpha 0 the mask would discard it (the program discards by alpha below 0.1): the capture of a body whose silhouette is needed uses alpha 1, and what the contour shows is decided by its own opacity.

### 4.3 The invisible body (client)

- **The form is not discarded when something must still show.** `ModelFormSoftDraw#submit` returns early when the opacity of the body is hidden; it must not when a group of shells has an opacity above 0 (the Outline (Geometry), its glint) or when a contour has one. The draw then **leaves out the calls that draw the body** and keeps the shells and the glint of the shells.
- **The inner faces of the shell must be hidden by the silhouette of the body**, because nothing is drawn over them: an inverted box with no body shows as a filled silhouette. The mechanism exists for a translucent body (`bodySilhouette`, `UseMask`, `UseBodyMask`); an invisible body is its extreme case. The contour already uses it for the shells (fix of the lines inside the body).
- Under a **shader pack** the glint over the shells has no body mask without patching the pack (see section 17 of the main blueprint); the way without a patch is to defer it to after the frame with the own program. Until that is done, the invisible body with a glint on the outline under a pack is a **limit**.

### 4.4 Other forms (D-OL6)

The **inspector, the data, the output layer and the opacity of the contour of the body** are not specific to the model form: the contour already reads the opacity of the form from `FormRenderer` for every form. What is specific is **drawing without the body and the shells of each family**: the flat shells (billboard, image, extruded, framebuffer), the recorded hulls (item, block, structure), the cuboids of a mob, block entity, item and structure, and the text of a label each draw their outline in their own way, and the **shells of those families are not in the contour of a Visual outline yet** (section 17 of the main blueprint: studied, not implemented). So the model form comes first (OL1 to OL4) and every other family follows in OL6, family by family, in this order of estimated effort: flat, hulls, text, cuboids of a mob. A form that has no outline (a particle, an empty form) needs nothing but its opacity.

## 5. Phases

One phase per request, each compiled and checked by script; the author tests at the end. **Difficulty is for the implementing agent.**

| Phase | Difficulty | Content | Reasoning and traps |
|---|---|---|---|
| **OL1 ✅** | Medium | Domain: `output` on `ValueRenderLayers`, `excluded` removed (no migration), `RenderLayerReach` as one set, the output layer in `OutlineTable` and `OutlinePart`. Checks updated. | `excluded` is used by `RenderLayerReach`, `ModifierTypeContractCheck`, `RenderLayersCheck` and the UI: search for each use. The round trip must write no `excluded` and ignore the key if it is there. The default `{0}` of `output` is not stored. |
| **OL2 ✅** | Medium | UI: the Excluded list is gone; the labels come from the role; the Visual outline shows the two lists. Strings in the 22 languages (new keys: the names of the lists and their tips; removed: the excluded ones). | The localization rule of `AGENTS.md` applies: the 21 translations are written for each new string and reviewed in their language; remove the dead keys in every file. A section with two lists changes the layout in the three hosts (form editor, replay, modifier timeline). |
| **OL3 ✅** | Medium–High | The contour reads the opacity of its output layer (P-OL4) and captures the silhouette of the body with alpha 1 when the contour has opacity. | `ElementOpacities` is read in `capture` and in `captureShells`; keep the default exactly as it is (output `{0}` = body). Watch the double count of the context opacity (the entries are no longer faded by it in `entriesOf`). |
| **OL4 ✅** | **Very high** | The invisible body: `submit` does not discard when shells or a contour must show; the body calls are left out; the shells use the silhouette mask; the glint of the shells keeps working. Model form only. | The pipeline has many routes (live, Soft, No shading, queued replays): list every call that draws the body (`model.render`, the `first`, `added` and `draw` draws, the surfaces-only entry) and decide each in a table before editing. The soft queue replays with a snapshot: the flag "body hidden" must be in what is captured. The silhouette must be drawn even if the body is not (it is its own draw). Under a pack the limit above applies. |
| **OL5 ✅** | Low | Docs: `how-to-modifier.md` (D-OL4: the output layer rule and the labels), README, the verification list below, the limits. | Update the main blueprint: D-RL5/D-RL18 say the excluded list is gone; section 8 loses the Excluded column. |
| **OL6 ✅ (6a shared, 6b flat, 6c hulls, 6d text, 6e mob cuboids)** | High (one family at a time) | The other forms (D-OL6): for each family, (a) its shells join the contour of a Visual outline (mask program, body silhouette, as the model form), (b) its outline and glint are drawn without the body, and (c) the form is not discarded at alpha 0 when something must show. In the order of 4.4. | The same checklist per family as the form parity rule asks. Each family has its own program choice (`selected`), body mask and queue; decide every draw in a table first. Do the model-form checks again on each. One family per request. |

## 6. Verification list (for the author, in game)

1. **Nothing changes by default:** forms and films with Glint, colour, alpha and outlines. (An Excluded list from the test versions is ignored.)
2. **The inspector:** no Excluded row anywhere; the Visual outline shows "Capas que contornea" and "Capa del contorno"; the Geometry outline shows "Capa del contorno"; the effects "Capas incluidas". Language switch.
3. **The contour fades with the body** by default (output `{0}`): a Color Alpha in `{0}` from 100% to 0%.
4. **The invisible body:** Color Alpha `0` in `{0}`; Visual outline outlines `{0}` with its output in `{1}`; Outline (Geometry) in `{1}` with a glint in `{1}`: the body is gone and the contour, the Geometry outline and the glint stay. Check there is no filled silhouette inside the Geometry outline, no lines inside, and that it works in a film and under Soft and No shading.
5. **A shader pack:** the invisible body with the contour and the Geometry outline (the glint under a pack is the known limit).
6. **A form with alpha 0 and no outline:** it is still not drawn (no cost, no depth written).

## 7. Table of limits (consolidated after OL6)

Every limit left by OL3 to OL6, in one place. "Open" means it has no solution implemented; the detail of each is in the section of its phase. None has been seen in game. **Solvable** is the assessment from reading the code, not a promise.

| # | Case | Limit | Phase | Solvable? |
|---|---|---|---|---|
| 1 | Invisible (or translucent) body with a glint on the shells, under a **shader pack** | **Closed (13.5 to 13.7), not seen in game.** Left only: a draw already inside a replay of a queue keeps the old route | OL4, OL6c, OL6e, 13.5 to 13.7 | Not worth it |
| 2 | Invisible body with shells under **Soft** sorting or **No shading** | **Closed (13.9, 13.12), not seen in game** | OL4, 13.9, 13.12 | n/a |
| 3 | A form whose limbs are hidden by **limb alphas** only | **Closed (13.9, 13.12), not seen in game** | OL4, 13.9, 13.12 | n/a |
| 4 | Draws **queued** (Soft, No shading, post-composite) on the flat, hull and mob families | **Closed (13.8), not seen in game.** What stays: a soft form is not sorted with its contour (the contour is captured at the call) | OL6b, 6c, 6e, 13.8 | By design |
| 5 | **Walls** of a flat shell ("Walls in flat parts") | Not in the mask, only the ring; seen edge-on they add nothing to the silhouette | OL6b | Not needed |
| 6 | **Flat cuboids** of a mob (tail, sheet) | **Closed (13.8), not seen in game** | OL6e, 13.8 | n/a |
| 7 | The **filters** of the outline (minimum size, omit inner faces, walls) on the contour of a mob | **Closed (2026-11-23), not seen in game.** `drawMask` builds the boxes with the same `keep` map as the shells (`OutlineMobFilters.select` over the cuboids of the layer) | OL6e | n/a |
| 8 | Contour of a hull or a mob: **only the outermost layer** of each group | The inner layers are inside it, so the silhouette is the same | OL6c, 6e | Not a limit in practice |
| 9 | Contour of a flat form or a text: **cost** | **Closed (13.10), not seen in game**: one buffer for every outline that reaches the group. What stays is the buffer of a framebuffer or a text that changes, which is made once a frame by nature | OL6b, 6d, 13.10 | By design |
| 10 | Text: the outline is drawn **once per group** of shells | **Reclassified as by design (13.11); no code change.** Splitting by group is what gives each group its own contour (its own id in the mask), so it cannot be avoided while a Visual outline is active and the text has several groups; with one group nothing changes. The shadow of the text **is** in the contour, as part of the body (it is drawn through the layers outside the scope of a group). The glow of an outline goes to the silhouette of its group too, with the same glyphs: only a cost | OL6d, 13.11 | n/a |
| 11 | Several Visual outlines on one **flat form** | **Closed (13.10), not seen in game** (the flat forms through `captureLayer(Supplier)`; the capture of vanilla layers keeps handing the layer to the first entry) | OL6b, 13.10 | n/a |
| 12 | A group of bones of a mob with an **invisible Alpha of its own** | Draws no shells (a hidden bone has no outline, as before) | OL6e | By design |
| 13 | Default output `{0}` | The contour still fades with what it surrounds; keeping the outline of an invisible body needs another output layer | OL3 (§10) | By design (nothing existing changes) |
| 14 | A Visual outline on a **billboard, image, video or extruded** form | Now draws a contour, where it drew nothing before (a change of behaviour, not a limit) | OL6b | n/a |

**Order if any is to be closed:** 1 (cheapest, needs a pack), then 4 and 6 (the ones a user is most likely to meet), then 2.

## 8. OL1 as implemented

- **`RenderLayerReach`** is the included set alone (`reaches` = the element shares a layer with it); `RenderLayerSet#minus` was removed with the subtraction (nothing else used it).
- **`ValueRenderLayers`** has `included` and `output` (default `{0}`, stored only when not the default); `excluded` is gone from the data, so an old key is ignored (D-OL5). `reach()` is built from `included`.
- **`RenderLayerRole`** shows one list per role in the data (the labels come in OL2); `showsExcluded` is gone.
- **`OutlineTable#contribute`** takes the output layer, **`OutlinePart`** carries it, and two outlines with the same style and another reach or output layer are two parts. `OutlineModifier` passes `renderLayers.output`. The Outline (Geometry) needs nothing: its `included` already is the layer of its shells (D-OL2).
- **The Excluded list is out of the inspector now** (done here, not in OL2, so the code compiles): `UIModifierRenderLayersSection` shows only the included list, and the keys `render_layers.excluded` and `render_layers.tip.excluded` were removed from the 22 languages and from `UIKeys`. OL2 adds the labels per role, the second list for the Visual outline and its strings.
- **Checks:** `ModifierTypeContractCheck` (the rule with one set, the round trip of `output`) and `RenderLayersCheck` (a tint in `{1}`, the output layer in the parts of the outline) updated; the other checks of the series pass.
- **Real limits of this phase:** none. Nothing reads `output` yet (OL3 does), so the field has no effect on screen.


## 9. OL2 as implemented

- **The section is built per role** (`UIModifierRenderLayersSection`): `EFFECT` shows one list, "Included"; `SOURCE` (Outline Geometry) shows one list, "Contour layer", bound to its `included`; `BOTH` (Outline, Visual) shows two lists, "Outlined" (bound to `included`) and "Contour layer" (bound to `output`). Each list has its own tip and, when empty, its own notice under it.
- **`OutlineModifierType`** now declares the role `BOTH`; the layers in use that the add menu offers include the `output` layers of the stack.
- **Strings:** six new keys (`render_layers.outlines`, `.output`, `.tip.outlines`, `.tip.output`, `.tip.empty_outlines`, `.tip.empty_output`) in the 22 languages, each written in its language. The translations were reviewed by meaning and terminology against the existing render-layers strings of each language; the less common ones (Azerbaijani, Hungarian, Urdu, Persian, Hebrew, Thai, Vietnamese) deserve a native look.
- **Checks:** compile of the client, `RenderLayersCheck`, `ModifierTypeContractCheck`, `OutlineCheck` and `OutlineGeometryCheck` pass. Not verified in game (the author tests at the end).
- **Real limits of this phase:** none. The "Contour layer" of a Visual outline is stored but nothing reads it until OL3, so changing it has no effect on screen yet.

## 10. OL3 as implemented

- **`ModelOutlineRenderer`**: each `Entry` carries the output layer of its part. `ElementOpacities` keeps the color plan of the form and its opacity, and answers `of(set)`: the body for `{0}`, else `plan.forElement(set).alphaOfForm(opacity)` (the Color Alpha modifiers that reach those layers, so an alpha in layer 5 fades a contour whose output is 5).
- **The factor of a capture** goes through `contourOpacity`: with the **default output `{0}`** it is the opacity of the element captured (the body, or the group of shells), exactly as before; with **another output** it is the opacity of the element in that layer, whatever the body or the shells have. It covers every capture of the renderer (`captureModel`, `captureShells`, `captureLayer`, the routed mob draws).
- **The silhouette of the body** is drawn with alpha 1 when the output is not `{0}` (`captureModel`), so a body at alpha 0 still gives the contour its shape; the contour shows or hides only by its own opacity. The default keeps the colour of the form.
- **Checks:** client compile, `RenderLayersCheck`, `ModifierTypeContractCheck`, `OutlineCheck`, `OutlineGeometryCheck`, `ColorEffects`, `GlintCheck` pass. Not verified in game.
- **Real limits of this phase:** (1) with the default output the contour still fades with the elements it surrounds (kept on purpose, so nothing existing changes); the way to keep an outline of an invisible body is to give it another output layer. (2) The silhouette alpha 1 is applied in the model form's `captureModel` only; the other families keep their own capture until OL6. (3) The body itself is still discarded by `ModelFormSoftDraw#submit` at alpha 0, but the capture runs after it and does not depend on that: what is hidden is the body, not the contour (OL4 deals with the shells and the glint).

## 11. OL4 as implemented (the invisible body, model form)

**Table of the routes that draw the body** (decided before editing, as the phase asked):

| Route | Decision when the body is hidden |
|---|---|
| `ModelFormSoftDraw#submit` (discards HIDDEN) | Not discarded when `Request#bodyHidden`: it returns `false` at once, so the pipeline draws the form live. |
| Soft queue and post-composite (No shading) entries, BOBJ soft draw | Not reached: a hidden body is never queued (see the limits). |
| `draw` lambda of the surface pass (`model.render` with the effects of the colour plan) | The body draw is left out; the pass still runs, so the `first` and `added` lambdas keep drawing the shells. |
| `added` (body, then the PAINT redraw of the shells) | The body is left out, the shells stay. |
| `first` (shells FIRST, glint over them, body) | The body is left out; the shells and the glint over them stay, with the mask of the silhouette. |
| The glint of the body (`glint`, `views.base()`) | Skipped whole. The glint of the shells is drawn before the body, in its own pass, and does not depend on it. |
| `drawDepth` (depth of the hull) | Skipped: an invisible body must not hide what is behind it. |
| Luminous paints after the pack (`deferLuminous`), the surfaces-only entry, the stamp | Not drawn / not reached (they belong to the body). |
| `bodySilhouette`, `OutlineBodyMask`, `captureModel` | **Not touched**: they are their own draws of the body (flat white, alpha 1) and are what hides the inner faces of the shells and gives the contour its shape. |

- **When it applies** (`ModelFormDrawPipeline#renderGeometry`): the form is drawn live and without the body when the draw is not a preview, not picking, not the shadow pass, the form has shells, the opacity of the body is HIDDEN and at least one group of shells has an opacity that is not (a Color Alpha in another layer). In any other case the form is discarded exactly as before.
- **Inner faces of the shells:** `shellColor` treats a hidden body as translucent (`translucent |= bodyHidden`), so the shells go through the silhouette of the body (the own program, or the pack route that already exists for a translucent body); in the first draw with colour effects the mask is made too (`bodyOff` in the condition of `firstMask`). Nothing is filled in the silhouette and there are no lines inside.
- **Flag:** a private field of the pipeline (`bodyHidden`) set around `submit` and the live draw; `meshDrawBody` reads it once into `bodyOff`. The queued replays never have it, since a hidden body is not queued.
- **Checks:** client compile, `RenderLayersCheck`, `ModifierTypeContractCheck`, `OutlineCheck`, `OutlineGeometryCheck`, `ColorEffects`, `GlintCheck`, `BobjSoftCheck`, `SoftOpacity`, `ModifierStackGateCheck` pass. Not verified in game.
- **Real limits of this phase:**
  1. **Under a shader pack** the glint of the shells has no body mask (the limit already in the table): with an invisible body the glint over the Geometry outline can show on faces inside the body. The way out is the deferred glint with the own program.
  2. **Soft sorting and No shading:** an invisible body with shells is drawn live, not sorted in the soft queue, and a form (or limb) with No shading is not withheld from the pack pass: its shells take the light of the pack. Shells with partial opacity are drawn in order of the stack, not back to front.
  3. **A body with some limbs visible** (limb alphas) is not "hidden" (the form alpha is what decides); a form whose every limb is hidden by a limb alpha keeps its old behaviour.
  4. Other families: OL6.

## 12. OL5 as implemented (docs)

- **`how-to-modifier.md`**: the rule (included list, optional output list, no excluded), the role table (`EFFECT` one list, `SOURCE` "Capa del contorno", `BOTH` two lists, Outline Visual), the defaults, the output layer paragraph (it is no longer "planned"), the anti-pattern and a row in the change table.
- **`render-layers-blueprint.md`**: D-RL3 and D-RL5 say the excluded list is gone (D-OL3); section 19 says OL1–OL5 are implemented. The historical sections 8 and 9 (the Excluded column, the old checks) are left as the record of RL1–RL8.
- **`README.md`**: status of both blueprints.
- **Not done on purpose:** nothing in the code; the verification list (section 6) and the table of limits (section 7) are already current with OL4.
- **Real limits of this phase:** none (docs only). OL6 and the limits of section 7 remain.

## 13. OL6 (started): what was done and what each family needs

**6a ✅ (shared by every family): the silhouette does not depend on the alpha of what is captured.** The mask program has a uniform `SolidAlpha`; `ModelOutlineRenderer` sets it to 1 for an entry whose output layer is not `{0}`, so a capture whose vertices have alpha 0 (an invisible body, on any family that goes through `captureLayer`, or the model form) still gives the contour its shape, and the contour is shown by its own opacity only (OL3). With the default output it is 0: nothing changes. This replaced the solid-colour copy of OL3 in `captureModel` (one mechanism instead of two). Compile and checks pass; not seen in game.

**Findings of the study of the families (read from the code, nothing run):**

| Family | Body in the contour today | Invisible body | Shells in the contour | What is left |
|---|---|---|---|---|
| Model (cubic, BOBJ) | Yes | Done (OL4) | Done (RL7) | Nothing |
| Framebuffer | Yes (`captureLayer(Supplier)`) | The flat shells are hollow rings, and at alpha 0 the form is drawn live (it is not soft), so its shells already draw; the quad at alpha 0 writes nothing | **Done (6b)** | Nothing |
| Billboard, Image, Video, Extruded | **Was no** (own immediate draw, not through a `RenderLayer`); **done (6b)** | Same as the framebuffer | **Done (6b)** | Nothing |
| Item, Block (hull), Structure | Yes, through vanilla layers (the mixin) | **Done (6c)** | **Done (6c)** (a block or item that draws cuboids, a chest or a shield, is the mob family) | Nothing |
| Mob (cuboids of a mob, block entity, item, structure) | Yes, through vanilla layers | **Done (6e)** (block entity and item cuboids were already drawn live at alpha 0) | **Done (6e)** | Nothing |
| Label (text) | Yes, while it is drawn (the layers of the game) | **Done (6d)**: the study was wrong, `LabelFormRenderer:979` is only the background | **Done (6d)** | Nothing |
| Particle, empty | n/a | n/a | n/a | Nothing |

**Why the rest of OL6 was not done in this request:** it is four independent pieces of GL work (each with its own program, queue and discard) that cannot be checked here, and the study of RL8 recommended not starting them before the author sees the model-form mask draw of a shell work in game: all of them are the same idea. If it works, the order of section 4.4 stands (flat, hulls, text, cuboids of a mob), one family per request.

**Real limits of this phase:** the shells of the non-model families are still not in a Visual contour, and the invisible body is only done in the model form (the families above discard or draw nothing of their shells at HIDDEN, except the flat ones, which keep them).

### 13.1 OL6b: the flat family (billboard, image, video, extruded, framebuffer)

- **`OutlineFlatContour`** (new, `outline/geometry`): `quad(...)` builds the quad of a flat form (both faces) as a buffer of the vertex format the flat draws use, and `captureShells(...)` hands the shells of the Outline (Geometry) to `ModelOutlineRenderer#captureFlatShells`. Each group of shells (the ones in the same render layers) is its **outermost layer**: the same hollow ring the shell is drawn with (`OutlineFlatPass#prepare`, now package-private, and the new `OutlineFlatPass#buffer`, split out of `emit`), with the UV that read the silhouette of the image grown by the width. The mask program cuts it by that texture's alpha.
- **`ModelOutlineRenderer#captureFlatShells`**: for each group of shells, the entries that cover the form (a flat form has no limbs) and reach its render layers take it, each group under an id of its own (so a Visual outline in `{0,1}` makes one contour around the image and another around the ring, as for the model) and with the opacity of its group, or of the output layer of the entry (OL3).
- **Body of the billboard (and image, video) and of the extruded form.** **A change of behaviour, found in the study:** these forms were **not in the contour of a Visual outline at all** (they never went through a `RenderLayer` nor called the capture). Now `renderQuad` and `renderModel` capture their quad (the extruded form: the quad of the image in the middle plane, as its Outline (Geometry) takes it), as the framebuffer always did. A Visual outline on a billboard or an extruded image now draws a contour where before it drew nothing.
- **Invisible body (b, c), by reading the code:** a flat form at alpha 0 is not soft (HIDDEN is not SOFT), so it is drawn live, its shells (hollow rings, they never filled the image) are drawn by `ShellGroupPasses` with their own opacity, and the quad at alpha 0 is cut by the alpha test of the programs. Nothing was changed for it; it needs the in-game check. With the default output the contour fades with the body, as before.
- **Checks:** client compile, `RenderLayersCheck`, `OutlineCheck`, `OutlineGeometryCheck`, `GlintCheck`, `ColorEffects`, `ModifierTypeContractCheck` pass. Not seen in game.
- **Real limits of this phase:**
  1. The **walls** of the shell (the option "Walls in flat parts") are not in the mask, only the ring: seen edge-on they add nothing to the silhouette.
  2. The shell capture runs once per entry that reaches the group and rebuilds the ring each time (for a framebuffer, whose image changes every frame, that includes its silhouette field): the cost is one per Visual outline.
  3. A **soft** flat form (alpha between 0 and 1) is captured at the moment of the draw call, not when the soft queue replays it, as before for the framebuffer; the contour is not sorted with it.
  4. `captureLayer` hands the body to the first entry that covers the form and reaches the layer 0, as it did for the framebuffer: several Visual outlines on one flat form share it (existing behaviour, not touched).

### 13.2 OL6c: the recorded hulls (block, item, structure)

- **Shells in the contour.** `OutlineRecordedHulls.draw` (both overloads: the key of a block or an item, and the handle a structure keeps) calls `captureContour` first. For each group of shells it takes the **outermost layer** (`OutlineFlatContour#outermost`) and draws the hull at that width into the mask with `BBSPrograms.getOutlineMask()` (`ModelVAORenderer.renderRange` with the VAO the shell already has), with the **front faces culled** as the hull is drawn, the atlas bound when the layer asks for the transparency and a white texture when not. The far faces lie behind the form, so only the rim is seen outside of it, and there are no lines inside (the form is nearer, in the same mask view). `ModelOutlineRenderer#captureShellDraws` (new, shared with the flat family) picks the entries that cover the form and reach the group, with an id and the opacity of the group, or of the output layer of the entry.
- **A sprite** (a generated item): the same ring as the flat forms, in the plane of the sprite (`captureSprite`, with the union of the frames of an animated one).
- **Invisible body.** For a block or an item at alpha 0 the form was already drawn live (nothing discards it) and the hull of a group with opacity was drawn; what was missing: with a body that writes no depth the **far faces of the hull showed** (the hull relied on the body to hide them). `drawGroups` now asks for the **silhouette mask** whenever the body is HIDDEN (`bodyHidden`), as it already did for a translucent body, so the color and the glint of the hull stay inside the rim.
- **Structure.** It discarded the whole form at HIDDEN. Now, when a group of shells has an opacity (`shellsShow`), the blocks, their glint, their luminous paints and the block entities are left out and only the hull is drawn (with the mask above); with none, it is discarded as before. Picking and the shadow pass are untouched.
- **Checks:** client compile, `RenderLayersCheck`, `OutlineCheck`, `OutlineGeometryCheck`, `GlintCheck`, `ColorEffects`, `ModifierTypeContractCheck` pass. Not seen in game.
- **Real limits of this phase:**
  1. **Under a shader pack** the mask of the silhouette for the glint of the hull needs a program of the pack that reads it (`PackBodyMask.supports`); when it does not, a hull with an invisible body has **no glint** there (the existing rule of `glint(...)`: no glint is better than a glint on faces that are not seen).
  2. The contour takes **only the outermost layer** of each group: the inner layers of an outline with several are inside it, so the silhouette is the same.
  3. A block or an item **queued** in the soft queue or after the frame (No shading, Soft) is drawn when the queue replays, outside the scope of the form: its shells are not in the contour then (as for the flat forms).
  4. A block entity block (a chest) or an item with a built-in model (a shield) draws **cuboids**: it is the mob family, still pending.

### 13.3 OL6d: the text (label)

- **Correction of the study:** the `color.a <= 0` of `LabelFormRenderer` (line 979) is the **background** (`renderShadow`), not the text. The text and its outline are never discarded as a form: `drawVisible` just skips a draw whose alpha is under 4/255, and `drawOutline` runs whatever the opacity of the body. So a text with the alpha of its body at 0 already draws the shells of a group with opacity (by reading; to check in game).
- **The shells of a text already went to the contour, wrongly.** The outline of a text is the text drawn again (copies shifted around it) through the layers of the game, so the mixin captured those copies as if they were the body: a Visual outline that reaches `{0}` took shells of other layers, and one that reaches only another layer took none. Now `ShellGroupPasses#eachByMembership` (new; `Pass` carries the `membership`) draws the outline once per group of shells even when the effects are alike, and `ModelOutlineRenderer#withShellScope` sends the layers of that draw to the entries that reach the group, under the id of the group and with its opacity (or the output layer of the entry, OL3). Inside the scope nothing goes to the body.
- **The body of an invisible text.** A text with no opacity draws no layer, so nothing reached the contour. When the contour is active and the body is under 4/255, `OutlineTextContour#captureBody` makes a buffer from the **glyph quads** the glint already keeps (`LabelFormRenderer#glyphQuads`, refactored out of `drawGlint`), with the atlas of the glyphs for the texels, and captures it like the framebuffer's quad. With the default output the opacity of the contour is the body's, 0, and nothing is drawn.
- **Checks:** client compile, `RenderLayersCheck`, `OutlineCheck`, `OutlineGeometryCheck`, `GlintCheck`, `ColorEffects`, `ModifierTypeContractCheck` pass. Not seen in game.
- **Real limits of this phase:**
  1. The outline of a text is drawn **once per group of shells** also when the effects are alike (only for the text); with several groups that is one pass of copies for each, where it was one. A text with a single group (the usual case) draws as before.
  2. Inside the scope of a group everything the draw puts through the layers goes to its silhouette, the glow of the outline included (the same glyphs, so the same silhouette).
  3. The contour of an invisible body is made from the quads of the text when it was drawn last (cached by lines); a text that changes every frame rebuilds them every frame, as its glint does.
  4. The shadow of the text (its offset copy) is not in the contour: it is drawn through the layers as part of the body, as before.

### 13.4 OL6e: the cuboids of a mob (mob, block entity, item with a built-in model)

- **Shells in the contour.** `OutlineMobShells.Scope` knows the render layers of the group it draws (`membership`, from `GroupPass`, or the only one of the table). At the start of `drawGroup` it calls `captureContour`: the **outermost layer** of the group, a box around each cuboid of the bones that have it (`cuboidsOf(layer)`, built with the same `build` the shells and the body mask use), is drawn into the mask with the mask program, **seen from inside** (the culling on, as the shells are drawn) and **cut by the silhouette of the body** (`ModelOutlineRenderer#withBodyMask`, now public, with `bodyMask` the scope already makes), so only what stands outside of the mob is in it and there are no lines inside. Texture by group as the shells have it (white when the UV of the cuboid are not complete). `ModelOutlineRenderer#captureShellGroup` (new; `captureShellDraws` uses it) gives it to the entries that cover the form and reach the group, under the id of the group and with its opacity or the one of the output layer.
- **Groups by render layers.** When the table has several memberships and an outline scope is open, `begin` splits the groups by membership even if the effects are alike (as the text does), so each takes the contour by its layers; with one membership the scope does not split.
- **Invisible body.** The mob discarded itself at HIDDEN (twice: the whole mob, and each group of bones). Now, when a group of shells has an opacity (`shellsShow`), `drawWithoutBody` draws the mob with **no colour and no depth** (the draw `captureOutline` already makes for a queued mob) so the scope collects its cuboids, and the shells are drawn when it closes with the mask of the silhouette of the body (it already hides the inner faces: `renderMask`). The contour takes the body at the opacity of its output layer (the context does not fade it). With no group with opacity the mob is discarded as before. A block entity or an item with a built-in model was already drawn live at alpha 0 (the layers discard what is nearly transparent), so it needed nothing.
- **Checks:** client compile, `RenderLayersCheck`, `OutlineCheck`, `OutlineGeometryCheck`, `GlintCheck`, `ColorEffects`, `ModifierTypeContractCheck` pass. Not seen in game.
- **Real limits of this phase:**
  1. The **flat cuboids** (a part with no thickness that the flat pass outlines: a tail, a sheet) are not in the contour of the shells; their body is.
  2. A mob **queued** (translucent, No shading) draws its shells at the close of its queue entry, outside the scope of the form: they are not in the contour then (as for the flat and hull families).
  3. **Under a shader pack** the glint over the shells of an invisible mob depends on the patched program of the pack (`PackBodyMask`), as for the model.
  4. The cuboids filters of the outline (minimum size, omit inner faces) are not applied to the contour: the silhouette is the whole box.
  5. A **group of bones with an Alpha of its own** that is invisible draws nothing of its shells (a hidden bone has no outline, as before).

### 13.5 Limit 1, the model form: the glint over the shells of an invisible body under a pack

- **Cause.** With a pack, a translucent or hidden body can keep its shells in the pass of the pack when the program of the pack reads the mask of the silhouette (`inPassMask`). The glint over the shells drawn before the body does not set the mask under a pack (`hidden != 0 && !usesPack`), so on an invisible body it showed on the inner faces.
- **Fix.** In `ModelFormDrawPipeline#shellColor`, a hidden body (`bodyHidden`) under a pack no longer takes `inPassMask` when the shells can be drawn after the frame (`afterFrame`: not already a post-composite replay, the pose can be kept, and the setting `postCompositeDepth` allows it). The existing route `deferAll` then draws the colour of the shells **and their glint** after the frame, with the own program of the glint, which reads the mask (`GlintModelPass#withBodyMask`, `forcingOwnProgram`), exactly as for a translucent body that the pack program cannot hide. When it cannot be deferred the old route stays.
- **Checks:** client compile, `GlintCheck`, `OutlineGeometryCheck`, `RenderLayersCheck` pass. **Not seen in game, and needs a shader pack:** check that the glint stays on the rim only, that it is not doubled (the glint drawn before the body is skipped for the deferred layers by `liveLayers`), and that a translucent (not hidden) body is unchanged.
- **Not closed:** the hull and the mob (their own glint draws) and the shells with a colour effect (`shellEffects`) under a pack.

### 13.6 Limit 1, hulls and mobs

- **Cause (both).** Under a pack, when the program of the pack cannot hide the glint behind the silhouette of the body (`PackBodyMask.supports` false) the hull drew **no glint** and the glint of a mob depended on a patched program.
- **Hulls** (`OutlineRecordedHulls#deferGlint`): with a mask, a pack and such a program, the glint goes **after the frame**, with the own program of the glint (`forcingNativePrograms` + `forcingOwnProgram`, which reads the mask), on a copy of the stack, and the mask is made again there (`maskOf`; the target it lived in is not kept). If it cannot be queued, or the draw is already inside a replay of a queue, the old route stays.
- **Mobs** (`OutlineMobShells.Scope#glintOrDefer`): the same decision; because the scope is reused for the next group of shells, the set, layers, opacity, glint and plan of the group are kept and put back when the queue runs, with the mask of the body made again (`renderMask`), and restored afterwards. The glint draws as a replay (it tests less or equal).
- **Checks:** client compile, `GlintCheck`, `OutlineGeometryCheck`, `RenderLayersCheck`, `OutlineCheck`, `ColorEffects` pass. **Not seen in game, and needs a shader pack** whose program does not take the mask: glint only on the rim, not doubled, nothing changed with a program that does take it or without a pack.
- **Risks to look at:** the queue entry sorts by the distance of the form (`eyeDistanceSq` of the stack), so a glint can come before or after another soft form that is almost at the same distance; the mask is rendered a second time per frame for each deferred glint.

### 13.7 Limit 1, the shells with a colour effect (`shellEffects` route)

- **Cause.** When the colour effects of the form need the program of the model, the shells are part of the first draw of the effect, and the glint over them (`glintFirst`, drawn before the body) set the mask of the silhouette only without a pack (`hidden != 0 && !usesPack`): under a pack a translucent or invisible body left it on the inner faces.
- **Fix** (`ModelFormDrawPipeline#deferShellGlint`): under a pack whose program cannot hide it, with a mask, and when the draw can be kept (the pose can be restored, the setting `postCompositeDepth` allows it, not already a replay of a queue), the glint goes **after the frame** with the own program of the glint, with the pose of now, the mask made again there (`bodySilhouette`) and put in the arrays the draw reads (and back). It goes **once**, not for every pass of the colour effects (`shellGlintDeferred`); cubic and BOBJ models keep their own wrappers (`mirroringFormUv`, `supportingFormUv` + `withModelMask`). When it cannot be deferred the old route stays.
- **Checks:** client compile, `GlintCheck`, `OutlineGeometryCheck`, `RenderLayersCheck`, `ColorEffects` pass. **Not seen in game; needs a shader pack** whose program does not take the mask, and a colour effect on the form (a tint, for example): the glint only on the rim, once, with no change without a pack.
- **Risk:** the entry is queued by the distance of the form, as the others of 13.5 and 13.6; the shapes keys are copied when it is queued.

### 13.8 Limits 4 and 6: queued draws and the flat cuboids of a mob

- **Limit 4, the cause.** A draw that is queued (Soft, No shading) is replayed after the scope of the outline closed, so whatever it captured in its replay went nowhere (`ModelOutlineRenderer` has no active group then).
- **Flat forms (billboard, image, video, extruded, framebuffer):** already captured at the call, before the queue decision (6b); nothing to change.
- **Hulls (block, item, structure):** the capture was inside `OutlineRecordedHulls#draw`, which runs in the replay. It is now asked by the renderer of the form when it submits the draw, before it is queued or drawn: `OutlineBlockHulls#capture`, `OutlineItemHulls#capture` (same rules as their `draw`: no cuboids, no built-in model) and `OutlineStructureHull#capture`, over `OutlineRecordedHulls#capture`. `draw` does not capture any more (one capture, live or queued).
- **Mob:** `Scope#captureContours` runs at the **close** of the scope, from the cuboids collected (a queued mob collects them with `captureOutline`, before closing), for each group (`eachGroup`, refactored out of `draw`), before the draw is queued; `drawGroup` does not capture any more.
- **Limit 6:** `drawMask` now also draws the **flat cuboids** of the layer (`flatOf`, found by `findFieldCuboids`, which `captureContours` runs for the group): per face, the ring of the flat pass (`OutlineFlatPass#prepare` + `buffer`, the same mesh as the flat forms), with the matrix of the cuboid times the plane of the face, seen from both sides and cut by the same silhouette of the body.
- **Checks:** client compile, `RenderLayersCheck`, `OutlineCheck`, `OutlineGeometryCheck`, `GlintCheck`, `ColorEffects` pass. **Not seen in game**: queued block, item, structure and mob with a Visual outline reaching the shells (Soft translucency and No shading under a pack), and a mob with a flat part (a tail, a banner).
- **Risks:** the contour of a queued form is made at the call, so it is not sorted with the other soft forms; a mob with several groups makes its body mask once more for each group at the close (the draw makes it again).

### 13.9 Limits 2 and 3: the hidden body under the queues, and hidden by limb alphas

- **Limit 3.** A body is now hidden also when **every limb that has geometry has no opacity** (`everyLimbHidden`: the form alpha times the alpha of the limb, by `classifyBone`), not only when the alpha of the form is. The condition of the pipeline is "a group of shells has opacity and (the form is hidden or every limb is)". The silhouette of the body multiplies by the alpha of each limb, so with every limb at 0 it would be empty and the shells would show inside: while the body is hidden, `withCulling` (every silhouette goes through it) puts every limb at alpha 1 for the draw and back (`solidLimbs`, a static flag, also kept by the silhouettes that are made later, after the frame).
- **Limit 2.** `ModelFormSoftDraw#submitHidden`: a hidden body no longer always goes live. With the opacity of the shells (`Request#shellAlpha`, the highest of the groups) instead of the one of the body: if the form asks for **No shading** and the gate says so, one entry in the post-composite queue with the BBS program; if the shells are **soft** (`isSoft`), one entry in the soft queue, sorted with the other soft forms; otherwise (opaque shells, or a BOBJ model) it is drawn live, as before. The entry is the whole form drawn by `deferForm` (pose kept).
- **The flags in a replay.** `meshDrawBody` returns a draw that puts `bodyHidden` and `solidLimbs` back for its duration, so `shellColor` (which reads `bodyHidden`) and the silhouettes behave in a queue replay as they do live.
- **Checks:** client compile, `RenderLayersCheck`, `OutlineGeometryCheck`, `GlintCheck`, `ColorEffects`, `SoftOpacity`, `BobjSoftCheck`, `ModifierStackGateCheck` pass. **Not seen in game:** a model with every limb at alpha 0 by Color Alpha on limbs and an Outline (Geometry) in another layer; an invisible body with half-transparent shells next to another soft form; an invisible body with No shading under a pack.
- **Risks:** the entry of the queue is the whole form (one distance), so the shells are not sorted piece by piece; limbs partially visible are not "hidden" (the old behaviour).

### 13.10 Limits 9 and 11: one buffer, every outline

- **`ModelOutlineRenderer#captureLayer(Supplier)`** (the quad of a framebuffer, a billboard, an extruded form) no longer gives the body to the **first** entry that covers the form and reaches the layer 0 and stops (limit 11): every such entry takes it, each into its own view (two Visual outlines, nested or side by side, each has its contour).
- **Cost (limit 9).** The buffer of the quad, and the ring of a group of shells (`captureFlatShells`), are made **once** and drawn for each entry (`drawShared`: the first draw makes it and keeps the texture it bound; the next ones bind that texture again; it is closed when the capture is done), instead of being rebuilt for each outline. The silhouette field of a ring of a changing image (a framebuffer) is made once for the group too. The glyph buffer of a text was made once a frame already (one capture); the glyph quads are cached by lines.
- **Not changed:** the capture of the layers of the game (the mixin: text, hulls, mobs, vanilla) still gives the layer to the first covering entry, as before; the limit 10 (text, one pass per group) stays.
- **Checks:** client compile, `RenderLayersCheck`, `OutlineCheck`, `OutlineGeometryCheck`, `GlintCheck` pass. **Not seen in game:** two Visual outlines on a billboard or a framebuffer.

### 13.11 Limit 10 reviewed: the text

- **Pass per group.** It exists so each group of shells (the same render layers) is a silhouette with its own id, which is what makes a contour of its own around it. It happens only while a Visual outline is active and the table has more than one membership; with a single group (the usual case) the text draws as it always did. Avoiding it would join the groups into one silhouette, which is the wrong contour, so it is **not a limit to close** but the cost of the feature.
- **The shadow.** The earlier note said the shadow is not in the contour. Reading `drawVisible` again: the shadow is drawn through the layers of the game outside any `withShellScope`, so the mixin captures it as **body**, and it is in the contour of the outlines that reach the layer 0. That is the behaviour wanted (it is part of what the text draws).
- **The glow of the outline** is drawn through the layers inside the scope of its group, so it is captured again (same glyphs, same silhouette, same id): a cost, not a visible difference. Telling those draws apart would need the state of the glow passes from the text renderer; it was left as it is.
- **Nothing was changed in the code for this limit.**

### 13.12 Limits 2 and 3 for a BOBJ model

- **Hidden by the bones** (limit 3): `BOBJModelVAO` keeps `everyVertexHidden` (every vertex alpha, the weighted alpha of its bones, at or under `MIN_VISIBLE`; `BOBJVertexAlpha#highest`), refreshed by `updateVertexAlpha`. `everyLimbHidden` asks it for a BOBJ model, so a BOBJ whose bones are all at alpha 0 counts as a hidden body.
- **Silhouette** of a hidden BOBJ: the vertices carry their alpha, so the silhouette would be empty; `BOBJModelVAO#setSolidAlpha` makes the draws ignore the per-vertex alpha for the silhouette (`withCulling`, with `solidLimbs`), and puts it back.
- **Queues** (limit 2): `BobjSoftDraw#submitShells` takes the same decision as `submit` (post-composite with No shading, soft queue when the shells are soft) with the opacity of the shells, and `ModelFormSoftDraw#submitHidden` calls it for a BOBJ model. Opaque shells without No shading stay live.
- **Checks:** client compile, `BobjSoftCheck`, `BakedPoseBobjCheck`, the BOBJ skinning check, `RenderLayersCheck`, `OutlineGeometryCheck`, `GlintCheck`, `SoftOpacity` pass. **Not seen in game:** an emoticon (BOBJ) with every bone at alpha 0 and an Outline (Geometry) in another layer, and the same with half-transparent shells next to another soft form. The Outline (Geometry) of a BOBJ model is the hull of its mesh made from the pose of the draw; its silhouette in the contour is the same as in 13.9.

### 13.13 Fix of two inspector bugs (found by the author in game, present since the section existed)

- **Gaps.** The section hid the lists its role does not use with `setVisible(false)`, but a hidden element in a column still takes its place: empty bands appeared above the list that was shown. `UIModifierRenderLayersSection` now **mounts only what is shown** (`section.fields.removeAll()` + `add`), as the rest of the panel does for its optional rows.
- **The UI under the section emptied when a layer was removed.** The section only resized its immediate parent after a change, so the column and the scroll around it were not laid out again. It now takes the panel's `relayoutInspector` (full pass up the ancestors) and syncs the height of its `UISection`.
- **A type with no render layers** no longer reserves an empty band: the panel mounts the section before `enabled` only for the types that have it (`syncRenderLayers`) and takes it out otherwise.
- Compile and `ModifierTypeContractCheck` pass; **to check in game:** every role (effect, Geometry, Visual, a type with none), removing and adding layers in each list, and the scroll of a long inspector.

### 13.14 Two bugs found in game with a Color Alpha in `{0}` and an Outline (Geometry) in `{1}` (model form, no pack)

- **Lines of the inner faces with an alpha between 0 and ~0.9.** `shellColor` decided whether the body is translucent from the opacity of the **shells** (`opacity < 1`), which is 1 when the alpha does not reach their layer; but the body, translucent and below 0.9 (so a soft form drawn in pieces, with no depth write), does not paint over the inner faces of the shell, and they showed. It now also takes the opacity of the body (`bodyAlpha`, the colour of the draw) and uses the mask of the silhouette of the body when the body is translucent; the first draw with colour effects makes its mask for the same reason (`color.a < 1`). The cases already covered (shells translucent, bones translucent, body hidden) are unchanged.
- **The outline under the other entities with the alpha at 0 (no pack).** A hidden body draws nothing and (OL4) its hull no longer wrote depth, so nothing of the form wrote any and what was drawn after it painted over the outline. When the body is hidden and there is no pack, the depth of the shells is now written **only for the rim**: `OutlineGeometryRenderer#drawDepth` takes the mask of the silhouette of the body, which discards the rest, so it still hides nothing behind the body. With a pack the route is the one that already worked.
- **To check in game:** alpha 0.1, 0.5, 0.89 and 0.95 with the Geometry in another layer (no lines inside); alpha 0 next to another entity (the outline in front of it when it is nearer); the same with a pack.

### 13.15 Translucent shells hid the entities behind the outline (model form, found in game)

- **Case:** Outline (Geometry) and Color Alpha both in `{1}`, the alpha lowered: the body is opaque (live draw) and the shells translucent. `shellDepth` wrote the **depth of the hull** whatever the opacity of the shells, so what was drawn after, behind the outline, failed the depth test and was not drawn, where it should be seen through the translucent outline.
- **Fix:** the depth of the shells (the hull, or only the rim with a hidden body) is written only when the lowest opacity of the shells is opaque (`classify(shellAlpha) == OPAQUE`). Translucent shells write none, as the shells of a soft form never did (they are replayed from the queue, which writes none).
- **To check in game:** the same case with another entity behind the outline at alpha 1, 0.5 and 0; with a pack nothing was reported and nothing was changed on its route.

### 13.16 Translucent shells on an opaque body: sorted by depth (follow-up of 13.15)

- **Case:** after 13.15 the translucent shells wrote no depth, but they were still drawn live, **before** the entities drawn later, so those painted over the outline whatever their distance.
- **Fix** (`ModelFormDrawPipeline#renderGeometry`): when the body is opaque and the lowest opacity of the shells is soft (`shellsSoft`), the **body is drawn now** without the shells (writing its depth, as an opaque form does), and the **shells are queued as an entry of their own** in the soft queue (`Request` with `bodyHidden` and `shellAlpha`, through `ModelFormSoftDraw#submitHidden`, or `BobjSoftDraw#submitShells` for a BOBJ model): drawn back to front with the other soft forms, after the opaque ones, and tested against the depth of the scene. The entities in front of the outline cover it; the ones behind are seen through it. If it cannot be queued (the gate, or mixed opaque and translucent groups) the shells are drawn now, as in 13.15.
- **Checks:** client compile, `RenderLayersCheck`, `OutlineGeometryCheck`, `GlintCheck`, `ColorEffects`, `SoftOpacity`, `BobjSoftCheck` pass. **To check in game:** the case of 13.15 with another entity in front of and behind the outline at alpha 0.5 and 0.2; the glint on the shells; with a pack.
- **Risks:** the entry is the whole shell with one distance (not sorted piece by piece); the silhouette mask of the body is made in the replay, so it is made once more per frame.

### 13.17 The bloom of the pack on translucent shells (found in game, with a pack)

- **Symptom:** with a pack (Complementary), an Outline (Geometry) made translucent by a Color Alpha in its own render layer lost the bloom of the pack all at once. **Probable cause (not proven by a run):** since 13.16 those shells are drawn from an entry of the soft queue, which Iris flushes after the translucent terrain, outside the entity pass where the pack program takes the emission boost (`bbsEmission`); drawn live, in its pass, the bloom worked.
- **Change:** `shellsSoft` (the queue of the translucent shells of 13.16) is **not used while a pack is in use**: the shells are drawn in the pass of the pack as before 13.16 (13.15 rules). Without a pack nothing changes.
- **Not verified:** if the bloom is still lost with this change, the cause is not the queue but the translucent route of `shellColor` (the mask of the silhouette, `deferAll`); the next step would be a log of that route in a replay and live.
- **Known cost:** with a pack the translucent shells are not sorted with other soft forms by the mod (the pack's translucent pass does it), and they write no depth (13.15).

### 13.18 With a pack, entities and clouds drawn over the translucent outline (follow-up of 13.17)

- **Cause:** 13.17 sends the translucent shells back to the pass of the pack (the bloom), and 13.15 made them write no depth: nothing sorted them and nothing was tested against them, so what is drawn later (entities, clouds) went over the outline whatever its distance.
- **Change:** with a pack, the hull depth of translucent shells is written again (the rule of 13.15 stays **without** a pack, where the soft queue sorts them). It is what a translucent entity of the game does: what is in front of the outline is drawn over it, and what is behind and drawn after it is hidden by it. The route of a hidden body (rim depth, no pack) is not touched.
- **Known limit, by choice:** with a pack, an entity **behind** the translucent outline that is drawn after it is not seen through it. Seeing it needs the sorted queue, which cannot yet keep the bloom of the pack (13.17; the cause of that loss in the queue is not known).

### 13.19 The sorted queue with the bloom of the pack (replaces 13.17 and 13.18)

- **The cause of the lost bloom, found by reading (not by a run):** the queue entry of the translucent shells (13.16) is a draw with `bodyHidden` on, and under a pack the fix of limit 1 (13.5) sends the shells of a hidden body **after the frame** (`afterFrame` in `shellColor`, the route `deferAll`) with the own program of the glint, which has no bloom of the pack. So every queued shell entry under a pack lost it.
- **Change:** `afterFrame` now needs a **glint on the shells** (`glint != null`): the reason of that route is to give the glint its mask. Shells with no glint stay in the pass (`inPassMask`: the program of the pack reads the mask and takes the emission), so the sorted queue keeps the bloom. The changes of 13.17 (no queue with a pack) and 13.18 (depth with a pack) are **undone**: with and without a pack the translucent shells are drawn by the queue, sorted with the other soft forms and tested against the depth of the scene.
- **Known cost:** shells with a glint on a hidden or soft entry under a pack still go after the frame (the mask of the glint) and have no bloom of the pack there; the bloom of a hidden body with no glint is in the pass now.
- **To check in game with a pack:** Geometry with a positive glow and the Color Alpha in the same layer at 1, 0.7 and 0.3: the bloom stays; entities and clouds in front cover the outline, the ones behind are seen through it. Then add a glint to the shells and see whether the bloom is lost (expected).

### 13.20 The glint over the soft shells, in the pass of the pack (keeps the bloom)

- **Why the glint forced the route after the frame:** under a pack the glint over the shells (`GlintModelPass#vanilla`, the program of the pack for the glint) was drawn **with no body mask**, so with a hidden or translucent body it showed on the inner faces; the only way found to give it a mask was the own program of the glint, after the frame (13.5), where the pack's bloom does not exist. The shells went there with their glint (`afterFrame`, 13.19).
- **The alternative that exists in the code:** the patch of `GlintAlphaMaskAdapter` already declares `bbsBodyMask` / `bbsUseMask` in the glint program of the pack and discards by it (the hull of a recorded mesh already uses it: `PackBodyMask(program, mask, 1)`). `GlintModelPass#vanilla` now sets it (`PackBodyMask` on the glint program, one unit under the last, as the hull does) whenever a body mask is set (`withBodyMask`) and the program supports it, except for the hull, which sets it by itself. The glint of the shells stays **in the pass of the pack**, behind the silhouette, and the shells keep their bloom.
- **In the pipeline:** the glint over the shells uses `withBodyMask` also under a pack when the glint program of the pack reads the mask (`packGlintMasks`); `afterFrame` and `deferShellGlint` (the routes after the frame) are taken only when it does **not**. So the glint with the bloom of the pack is the route when the patch reached the glint program, and the old route (no bloom) is the fallback.
- **Checks:** client compile, `GlintCheck`, `OutlineGeometryCheck`, `RenderLayersCheck` pass. **Not run, needs the pack:** soft or hidden shells with a glint (alpha 1, 0.7, 0.3, and 0): bloom kept, glint only on the rim, no glint on the inner faces. If the glint program of the pack was not patched (`bbsBodyMask` absent) nothing changes from 13.19.
- **Risk:** the unit of the mask (`below = 1`) is the one the hull uses; a pack whose glint program has fewer free units, or a program patched only in part, would show the old symptom (glint on the inner faces) instead of losing the bloom.

### 13.21 The outline of the base form vanishing at once under a pack when the form fades (found in game)

- **Symptom:** with a pack, lowering the opacity of the form (its own colour, not a Color Alpha) under about `#1b` (0.1) made the Outline (Geometry) of the form disappear at once, where the glint fades down to 0. Not seen without a pack.
- **Cause (by reading; the pack code is not in the repo):** under a pack the shells are drawn with the entity program of the pack, which discards the fragments with less than about a tenth of opacity (the alpha test); the glint has its own program and no such test.
- **Change (model form):** in `shellColor`, when the opacity of the shells is under 0.12 with a pack and the shells can be drawn after the frame, they take the route after the frame (`deferAll`, the own program, with its mask and its glint), where there is no alpha test and the outline fades to 0. The bloom of the pack is lost only in that last stretch of the fade. Without a pack, or when it cannot be deferred, nothing changes.
- **Not done:** the other families (hulls, mobs, flat, text) draw their shells with the same program and probably have the same limit; they were not changed.
- **To check in game with a pack:** the opacity of the form from 1 down to 0 in small steps: the outline fades with the glint, with no jump at 0.1.

### 13.23 The luminous outline looking opaque under a pack while the form fades (Complementary; replaces the experiment of 13.22, which the author discarded: the bug stayed)

- **New datum:** the outline is **luminous** (emission boost). That changes the diagnosis: what the author sees above `#20` is not a doubled alpha but the **brightness** of the boost.
- **Cause (by reading, Complementary):** `PackEmissionAdapter.Complementary` adds `bbsEmission` to the `emission` of `DoLighting`, which adds `pow2(emission)` to the light of the pixel and sends it above 1 for the bloom. Blended with the alpha of the outline, a pixel that bright still saturates, so the outline looks almost opaque whatever its opacity. Under `#20` (13.21) the shells go after the frame with the own program, which has no boost: there the opacity is the true one. The jump is the boost on and off.
- **Change:** `OutlineLayerPaint` multiplies the boost by the opacity of the layer (`emissionOf(style) * opacity`, clamped to 0..1): the bloom and the brightness fade with the form, as the glint does, and at the threshold the boost is small, so the two routes agree. At opacity 1 it is the same as before. The change of 13.22 (the square root of the alpha) is **not** in the code.
- **Scope:** the layer paint of the model form (and the hulls, which use it). The mobs, the flat forms and the text have their own boosts, not changed.
- **To check in game, Complementary, luminous outline:** the opacity of the form from 1 to 0 in steps: the outline fades with its bloom, with no jump at `#20`. If it still looks too opaque, the next knob is a curve (the boost times the opacity squared) before touching the alpha.

### 13.26 The outline going out and coming back while the form fades: a threshold of the pack, not of the mod (13.24 and 13.25 were discarded by the author)

- **Datum:** under a pack, **the form itself** disappears under about `#28` (0.157), instead of fading to 0. So the entity program of the pack (Complementary) discards what has less opacity than that, more than the 0.1 that was assumed in 13.21.
- **What that explains:** the outline in the pass of the pack is gone from ~0.157 down, and the route after the frame of 13.21 only took over under 0.12: between the two the outline was gone, then **came back** at 0.12 and faded out to 0 (the "growing again"). 13.24 and 13.25 worked on a gap that was in the threshold.
- **Change:** the threshold of the route after the frame (`PACK_ALPHA_TEST`) goes from 0.12 to **0.17**, over the measured one, so the outline is drawn by the own program (no alpha test) from just where the pack would drop it: no gap, no return. The brightness fade of 13.23 (the boost times the opacity) stays; 13.24 and 13.25 are not in the code.
- **To check in game:** the opacity of the form down from 1: the outline fades to 0 with no gap and no return (the form's body still vanishes under `#28`: see the limit). A step at 0.17 is left only if the two routes look different (the light of the pack against flat).
- **The limit, not changed:** the **body** of the form vanishing under about `#28` under a pack. It is the program of the pack that draws it (soft forms go through it); making it fade to 0 would draw the translucent body after the frame with the program of the mod (as a No shading form is), which loses the light and the shadows of the pack on it. It is a different change, for every form, and it was not made.

### 13.27 Limit: the jump of the bloom between a soft and an opaque form depends on what is behind (found in game, only documented)

- **What the author saw (Complementary):** the jump in the bloom when a form goes from soft to opaque, or the other way, happens **only with the sky behind it**; with the terrain or another object behind there is no jump.
- **What the earlier notes said:** `outline-geometry-all-forms-blueprint.md` (the audit of the translucent forms) calls it "the accepted displacement of the pack bloom", as if it were general. It is not: it depends on the background.
- **Probable cause (by reading, not by a run; the pack is not in the repo):**
  - An **opaque** form is drawn in the pass of the entities and writes depth. The pack classifies a pixel as sky or as geometry by the depth of the scene before the translucent stage (`depthtex1`), and the sky has its own treatment (fog, bloom). The opaque form is in that depth, so it is treated as geometry.
  - A **soft** form goes through the soft queue, which Iris flushes after the translucent terrain (`SoftFlushScheduler`) and which writes no depth (`SoftOpacityPolicy#writesDepth`): its pixels stay as depth 1 in what the pack reads, so over the sky they get the treatment of the sky.
  - With terrain or another object behind, that depth is already geometry, so the soft form is classified like the opaque one and there is no jump.
- **Why it is not fixed in the mod:** for the pixel to stop counting as sky, the form would have to write depth before the pack takes its copy of the depth of the scene, that is, in the pass of the entities. That brings back what the soft queue exists to avoid (what is behind a translucent form is not drawn through it, 13.15 and 13.16). Writing it in the flush does not help: the copy is already made.
- **Options if it is wanted later:** (A) with a pack only, an **early depth stamp** of the soft forms in the pass of the entities, with no color: no jump over the sky, but the entities drawn after it and behind it are not seen through it; (B) leave it as a limit (the current state). A comparison that would confirm the cause: a tinted glass pane of the game over the sky in Complementary, to see whether its bloom changes too.
- **Status:** documented only; **no code changed**.

### 13.28 The fixes of the model form carried to the other families (hulls, mobs, flat forms, text)

What each fix of the model form (13.14 to 13.26) was, and what was done for the other families. Compile and the checks (`OutlineGeometryCheck`, `OutlineCheck`, `RenderLayersCheck`, `GlintCheck`, `SoftOpacity`, `ColorEffects`) pass; **none seen in game**.

| Fix of the model form | Hulls (block, item, structure) | Mobs (cuboids) | Flat forms | Text |
|---|---|---|---|---|
| Brightness of the pack boost follows the opacity (13.23) | **Done** (`OutlineLayerPaint`, already) | **Done** (`OutlineMobShells`, the two boosts) | **Done** (`OutlineFlatPass`, `OutlineFlatWalls`) | **Done** (`OutlineTextGeometry`) |
| Translucent body, opaque shells: the silhouette hides the inner faces (13.14) | **Done**: `drawGroups` asks for the mask when the **body** is not opaque, not only the shells | Already (the mask of the body is always made) | n/a (hollow ring, no inner faces) | n/a |
| Glint in the pass of the pack behind the mask (13.20) | **Already** (`GlintModelPass#vanilla` is shared; the hull sets its own) | **Already** (shared) | n/a | n/a |
| The outline vanishing under the alpha test of the pack, route after the frame (13.21, 13.26) | **Done**: a hull with shells under 0.17 of opacity with a pack is drawn after the frame with the program of the mod (`deferFaint`: copy of the stack, `forcingNativePrograms` + `OutlineAfterComposite`, no depth write) | **Not done** (see below) | **Not done** | **Not done** |
| Translucent shells write no depth, drawn sorted by the soft queue (13.15, 13.16) | **Not done** | **Not done** | **Not done** | **Not done** |

- **Why the last two lines are not done:**
  - **Alpha test, route after the frame:** the hulls draw their layers in one place with the stack in hand, so the draw can be copied and queued. The mobs collect cuboids and draw at the close of a scope that decides the pack from `BBSRendering` (not from `OutlineAfterComposite`), the flat forms draw inside the draw of the quad and the text inside the layers of the game: each would need its own route after the frame and its own mask, and a wrong one shows the inner faces or loses the outline. The result under a pack is the same limit the model form had before 13.21: the outline of a form that fades under about `#2b` vanishes at once.
  - **Depth and sort of translucent shells:** the model form needed the soft queue (13.16) to be right (no depth: what is drawn later paints over the outline; depth: what is behind is not drawn). The other families have no entry of their own in the queue for their shells, so changing the depth alone would swap one artifact for the other. They keep the depth they had.
- **Order if they are wanted:** the mobs first (the most used), then the flat forms, then the text; each in one request, with the model form as the reference (`shellColor`, `PACK_ALPHA_TEST`, `shellsSoft`).
- **To check in game, with a pack, a block or an item with a luminous outline:** the opacity of the form from 1 to 0: the outline fades with its bloom, with no gap under `#2b` and no step in the stretch (it is the hull route only).

### 13.29 The mobs: the fixes of the model form (13.15/13.16 and 13.21/13.26) adapted

Compile and the checks (`OutlineGeometryCheck`, `OutlineCheck`, `RenderLayersCheck`, `GlintCheck`, `SoftOpacity`, `MobQuadSorterCheck`, `MobTrailStateCheck`, `ColorEffects`) pass. **None seen in game.**

- **How the mob differs from the model form** (what decided the design): the scope (`OutlineMobShells.Scope`) collects the cuboids while the mob is drawn and draws the shells **when it closes**, group by group; a mob that is translucent is queued **in pieces** (`MobFormRenderer#deferPieces`) and its scope then queues the shells behind them (`queued`); the pack decision of the shells was read from `BBSRendering.useIrisWorldEntityShader(true)`, which stays true during the flush of the queue after the frame, so a draw after the frame was not told apart from one in the pass of the pack.
- **The pack decision.** The six places of `OutlineMobShells` now ask `OutlineAfterComposite.usesPackProgram()` (the same condition, plus "not after the frame"): identical while nothing says that the draw is after the frame (every existing path), and the program of the mod when it is (the route below). No other file of the mob family decided it.
- **`routeGroups`**, called at the close of the scope (after the contour): for each group of shells whose opacity is neither 0 nor opaque, **taken out of the live draw**, as the model form does with `shellsSoft` and `faint`:
  - **faint** (opacity under `FAINT` = 0.17 and a pack): queued **after the frame** (`deferPostComposite`) with the programs of the mod (`forcingNativePrograms`, `forcingOwnProgram`, `OutlineAfterComposite.run`), where there is no alpha test, so the outline fades down to 0 (13.21, 13.26). It goes whatever the body is, also for the mob queued in pieces.
  - **translucent** (not faint, not opaque) with an **opaque body and a mob that is not queued**: queued in the **soft queue** (`tryDefer`, no depth write), sorted with the other soft forms and tested against the depth of the scene (13.15, 13.16). Before, the live draw wrote depth (what was behind the outline was not drawn) and nothing sorted it.
  - What is queued is `keep(this::drawGroup)`: the group (set, layers, opacity, glint, plan, membership) is put back when it runs, since the scope is reused for the next group; the group is marked (`routed`) and `draw()` skips it. A draw that is a replay of a queue (soft or after the frame) or the shadow pass does not route.
- **Not changed (on purpose):** a mob whose **body** is translucent keeps its way (its pieces and its shells in the queue behind them, `queued`): its translucent shells are not routed apart, only the faint ones are. A **whole mob replay** (the fallback when the pieces are off) has its shells drawn by its replay scope; routing there would draw them twice.
- **Limits:**
  1. The opacity that decides is the one of the **group** of shells; a bone with an alpha of its own that is under 0.17 while the group is not still goes through the program of the pack and vanishes at the test.
  2. The shells with the glint over them go after the frame in the faint route, where the pack's bloom does not exist (as in the model form); the in-pass glint of 13.20 applies to the rest.
  3. The flat cuboids' ring (13.8) goes with its group through the same routes.
- **To check in game:** (1) a mob with an Outline (Geometry) and a Color Alpha in the layer of the outline: lower it from 100 %: with entities in front of and behind the outline, with and without shaders; (2) the same with a pack and a luminous outline: the outline fades with its bloom and goes to 0 with no gap under `#2b`; (3) the **form** opacity of a mob (body translucent) with an outline, to see that it still draws once (no double outline), with the pieces setting on and off; (4) a mob in the Limb scope and a mob with a Trail.

### 13.30 The flat forms: the fixes of the model form (13.15/13.16 and 13.21/13.26) adapted

Compile and the checks (`OutlineGeometryCheck`, `OutlineCheck`, `RenderLayersCheck`, `GlintCheck`, `SoftOpacity`, `ColorEffects`) pass. **None seen in game.**

- **How the flat forms differ from the model form:** one draw (`draw`) holds the colour of the shells of each group, the body (the quad) and the glint, and a soft form queues the whole draw (`tryDefer`), shells included; a form with No shading queues it after the frame. The shells are a hollow ring in the plane of the quad, drawn by `OutlineFlatPass` through `ShellGroupPasses.each`, once for each group of render layers. The pack decision already honours "after the frame" (`OutlineImmediateLayers` asks `OutlineAfterComposite#usesPackProgram`), so no existing path needed to be touched for it.
- **`FlatShellRoutes`** (new, `outline/geometry`), called by the billboard (image, video), the extruded form and the framebuffer **before** the draw of the form is queued or made: for each group of shells whose opacity is neither 0 nor opaque, the group is **queued apart**:
  - **faint** (under 0.17 with a pack): after the frame (`deferPostComposite`) with the programs of the mod (`forcingNativePrograms`, `forcingOwnProgram`, `OutlineAfterComposite.run`): no alpha test, so the outline fades to 0 (13.21, 13.26). With any body.
  - **translucent, with an opaque body** (opacity of the quad at 1): in the soft queue (`tryDefer`, no depth write), sorted with the other soft forms (13.15, 13.16). When the body is soft the shells stay in its own queued draw.
  - The draw of the group is the same one the form makes (colour and glint) with the render layers of the group in scope again (`onlyMembership`) when it runs; the quad, its UV and the copy of the stack it uses are copies the form already makes for its own queued draw.
  - The groups queued apart are **left out** of the draw of the form (`unrouted`, a key of render layers and opacity): in its live draw, its soft queue entry and the one after the frame of No shading. A preview, a picking draw and a replay of a queue route nothing.
- **Not changed (on purpose):** the body of the quad, its glint, its effects and its queue; the contour (13.1). With the default (every effect reaching the body and the shells alike, an opaque form) nothing is routed and every draw is as it was.
- **Limits:**
  1. The shells of a **soft form** (body queued) that are not faint stay in its entry: they are sorted with the body as one, not apart.
  2. The ring queued after the frame is tested against the depth of the scene; the form with No shading draws its own flat quad without that test (a zero-thickness quad does not match the depth of the pack), so a ring queued apart is stricter than the quad it surrounds.
  3. The glint over a faint ring goes after the frame, where the bloom of the pack does not exist (as in the model form).
  4. A **video** or **image** (billboard subclasses) go through the same code; they were not looked at apart.
- **To check in game:** (1) a billboard, an extruded image and a framebuffer with an Outline (Geometry) and a Color Alpha in its layer, lowered from 100 %: with entities in front of and behind it, with and without shaders; (2) with a pack and a luminous outline: to 0 with no gap under `#2b`; (3) the form's own opacity with an outline (soft form): it still draws once; (4) No shading on and off.

### 13.31 The text (label): the fixes of the model form (13.15/13.16 and 13.21/13.26) adapted

Compile and the checks (`OutlineGeometryCheck`, `OutlineCheck`, `RenderLayersCheck`, `GlintCheck`, `SoftOpacity`, `ColorEffects`, `OutlineTextGridCheck`) pass. **None seen in game.** This closes the families: the model form, the hulls, the mobs, the flat forms and the text now have the same two routes.

- **How the text differs:** the label is **one draw** (`drawLabel`): the outline is the text drawn again through the layers of the game inside the same callback as the text, its shadow and its glint, and a label whose body is soft is queued **whole** (`deferSoft`: the soft queue, or after the frame with No shading). The shells are written by the layers of the game, which write depth.
- **`routeShells`** (new, in `LabelFormRenderer`), at the start of `render3D`, for a label with an outline and a draw that is not a preview, a picking pass or a replay of a queue: for each group of shells whose opacity is neither 0 nor opaque:
  - **faint** (under `FlatShellRoutes.FAINT` = 0.17 with a pack): a **replay of the label that draws only that group** is queued for after the frame (`deferPostComposite`, `forcingNativePrograms`, `OutlineAfterComposite.run`: the programs of the mod, no alpha test), so the outline fades to 0;
  - **translucent, on an opaque body**: the same replay, in the soft queue (`tryDefer`, no depth write), sorted with the other soft forms (13.15, 13.16).
- **The draw made for one group** (`onlyShell`): the callbacks of `renderString` and `renderLimitedString` draw the outline of that group and **return** before the shadow and the text; the glint over the text and the background are skipped too. The live draw and the queued draw of the body leave out the groups already queued (`routed`, kept in the renderer for the duration of each draw by `withRoutes`, so the body replay of the soft queue sees it too). The keys are those of the flat forms (`FlatShellRoutes.Key`: render layers and opacity).
- **The contour:** a group queued apart is not drawn live, so its layers would not reach the contour of the Visual outlines; the live draw makes them with **no colour and no depth** (`RenderStateGuard`) only when an outline of that kind is active.
- **A label with no outline** routes nothing (`FlatShellRoutes#route` has the same guard now): no queue entry, no change.
- **Not changed (on purpose):** the text, its shadow, its background, its glint and its queue of the body; a label with a soft **body** keeps its shells in its own queued draw (only the faint ones go apart); with the defaults nothing is routed.
- **Limits:**
  1. The replay of one group draws the label's setup again (the colour effects of the text pass, the layout of the lines) without drawing the text: some cost for each group queued.
  2. The depth test of the replay after the frame is on (the label itself draws it off, being flat): the copies of the outline are behind the plane of the text, so they pass where the text is not.
  3. The glint over a faint group goes with the text, in its own draw (not after the frame).
- **To check in game:** a label with an Outline (Geometry) and a Color Alpha in its layer, lowered from 100 %, with entities in front of and behind it, with and without shaders; with a pack and a luminous outline: to 0 with no gap under `#2b`; the opacity of the label itself with an outline (still once); No shading on and off; a multi-line label (`max` over 10).

### 13.32 The step of the opacity of a soft label under a pack, at about `#2a` (found in game)

- **Symptom:** with a pack, a soft label whose opacity goes down to about `#2a` (0.165) had its outline suddenly more opaque.
- **Cause (by reading):** the same as 13.23 for the model form, in the one place the text had not been carried to: the copies of the outline (`OutlineTextPass`) hand the **full boost** of the glow (`flush.run(emission, ...)`) to the pack at any opacity, so a faint outline in the pass of the pack stays bright and looks almost opaque, while the one under `FAINT` (0.17), drawn after the frame, does not have it: the step is the boost on and off. `OutlineTextGeometry` (the exact silhouette) had been scaled in 13.28; this path had not.
- **Change:** `OutlineTextPass` multiplies the emission of each layer by its opacity (0 to 1), for both routes. With opacity 1 it is as before.
- **Not verified, and the alternatives if the step stays:** the lighting of the pack on the text (in the pass) against the flat program (after the frame) is not equalised; the next steps would be a curve (the emission times the opacity squared) or moving `FAINT` for the label.

### 13.33 The step of the soft label under a pack stays (found in game after 13.32): the threshold of the route, not the boost

- **What the model form does from 0.17:** the faint outline goes after the frame (`PACK_ALPHA_TEST` = 0.17, 13.26) because **the entity program** of the pack drops what is under about 0.157. That number is the program's: it was measured on the form drawn by that program.
- **What the label did:** it took the same 0.17 (`FlatShellRoutes.FAINT`), but its outline is drawn by the **text layers** (a different program, with the alpha test of the text, 0.1 in the game: its glyphs vanish under about `#19`). Between 0.17 and ~0.11 the outline was alive in the pass of the pack and the label sent it after the frame all the same: the route has other light (flat, no pack shading), and the step was that change, visible at the 0.165 the author measured (and not removed by the boost of 13.32, which is not the whole difference).
- **Change:** the label has its own threshold, `LabelFormRenderer#FAINT` = 0.11 (just over the test of the text). The outline stays in the pass of the pack down to there and leaves it only where it would vanish; the step, if any, is now at 0.11 of opacity, where it is much less visible. The flat forms, mobs, hulls and the model keep 0.17.
- **If the label vanishes in the pass of the pack above 0.11 with a pack** (the program of the pack for the text having a higher test), the number has to go up to where it vanishes: the author can read it off by lowering the opacity and watching where the outline goes. The glyphs of the label itself vanishing under `#19` is the game's text shader (not a limit to lift here).

### 13.34 The step of the soft label under a pack follows the threshold (finding), and a hook to calibrate it

- **Finding:** with `FAINT` at 0.17 the step was seen at `#2a` (0.165); with 0.11 (13.33) at `#1c` (0.11). It **moves with the threshold**, so it is the change of route (the pass of the pack, then after the frame) and not the boost: the outline looks **more opaque** in the route after the frame (the program of the text of the game, with the light of the world, no shading of the pack) than in the pass of the pack at the same opacity. Without a pack there is one route and no step. The exact cause of the difference (the lighting of the pack on the text, or how the pack blends a translucent text layer) is not readable from the code: the pack is not in the repo.
- **What was tried and why not more by reading:** the boost (13.32) and the threshold (13.33) are in; the alpha reaches the glyphs once in both routes (`OutlineTextPass`: `argb` from `OutlineGeometryPaint#flat`); nothing else in the label differs between the routes but the program.
- **Hook (temporary):** `LabelFormRenderer#AFTER_FRAME_SCALE`, read from the JVM argument `-Dbbs.label_after_frame_scale=<0..1>` (default 1: no change): the outline of a faint label drawn after the frame keeps that share of its opacity. The author lowers it (0.8, 0.6, 0.4) until the step at `#1c` is gone; that number is then put in as a constant (or the ratio is made a function of the opacity) and the hook is removed.
- **To check in game, with a pack:** the soft label with an outline from 1 to 0 around `#1c`, with the argument at 1 (the step), and lower values (the step should go away at some value).

### 13.35 13.33 and 13.34 removed; a temporary log to diagnose the soft label under a pack

- **Removed (the step stayed with both):** the own threshold of the label (`FAINT` = 0.11, 13.33) and the calibration hook (`AFTER_FRAME_SCALE`, 13.34). The label is back to `FlatShellRoutes.FAINT` (0.17). The scaling of the boost of the copies by the opacity (13.32) stays: the author confirmed it worked.
- **The log (temporary, to be removed with the cause found):** `LabelOutlineLog` (`outline/geometry`) writes to the logger `BBS/LabelOutline` at most **one line a second for each site**, with how many times the site was reached since the last line (`x<N>`):
  - `route` (`LabelFormRenderer#routeShells`): the opacity of the body and of the group, the render layers, whether a pack program is in use, whether it is faint, whether the group was queued, the No shading flag.
  - `outline` (`LabelFormRenderer#drawOutline`): the opacity of the group, the group a replay draws (`only`), the groups queued apart (`routed`) and whether this one is in them, the state of the pack, of the queues (flushing soft or after the frame) and of the preview.
  - `emit` (the flush of each layer): the emission, whether it goes in the emission of the pack and with which program, the depth and whether the draw is after the frame.
  - `layer` (`OutlineTextPass`): the opacity, the colour of the layer, the **alpha of the argb the glyphs are drawn with**, the emission, luminous, glow and width, the light.
- **What to look for:** (1) with the opacity just over and just under the step: is the outline drawn **twice** (`outline` with `routedHas=false` while the group was queued, or the `layer` line repeated by two draws at the same moment); (2) the `argbAlpha` of the two routes (it should be the same); (3) `emitted` and the program on each side (a different program = the pack's text program in the pass against the text program of the game after the frame); (4) which of the draws is a queue replay (`flushingSoft`, `flushingPost`).
- **How to read it:** start the game, lower the opacity of the label slowly through the step and back, then send `logs/latest.log` filtered by `BBS/LabelOutline` (a line per site and second: move the opacity slowly so there is one line on each side of the step).

### 13.36 What the first log said, and a second site

- **Read (about 57 lines, with the pack on and off):** the faint replay works as designed: `only=Key[...]` with `flushingPost=true`, `usesPack=false`, `usesPackProgram=false` (after the frame, the program of the mod); the soft replay of the body skips the queued group (`routedHas=true`, `flushingSoft=true`); `route` and `outline` agree. No sign of the outline drawn twice. The lines of the shadow pass and the other labels of the scene made the sample thin.
- **What it showed about the path:** there is **no** `layer` or `emit` line: the label's outline does not go through the copies (`OutlineTextPass` after the check of the silhouette) but through the **exact silhouette** (`OutlineTextGeometry#draw`, sheet and walls). The boost scaled in 13.32 (copies) is not on that path; its own boost was scaled in 13.28. So the step cannot be read from the logged sites.
- **Added:** a `geometry` line in `OutlineTextGeometry#draw` (pack or after the frame, opacity, the colour array it draws with, the emission and whether it is boosted, the program, luminous, glow, mode, walls, number of layers, the alpha of the style, the light), and the log skips the pass of the shadows. The log stays temporary.
- **Next read:** lower the opacity slowly through the step with the pack on, a single label in the scene if possible, and send the `geometry` lines on both sides: the alpha of `color` and the program are what is compared.

### 13.37 What the second log said, and the hook B (brightness of the route after the frame)

- **Read (`geometry` lines):** in the pass of the pack the outline goes through the program `entities_translucent` with the boost on (`emission` = the opacity, 0.17 to 0.20) and no step in `color` (alpha = opacity on both sides); under the threshold it is drawn after the frame with `outline_geometry` (the program of the mod, `emission` 0, `pack=false`): it **is** drawn as a form with No shading, by design. So the step is not an alpha applied twice; it is that route being **brighter**: the pack shades the outline in its pass (the boost, scaled by the opacity in 13.23, is small near the threshold) and the program of the mod draws the luminous layer flat at full brightness.
- **The 0.11 of 13.33 was a wrong guess:** the label uses the same program as the model (`entities_translucent`), whose threshold is the ~0.157 measured.
- **Hook (temporary):** `LabelFormRenderer#AFTER_FRAME_DIM`, from the JVM argument `-Dbbs.label_after_frame_dim=<0..1>` (default 1: no change). The outline of a faint label drawn after the frame has the **RGB of its colour** multiplied by it (`OutlineTextGeometry#withDim`, read by the silhouette path and by the copies of `OutlineTextPass`); its opacity is not touched. The author lowers it (0.8, 0.6, 0.4) until the step at the threshold is gone; the number is then fixed as a constant (or made a function of the opacity, so the brightness grows back toward 1 as the opacity goes to 0) and the hook is removed.
- **The logs stay** (`BBS/LabelOutline`, sections 13.35 and 13.36) until then.

### 13.38 The soft label under a pack: the faint outline is made of copies, in the pass (replaces the hook of 13.37)

- **Removed:** the JVM argument hook (`AFTER_FRAME_DIM`, `OutlineTextGeometry#withDim`); the author tried it and the step stayed.
- **What the author pointed out:** the **body** of the label keeps its opacity down to 0 with a pack, and the outline does not. That is the difference: the body and the copies of the outline are drawn by the **layers of the text** (the text program of the pack), the exact silhouette of the outline by the **entity program** (`entities_translucent`), which drops what has less than about 0.157 of opacity (log of 13.36). The faint route after the frame existed to dodge that test and is what stepped in brightness.
- **Change (label only):** (1) `routeShells` no longer sends the faint groups after the frame; (2) in `drawOutlineGroup`, the exact silhouette is **not used** while a pack is in use and the opacity of the group is under `FlatShellRoutes.FAINT` (0.17): `OutlineTextPass` draws the **copies** instead, through the layers of the text, as the body is drawn, so the outline keeps its opacity down to 0 and nothing changes route (same shading, same brightness). The translucent route of 13.31 (sorted soft queue, with an opaque body) stays.
- **Cost:** at the threshold the outline changes from the exact sheet and walls to the shifted copies of the glyphs (a small change of shape, with the same colour and light), where it used to change route. The glow, the luminous paints and the glint that the exact path made (`OutlineTextGeometry#redraw`, `glint`) are made by the copies path with its own rules below the threshold.
- **Not changed:** the other families keep the route after the frame of 13.29 to 13.30 (their shells are not drawn by the layers of the text). The logs `BBS/LabelOutline` stay until the author confirms.
- **To check in game, with a pack:** the soft label with an outline from 1 to 0: no step in brightness or opacity around `#2a`, the outline fading with the body down to 0; the change of shape at the threshold should be hard to see.

### 13.39 The temporary log removed

`LabelOutlineLog` and its calls (`route`, `outline`, `emit`, `layer`, `geometry`; 13.35 to 13.37) are removed: the step of the soft label under a pack is closed by 13.38. The sections 13.33, 13.34 and 13.37 describe changes that were tried and removed (they stay as history). What remains of that line of work is 13.32 (the boost of the copies follows the opacity, now the active path of a faint outline under a pack) and 13.38.

### 13.40 The mobs: the outline brighter under `#2c` (0.17) with a pack, luminous and soft (found in game)

- **Symptom:** lowering the opacity of a mob under about `#2c`, its luminous outline went up in brightness or opacity instead of fading (the family of the step of the model form and of the label).
- **Cause (by reading, a concrete difference between the routes of the mob, to be confirmed in game):** the faint groups go after the frame (13.29, `routeGroups`), and the replay there runs **the whole draw of the group**, including `Scope#glow`. In the pass of the pack `glow` draws only the halo when the program takes the emission (`emitted`: the brightness of the glow is the emission of the layer, which follows the opacity since 13.28). After the frame there is no pack (`usesPackProgram()` is false): `glow` also drew the **additive redraw of the brightness** over the outline, which the pass never has, so a faint luminous outline with a glow came out brighter than just over the threshold. The model form's route after the frame does not draw that redraw (its `shellColor` draws the colour only), which is why it did not show there.
- **Change:** a flag `faintReplay` set while the replay of a faint group runs; `glow` skips the brightness redraw (not the halo capture) when it is on, as it does with `emitted`. The luminous paints and the glows with a mask (`redraws`) are not touched.
- **Not changed, and the limit left:** a luminous outline **with no glow** is flat at full brightness after the frame and shaded by the pack (a boost scaled by the opacity) in the pass: the step the label showed (13.37 to 13.38) is the same difference; the label solved it by staying in the pass with copies, which the cuboids of a mob cannot do. If it stays visible without a glow, the options are to leave it or to dim the route after the frame by a measured factor.
- **To check in game, with a pack:** a soft mob with a luminous outline **with a glow** and one **without**, lowering the opacity of the form through `#2c`.

### 13.41 The route after the frame for faint outlines is now a setting, off by default

- **Decision of the author:** with a pack, the faint outline that goes to the route "as No shading" (13.21 to 13.30, 13.38) always showed a step (in brightness or opacity) at its threshold in the mobs and the other families, and the base form itself disappears at once under about `#28`. So **by default the outline disappears at once too**, as the form, and the route after the frame is optional.
- **The setting:** `outline_faint_after_frame` (`BBSSettings#outlineFaintAfterFrame`, category `modifiers`, **false** by default; strings in the 22 languages: "Outline (Geometry): faint outlines after the frame" and its comment). `FlatShellRoutes#faintAfterFrame()` reads it.
- **Where it applies (every family):** the model form (`shellColor`, `faint`), the recorded hulls (`OutlineRecordedHulls#deferFaint`), the mobs (`OutlineMobShells#routeGroups`, the faint branch), the flat forms (`FlatShellRoutes#route`, the faint branch) and the label (13.38: the faint outline made of copies, in the pass; off, the exact silhouette stays and it goes where the program of the pack drops it). **Off** (default): none of those routes runs, a faint outline under a pack goes where the program of the pack drops it (about 0.157). **On:** what 13.21 to 13.38 describe, with its step.
- **Not affected:** without a pack nothing of this runs; the translucent route (sorted soft queue, 13.15 to 13.16 and its ports) and the scaling of the boost by the opacity (13.23, 13.28, 13.32) are not behind the setting. The label with the setting off loses the improvement of 13.38 (the outline faded with the body down to 0): turn the setting on to get it back.
- **To check in game:** with a pack, with the setting off the outline of a soft form disappears at once where the form does (no step); on, it fades to 0 with the step each family had.

### 13.42 The glint over a faint outline follows the outline (found in game, glint on an outline with render layers)

- **Symptom:** with a pack and the setting of 13.41 off, the faces of a faint outline are gone (dropped by the program of the pack under about 0.157) but the glint over them stayed visible: the glint has its own program and no such test.
- **Change:** `FlatShellRoutes#dropsFaint(opacity)` (a pack in use, the route after the frame off, the opacity under 0.157, the measured one) and `shellGlint(opacity)` (0 when it drops). Every glint over **shells** asks it: the model form (the three draws that use `elements.opacityOf`), the hulls (`drawHandle` and the flat sprite glint), the mobs (`OutlineMobGlint#draw`), the flat forms (`OutlineFlatPass#glint`) and the text (`OutlineTextGeometry#glint`). The glint over the **body** is not touched.
- **Not changed:** with the setting on (the route after the frame) the outline is drawn there and so is its glint (`dropsFaint` is false); without a pack nothing changes.
- **To check in game, with a pack and the setting off:** a glint on an outline (also in another render layer) with the opacity lowered through 0.157: the glint goes with the faces, not before and not after.

### 13.43 The glint over a faint outline went out too early (found in game)

- **Symptom:** with a pack, the glint over the shells went out a little before the base form, which is gone at about `#1b`.
- **Cause:** the threshold of 13.42 (`PACK_DROPS` = 0.157) was the one of the faces of the outline (the alpha test of the entity program); the glint is meant to go with the form (0.106).
- **Change:** `PACK_DROPS` = 0.106 (`#1b`). The faces of the outline are still dropped by the pack where it drops them; only the glint's limit moved.
- **To check in game, with a pack and the setting off:** the glint over the outline disappears with the base form, at about `#1b`.

### 13.44 The threshold of the glint adjusted to `#19` (author's reading)

`PACK_DROPS` = 0.1: `#1a` (0.102) is the last opacity where the base form is visible, and from `#19` (0.098) down it is invisible, so the glint over the shells is dropped under 0.1 (it was 0.106 in 13.43).

### 13.45 The inspector: trackpads in a grid, and one name for the included layers

- **Trackpads instead of a slider a row.** `UIModifierRenderLayersSection#LayerList` shows each number as a **trackpad with its remove icon on the right**, in rows of up to **6** (`MAX_PER_ROW`); how many fit in a row is computed from the width of the section (`CELL_WIDTH` = 64 pixels a cell, at least one), and the rows are built again when the width changes. The last row is completed with spaces, so every trackpad has the same width.
- **Repeats stay.** The list keeps its own **slots** (what is shown, in order). Changing a trackpad to a number that another already has **no longer merges them**: both stay, the stored set has the number once (`RenderLayerSet` is a set), so the repeated one does nothing. The slots are not stored: reopening the form shows each number once. Removing a slot removes only it (the set keeps the number while another slot has it); the add menu still offers only numbers that are not in the set.
- **One name.** The list of included layers has **one title for every type**: "Capas incluidas" / "Included layers" (the key `render_layers.included`, re-translated in the 22 languages). The Outline (Geometry) no longer calls it "Capa del contorno" and the Visual outline's first list no longer says "Que contornea": the tip of each type says what the layers mean for it. The **second list of the Visual outline** (the layers its contour belongs to, the output) is another thing and keeps "Capa del contorno". The key `render_layers.outlines` (no longer used) is gone from `UIKeys` and the 22 languages.
- **Checks:** client compile, `ModifierTypeContractCheck`, `RenderLayersCheck`; the JSON of the 22 languages is valid. **Not seen in game:** the grid at several widths (the inspector narrow and wide), dragging a trackpad (it must not lose the drag), adding and removing with repeats, and the title of each type (effect, Outline Geometry, Outline Visual).

### 13.46 The trackpads were still sliders (found in game)

`UITrackpad#isSlider()` is true for any trackpad with a **bounded range** (min and max): it is drawn and dragged as a slider that takes the whole width of its cell. The layers have a range (0 to 255), so 13.45 kept the slider. Now the trackpad of a layer only has the lower limit and is an integer (`limit(MIN).integer()`): a plain number field, and the upper limit (255) is kept by the callback, which also puts the clamped value back in the field.

### 13.47 Render layers unfold from an icon in the header of the modifier

- **No more `UISection`.** The section is no longer a block of the panel (`UIModifierPanel` stopped mounting it): `UIModifierRenderLayersSection` is a plain column (no title, no fold) and the panel only binds it (`syncRenderLayers`) and tells whether the type has it (`hasRenderLayers()`, `getRenderLayers()`).
- **New icon in the header.** `UIModifierInspectorFrame` adds an icon (`Icons.GALLERY`, tooltip "Render layers", the existing key, so no new strings) **to the left of the "?"**, only for types with the section. `UIModifierTitle` reserves the width of both icons.
- **Where it unfolds.** Header at the bottom (default): the section opens **above** the header, under the inspector. Header on top (setting `modifiersInspectorTitleOnTop`, also when the row is detached above the key header in the film editor): it opens **below** the header. While the variables catalog is shown, the section is hidden.
- **Limits:** the open state lives in the frame, so it closes when another modifier is selected (it is not stored); the icon is a placeholder from the atlas (a dedicated one would need new art). Not seen in game.

### 13.48 Glint on a Framebuffer form that faces the camera (billboard / camera content)

- **Glint over the outline stayed still (no pack).** The glint program picks the plane of the Form mapping from the normals it receives, which it expects in the space of the *normal matrix of the stack* (the one the vertices of the form carry). The shells of the flat outlines (`OutlineMobWalls#sheetMesh/wallMesh`, `OutlineFlatPass#sheet`) wrote them with the *position* matrix. They are the same for a form placed in the world, but `FramebufferLookAt#faceCamera` bakes the view into the position matrix only, so the normals of the outline pointed to another side than the ones of the quad and the pattern was projected on a plane where it does not vary. `OutlineFlatWalls#glint` now takes those normals to the space of the stack normals (`normalsToStack`: normal matrix times the inverse of the rotation of the position matrix), which is the identity for a form that is not turned this way. It applies to every flat form (billboard, extruded, framebuffer), where it matches what the face of the form writes.
- **Glint over the face under a shader pack.** `FramebufferFormRenderer#drawGlint` ran with no `supportingFormUv`, so the pack program got the texel of the buffer and sized the pattern for a screen-size texture (tiny, repeated), and nothing cut it by the alpha of the buffer. It now runs in `supportingFormUv` + `withRecordedHull` (the Form mapping is made from the position on the quad and the alpha of the buffer is the mask, where the pack program was patched), and `drawGlintQuad` writes the position as UV when the program does not make the mapping (as the billboard does).
- **Limits / not done:** the glint of the forms *inside* the buffer (drawn into it with the ortho projection and, with camera content, the oriented stack) was not touched: if it still looks wrong with a pack it needs its own measurement. Without a pack the UV mapping of the face glint is unchanged. Not seen in game (both fixes come from reading the code).

### 13.49 Framebuffer glint under a pack: the Form mapping was made from transformed positions (log of `BBS/GlintDebug`)

The temporary log showed that, under a pack, the only glint of a framebuffer form is the one of its quad (`FramebufferFormRenderer#drawGlint`; the form inside the buffer has none through `GlintModelPass`), and that the matrices of the quad and of its outline are the same and right without a pack (the view in the model-view, its inverse in the stack, so the pattern is in the space of the quad). Under a pack, 13.48 made the program of the pack make the Form mapping (`bbsToForm * iris_Position`) with the identity as `bbsToForm` (the one of a recorded mesh), but the quad writes its vertices **already multiplied by the matrix of its stack** (`fill(... matrix ...)`), so the pattern was measured in the space of the camera: it changed with the rotation of the view. `GlintModelPass#withHullToForm` now gives that matrix (the inverse of the matrix of the stack) and the framebuffer uses it. The glint over the transparent pixels was not explained by the log: with the mask on (`Mask by alpha applied to the program glint` is in the log) the alpha of the buffer should cut it; to be checked in game. The temporary log (`GlintDebugLog`, the call in `GlintModelPass#layer`) is still in.

### 13.50 Glint of a flat form that faces the camera: the pattern is measured before it faces the camera (found with the log and a clue of the author)

The log showed the matrices right and consistent, but the space they give is the one of the quad **after** `faceCamera`, so the Form mapping (pattern in the space of the form) was fixed to a quad that always shows the same side to the camera: the glint did not move when the view turned. It looked right at the first entry to the world because the look-at sample does not exist yet then (the form is not turned). New `FlatGlintSpace` (the matrix of the stack before facing, and after): the own program gets `ViewToForm` of the form before it faced the camera (`GlintModelPass#withViewToForm`) and normals in the matching space (`fromPosition` for the shells of the outline, `fromLocal` for the quad); the pack program gets `toForm` of the same space (`withHullToForm`). It is the identity of the old behaviour when the form does not face the camera. Only the Framebuffer form uses it (Billboard and Extruded pass no space). The glint of the shell sheet of a flat outline now also opens the mask by alpha of the pack program with the silhouette of the sheet (the glint covered the transparent texels with a pack). Not seen in game. The temporary `GlintDebugLog` is still in.

### 13.51 Glint of a flat outline: the plane of the pattern comes from the face, not from normals

The glint over the shells showed vertical streaks, with and without a pack: the Form mapping picks its plane from the normal that reaches the program, and the algebra that gives a form that faces the camera the right one (13.48, 13.50) could not be checked. The own program has now an `DerivedNormal` uniform (`GlintModelPass#withDerivedNormals`): the weights of the three projections come from the cross product of the derivatives of the position of the fragment (as the patch of the pack program already does), so the pattern lies on the face whatever the matrices. It applies to the glint over a flat outline (`OutlineFlatWalls#glint`, every flat form) and to the glint of the quad of the Framebuffer. Under a pack the shell sheet now also asks the program to make the Form mapping from the positions it writes (`toForm`), together with the mask, as the quad does; before it read the texel of the silhouette as the glint coordinate. Not seen in game; `GlintDebugLog` is still in.

### 13.52 The sheet of the glint over a flat outline kept the field of the first frame (framebuffer)

`OutlineFlatPass#sheet` (the sheet the glint draws over a flat outline when the shape is not the exact one, which is always the case for a framebuffer or a video) asked the silhouette with `still = true` written in the call, so the field of the image was **kept** (`KEPT_FIELDS`, keyed by the texture and its size) and never made again: the glint followed the silhouette of the first frame the buffer had, not the one of the content that moves (camel turned by the camera content). It looked right once after entering the world (the field was made fresh) and wrong afterwards, and after leaving and entering again without restarting (the kept field lived on). The real `still` of the form now goes through (`sheet(..., still, ...)`), so the field of a framebuffer or a video is made every time, as the color of the outline does. This, and not the matrices or the normals (13.48 to 13.51, which stay as safe improvements), was what kept the glint away from the outline. Not seen in game; `GlintDebugLog` is still in.

Update: the temporary `GlintDebugLog` was removed once 13.52 was confirmed in game (framebuffer glint works with and without a pack).
