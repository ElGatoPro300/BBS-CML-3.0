# Outlines across body parts — one contour for the whole

> **Status:** **Decisions of section 5 signed off (as proposed).** **PG ✅.** **P2a ✅, P2b ✅ (color effects only; translucent and layer split left, P2c).** **Phases reordered (after P1): P2 cubic rest and translucent, P3 BOBJ and mobs, P4 flat / hulls, P5 shader packs, P6 Visual outline, P7 closure.** **P0 ✅ (read-only; the findings are in section 2b; not yet measured in game).** **P1 ✅ (implemented, compiles, outline checks green; in-game verification pending; see 4b).** One phase per request; mark each ✅ when it lands.
> **Related:** [outline-geometry-modifier-blueprint.md](outline-geometry-modifier-blueprint.md) (two passes, shells, nesting, OG4 layered order),
> [outline-geometry-all-forms-blueprint.md](outline-geometry-all-forms-blueprint.md) (mob / BOBJ / flat forms),
> [outline-modifier-blueprint.md](outline-modifier-blueprint.md) (the Visual outline, mask views),
> [render-layers-blueprint.md](render-layers-blueprint.md) (what an effect reaches).

---

## 1. Problem

Since "Include body parts" became a common option (default on), an Outline with scope Form reaches the body parts of the form. The first test in game (a player with a gradient outline and another player as a body part on its head) shows the contour of the **parts** is drawn **inside** the overlap: the base form and the body part each make their own contour, and nothing removes the contour that, seen from the camera, lies in the interior of the combined shape.

Goal: the outline of a modifier that covers a form and its body parts is the **contour of the union** (the outer rim of everything together), as it already is for a single form. Interior borders between the base and a body part, and between body parts, are not drawn.

Non-goals: contours of two *different* modifiers that cross (settled by OG4 and the group order); changing the look of the rim (thickness, gradient, glow); mobs / BOBJ / flat forms beyond the phase that names them.

---

## 2. What the code does today (read, not yet measured)

| Fact | Where |
|------|-------|
| Geometry outline: shells are drawn **per model draw**; the color pass runs before the body without depth write (the body covers what is not the rim) and the depth pass after it. A body part is another model draw, so it gets its own pair of passes. | `OutlineGeometryRenderer` (class doc) |
| The shells that go into a Visual outline are hidden by a **silhouette of the body of that form only** (`bodyMask` → `OutlineBodyMask.render`). | `ModelOutlineRenderer.captureShells`, `OutlineBodyMask` |
| `captureShells` returns unless `model == group.owner`: a nested form's shells are captured only through its own group. | `ModelOutlineRenderer.captureShells` |
| The mask views of a Visual outline are **shared with the forms nested in the owner** (`Group.views`), so the Visual outline already works over a union of masks. | `ModelOutlineRenderer.Group` |

Hypotheses to confirm in P0 (they are what the plan stands on):

- **H1 (geometry).** A shell is depth-tested only against what was drawn before it. The shell of a body part meets the body of the base only if the base was drawn first, and the shell of the base is overpainted or kept depending on the order of the two draws. Nothing says "this fragment is inside the body of another form of the same group".
- **H2 (visual).** The contour of the Visual outline is an edge of the shared mask, so its union should already be right for the bodies; the interior lines come from the **shells of the geometry outline** that are put into the same silhouette with a mask of their own form only (see the table).

---

## 2b. P0 findings (code read; nothing changed)

**Geometry outline, opaque form (the case of the screenshot).** Order of one form (`ModelFormDrawPipeline`, `drawColor` around line 1435, `shellDepth` around 925):

1. shell **color** of the form, no mask (`mask = 0` unless the form is translucent), depth-tested against what exists, **no depth write**;
2. the **body** of the form (it covers the shell color that is not the rim);
3. shell **depth** of the form (`drawDepth`), after the body, so a shader pack sees the rim.

A body part is another model draw (`renderBodyParts` of `ModelFormRenderer`) with its own table (`OutlineGeometryModifiers.wholeTableOf` collects the ancestors' modifiers with the prefix) and the same three steps, **after** the base has finished them. Consequences:

- The base's shell color that sits where the part will be (above the head, now inside the body of the part) is already in the frame, and its **depth was written in step 3**, so the body of the part, drawn later, fails the depth test there: the base shell is neither covered by the part's body nor removed. This is the interior line at the junction.
- The part's own shell below its body sits inside the head of the base; where it is in front of the base's depth it stays visible, because no mask knows the base's body.
- The only "inside a body" test that exists is the silhouette of **that form's own body** (`bodySilhouette` → `OutlineBodyMask.render`), made only for translucent forms and passed as `mask` to its own shells. It never contains another form's body. **H1 confirmed as the cause for the geometry outline (by reading; not by a capture).**

**Visual outline.** `ModelOutlineRenderer.begin`: a nested form with no table of its own just reuses the active group; a nested form that **has** a table (the part gets one because the modifier reaches it) makes a **new `Group`** that shares the `views` of the root but has its own `Entry` objects, and each entry takes its own id (`entry.view.addGroup(...)`). Contours are made per group id, so two groups that touch give a border between them. **H2 revised:** the seam is probably the **new group per body part**, not only the shells; confirm with an in-game capture (Visual outline, Include body parts on, with and without a geometry outline). `captureShells` has the same limit as the geometry case: it returns unless `model == group.owner` and hides with the body of that model only.

**Families.** Cubic model forms: confirmed above. Mob, BOBJ, flat, item / block / structure hulls: they use the same `drawColor` / `drawDepth` order or `OutlineFlatContour.captureShells` with their own hull, so they share the cause; not traced one by one (P4).

**Call sites for P1/P2.** `ModelFormDrawPipeline` (shell color ~1435, deferred pack branch ~1365, depth ~944), `OutlineGeometryRenderer.drawColor` / `drawDepth`, `OutlineBodyMask.render`, `ModelOutlineRenderer.begin` / `captureShells`, and the place where the part form is drawn (`ModelFormRenderer.renderBodyParts`) to know the group of a part.

**What this changes in the plan.**
- P1 stays, with one more need: the union has to exist **before** the base's shell depth (step 3) is written, or step 3 of the base has to wait until the bodies of its parts are drawn. So P2 (explicit order) is probably not optional for the geometry outline: the shells of the group are drawn after the last body of the group.
- P3 starts from the group/id question: a body part reached by the same modifier instance should **join the owner's entry** (same id) instead of making a new group.
- Open point for P1: how the renderer knows, when the base draws, that parts follow (the owner form is drawn first and calls `renderBodyParts` inside its own draw; a "group scope" that opens in the base draw and closes after its parts is the natural place).

---

## 3. Approach

Make the "inside another body of the group" test **global to the group** instead of per form.

- **A. Shared silhouette of the group (recommended).** While a group of forms (the owner and the body parts it reaches) draws, keep one accumulated silhouette of **all their bodies** (the mask texture the code already makes, rendered once per form and merged). A shell fragment is discarded where that silhouette is set, whichever form's body set it. Needs the shells to be drawn after every body of the group is in the mask, or the mask to be built for the whole group up front.
- **B. Depth against the group.** Defer the shell color pass of the group until its last body is drawn, and depth-test it against the combined depth. Simple in the idea, but the color pass is before the body on purpose (shader packs read the depth buffer and would take the rim for the sky), so it fights the existing design.
- **C. Stencil of the union.** Mark the union in the stencil and draw the rim outside it. Clean result, more GL state to keep safe with Iris / Sodium.

A is the plan; B or C only if A fails a pack. The default stays "everything in one group".

---

## 4. Phases

Each phase is one request; stop after each and wait for the commit / in-game check.

| Phase | Content | Done when |
|-------|---------|-----------|
| **P0 ✅ — Read and measure** | No behaviour change. Trace, for a base form with one body part and an Outline (Geometry) with Include body parts on: the order of draws (base body, base shells, part body, part shells), what each mask holds, and which fragments produce the interior lines. Same trace for the Outline (Visual) with and without a geometry outline on the same form. Confirm or correct H1 and H2, and list which forms families are affected (cubic, mob, BOBJ, flat). Output: findings added to this document and the exact call sites to change. | H1 / H2 settled in writing; no code |
| **P1 ✅ — Group silhouette (cubic models)** | A small object owned by the outline renderer for one frame: the union mask of the bodies of the forms that share a modifier group (domain-free, client only). The body mask of a form is merged into it as the form draws; the geometry shells of every form of the group read the union instead of their own mask. Cubic models only; the group is the owner plus the body parts the modifier reaches (`LimbReach` / the `includeBodyParts` option). | The captured player with a player on its head shows only the outer rim in game; a single form is unchanged |
| **Gate before P2** | Nothing is written until the author has tried P1 in game (the list of section 4b) and said how it looks; a fault found there (draw order, light of the flat body, shared pose) is fixed in P1 first, because every later phase builds on it. | P1 verified or corrected |
| **P2a ✅ — Cubic: glow and the glint over the shells** | Implemented (not verified in game): in the group, after the color, the halo (`OutlineGeometryRenderer.glow` with the union mask), then the depth, then the glint over the shells (`withBodyMask(mask)`, tested equal to that depth, the same order as a glint drawn after the body). `canGroupShells` no longer excludes glint or glow. |  |
| **P2b ✅ (partly; translucent: P2c done, section 4d) — Cubic: color effects** | Implemented (not verified in game): a form whose color effects with a shader step (tint, paint, grade, masks) reach the shells now joins the group: the shells are drawn at the end with the same two draws the first pass uses (`FIRST` with the union mask for the first, `PAINT` for the added ones) through `ModelSurfaceColorPass.render`, while the body keeps its own pass. Left out on purpose: effects that only add glow / luminous paints to the shells (they keep the old path), the split by render layers (by default every shell is in layer 0, so it only matters when the author separates layers; a group with plain shells and opaque alpha would change nothing) and **translucent forms**, which need a decision: their shells are sorted with the soft queue, which ends after the group, and a union silhouette would have to leave out translucent bodies. Read in **P2c**: see section 4d (no code; options A and B). | A cubic form with a tint or a paint on the body and the outline and a body part shows only the outer rim |
| _(old P2b text)_ | What is left of the old P2: forms with color effects on the shells (the outline is part of the color draw there), the split by render layers (a pass per group with its opacity) and translucent forms (their own silhouette replaced by the union; the soft queue ends after the group). To be read first. | A cubic form with parts and any of those cases shows only the outer rim |
| _(old P2 text)_ | The cubic family finished: shells with glow, glint, luminous and color effects (those passes are deferred together and in the same order as today), the split by render layers, and translucent forms (their own body silhouette is replaced by the union; the part of the draw that goes to the soft queue and ends after the group is the difficulty, so it is read first). Replaces the old "draw order" phase: the order (all bodies, then the shells) is the rule of the frame. | A cubic form with parts and any of those effects shows only the outer rim; the cases of P1 are unchanged |
| **PG ✅ — Gradient anchored to the owner** | Section 4c. Own phase: independent of the group of shells, touches the domain table (a flag per contribution) and `OutlineGradientPaint.row`. | A gradient runs unbroken from the base to its body parts |
| **P3 ✅ — BOBJ and mobs (P3b), not verified in game, see 4e** | One adapter each for the `OutlineGroupShells` interface (body draw, shell draw given the mask): BOBJ (`OutlineBobjHull`, `OutlineBobjMiter`, own mask) and mobs (`OutlineMob*`, bone by bone routing, `OutlineMobMask`). | A BOBJ or a mob with a part, and a mixed group (cubic base, mob part), show only the outer rim |
| **P4 — Flat forms, items, blocks, structures: P4a ✅ read; P4b ✅ for the hulls (items, blocks, structures); P4c ✅ for billboard, extruded and framebuffer forms (see 4f); label and text left** | **P4a read-only first** (as P0): how `OutlineFlatContour`, `OutlineFlatPass` and the recorded hulls decide what is hidden, and whether they use a screen mask or the depth only; findings written here. **P4b** the adapter, or the decision that a family needs none. | P4a written; P4b per family: the rim only |
| **P5 ✅ (partly, see 4h) — Shader packs** | The shells inside the pass of the pack (bloom, emission, patched programs that read the mask): how to join the group there, or to move them after the composite as the luminous ones already are. The author checks it with Iris and the packs he uses; Claude cannot. | With a pack the rim is the same as without it, bloom kept |
| **P6 ✅ — Visual outline (see 4g)** | Apply the union where P0 found the seam: a body part reached by the same modifier joins the owner's entry (same id) instead of making a new group; `captureShells` reads the union. Nothing is done if an in-game capture shows the Visual outline already unions. Also revisits decision 2 (a part with an outline of its own keeps its contour). | A Visual outline over a form with parts has no interior line |
| **P7 — Checks and closure** | Java check for the union rule (pure part: which forms belong to a group, the merge of masks as data); the existing outline checks stay green; the options that disable it (Include body parts off must give the old per-form contours); notes in `outline-geometry-modifier-blueprint.md` and the README index; in-game checklist. | Checks pass; in-game list written |

---

## 4b. P1 as implemented

- **`OutlineGroupShells`** (client, `forms/renderers/outline/geometry`): a frame of one frame-of-the-game. `FormRenderer.render` opens it for a form that has body parts (not in picking or shadow passes); the body parts join the open frame. Forms leave `(body draw, shell draw)` in it; when the scope closes, after the last part, it renders all the bodies flat into **one** `OutlineBodyMask` silhouette and then draws each form's shells (color, then depth) hidden where the silhouette is set.
- **`ModelFormDrawPipeline`** (`canGroupShells`, `deferGroupShells`, the `grouped` flag in `meshDrawBody`): a draw is deferred only in the plain case: cubic model, opaque (form and shells), no shader pack, no glint, no glow or luminous layer, no color effect, no split by render layers, drawn live (not a soft replay). Then the shell color pass before the body and the shell depth pass after it are skipped, and the pair is deferred with the pose, a copy of the matrices and the shape keys of that moment (the light state of the draw is put back for each). Everything else draws as before.
- **`OutlineGeometryTable.hasGlow()`** added for the condition.
- Decision 2 (a part with an outline of its own keeps its contour) is **not** done in P1: every form of the frame that draws plain shells joins the union, so a part's own outline is hidden wherever any body of the group covers it. To revisit with P3 (groups and ids).
- **Found in the first in-game test (log):** the first version also left out forms with a **luminous** outline, which is the default of the author's test form, so nothing changed; luminous is now allowed (without a pack the same pass draws it). Glow still keeps a form out (it is P2).
- **Framebuffer forms:** what a framebuffer form draws is another scene, drawn into its own target. Include body parts does **not** cross that boundary (`ModifierEnv.framebufferBoundary`, set by `ModifierStackWalk`, read by `LimbReach`): since the option became default-on, the outline and the glint of a framebuffer form reached the forms inside it and, under a shader pack, their glint was drawn on screen with the matrices of the offscreen draw (low center, upside down). The group of shells also gets a frame of its own inside a framebuffer form (`OutlineGroupShells.isolate`). Trail and Array copies are not limited by it on purpose: they copy the whole tree as a unit, so with Include body parts on a copy of a framebuffer form carries its content (as the old `propagate` did).
- Not covered yet (they keep the old per-form behavior): translucent forms, shader packs, glint / glow / luminous / color effects on the shells, render-layer splits, BOBJ, mobs, flat forms, hulls.
- Cost: one extra flat render of the body of each deferred form per frame.
- **In-game checks to do:** a player with a player body part on the head and a gradient Outline (Geometry): only the outer rim; a single form with no parts unchanged; two parts side by side; a part that sticks out of the base; toggling Include body parts off; the form editor preview.

---

## 4c. Gradient anchored to the owner (found in the first in-game test, not done)

**Symptom.** With a gradient outline, each body part starts the gradient again: the coordinate of the gradient is the height measured **from the bottom of the bounds of the model that is drawn** (`OutlineGradientPaint.row(gradient, bounds, groupToModel)`, 0 at its bottom, 1 at its top, the placement of the gradient in heights of that model). A part has its own model, its own bounds and its own space, so its gradient begins at its own feet.

**Idea.** For the layers a body part gets from the modifier of the owner (Include body parts), the gradient coordinate is measured in the **space and bounds of the owner form**, so the colors continue from the base to the parts as if the whole were one model.

**Shape of the change (to be confirmed by reading in the phase):**
- A small frame-scoped object (next to `OutlineGroupShells`, opened by the same scope): the bounds of the owner model and the matrix of the owner's stack. Each part draw gives its own bounds and the matrix part → owner (`inverse(owner stack) × part stack`).
- `OutlineGradientPaint.row` is the one place that makes the row (nine call sites: cubic, mob, flat, text, hulls): it takes the frame, if there is one for a layer that comes from the owner, replaces the bounds by the owner's (keeping the growth of the layer) and puts the matrix between the group matrix and the placement. Families get it without changes of their own.
- The layers must say where they come from: the table needs a flag per contribution ("inherited from an ancestor's modifier"), set when the host chain has a prefix. A layer that a part's **own** modifier makes keeps its own frame (decision 2 of section 5).

**Implemented (PG ✅, cubic and BOBJ model forms, not verified in game):**
- Domain: `OutlineGradient.inherited` (a 12th component); `OutlineGeometryStyle.withInheritedGradient()` (only the Gradient mode and the Rainbow one that is a gradient; the rainbow keeps the flag); `OutlineGeometryModifier.contributeOutlineGeometry` marks the style when the stack is an ancestor's (`prefix` not empty), so a layer a part makes with its own modifier keeps its own frame.
- Client: `OutlineGradientAnchor` (owner box, own box, matrix part → owner) read by `OutlineGradientPaint.row`, the single place that makes the row: for an inherited gradient it uses the owner's height and bottom (with the growth of the layer) and puts the matrix in front of the group matrix. `OutlineGroupShells.anchorFor` leaves the owner's box and matrix in the frame when the owner draws and gives each part its anchor; the call site in `ModelFormDrawPipeline` sets it for the draw, and the draws that run later (replays of the queues, the deferred shells of the group) carry it.
- A new case in `OutlineGradientAxisCheck` covers the anchored row and the grown layer.
- Not covered: mobs, flat forms and hulls that are parts of an owner (their own callers of `row` read the anchor too, but nothing sets it for them yet), the Visual outline, and an owner that is not a model form (no box: the part keeps its own frame).
- In-game checks: a player with a gradient outline and a player body part on its head, the colors run on from the base; the gradient with a translation, a rotation and cycles; a part with its own outline modifier keeps its own gradient; the owner alone unchanged; sinking the part below the base.

**To sign off before it is written:**
1. The gradient of an inherited layer is anchored to the owner's bounds (not to the union of all bounds). *Proposed: the owner's, which is what the author asked for.*
2. A part whose own modifier makes a layer keeps its own gradient frame. *Proposed: yes.*
3. If the owner is not a model form (no bounds), the parts keep their own frame. *Proposed: yes.*
4. It applies whether or not the shells are in the group (it is independent of P2–P5), so it can go first or last. *Proposed: right after P2, because it is the more visible one.*

---

## 4d. P2c read (translucent cubic forms) — findings and options, no code

**What the code does.** A translucent form never draws its shells at the time of its own draw: `ModelFormSoftDraw.submit` splits it limb by limb into the soft queue (or the post-composite queue) and the replays run **after** the group has closed, sorted by distance (`deferBones`, `deferForm`). Inside each replay the shells already use a **silhouette mask of the own body** (`bodySilhouette` in `shellColor`, `firstMask`, `shellMask`, the glint masks): they are not order dependent on the body, which is why the union idea fits them. What does not fit is the lifetime: `OutlineGroupShells` flushes at the end of the form draw, and `OutlineBodyMask` has one shared texture that every `render` clears.

**What it would take (option B).**
1. A frame token captured when a translucent form builds its draw (while the frame is open) and kept in the closures that run later.
2. At the close of the frame, the bodies of the translucent members are drawn flat into a **mask texture of the group**, not the shared one (a small pool, freed at the next frame), because the queues run later in the same frame.
3. `bodySilhouette` (about six call sites: `captureShells`, `shellEffects`, `shellColor`, `meshDrawBody`, the glint branches) returns that texture when the draw belongs to a group, and the own silhouette otherwise.
4. Mixed groups (an opaque base with a translucent part, or the reverse): the opaque members are flushed as today; the union mask must include every body of the group whichever queue draws it, so the flush has to know both kinds.

**Risks.** The lifetime of the textures across the queue; six call sites that must agree; the opaque-and-translucent mix; nothing of it can be checked here, only in game, with the soft queue, with and without a pack.

**Options.**
- **A (recommended now).** Leave translucent forms with per-form contours, written as a known limit; spend the effort on what the author needs first: PG (the gradient anchored to the owner) and P3 / P4 (the other types of body parts under one base, which the author asked to handle).
- **B.** The design above, as phases P2c-1 (mask textures of the group and the token), P2c-2 (the call sites), P2c-3 (the mixed groups), each verified in game before the next.

**Status: option B chosen by the author and implemented for cubic models without a pack (not verified in game).**
- `OutlineBodyMask` has four slots (0 the shared one, 1-3 for groups) and can keep the mask of a holder in its slot (`render(body, slot, holder)`); a mask still in its slot is not drawn again, a slot taken by another group is drawn again when needed.
- `OutlineGroupShells.Frame` keeps the bodies of every form of the group that has shells (`addBody`, registered once per draw in `renderGeometry`, not for hidden bodies); `defer` now leaves only the shells; `within(frame, draw)` lets a draw that runs later (a replay of the queue, after the frame closed) read `unionMask()`, the silhouette of all the bodies in the slot of its group (0 while the frame is open, then the own silhouette is used).
- `ModelFormDrawPipeline`: `meshDraw` enters the frame of the draw while it runs; `bodySilhouette` and the translucent branch of `shellColor` give the union mask when there is one.
- Left for the other phases: BOBJ, mobs, flat forms (P3, P4), shader packs (P5). Translucent forms in those families keep per-form contours until then.
- In-game checks: a translucent base (Color Alpha below 1) with a body part and an outline: only the outer rim; a translucent part on an opaque base and the reverse; two groups at once; fade in and out.

---

## 4e. P3 — BOBJ done, mobs read

**BOBJ.** The BOBJ model forms go through the same `ModelFormDrawPipeline` as the cubic ones (`OutlineGeometryRenderer.supports` takes a BOBJ model with a VAO, the flat body mask renders any `IModelVAO`), so the group path was opened to them: `canGroupShells` and the registration of the body (`addBody`) accept `BOBJModel`, the pose is kept by `BobjPoseSnapshot` (through `poseOf`), and the glint over the shells of the group uses the BOBJ route (`supportingFormUv` + `withModelMask`) as the glint drawn before the body does. The gradient anchor (PG) already reached them. Same limits as the cubic ones: opaque and translucent without a pack; the soft BOBJ with its two passes keeps its own order.

**Mobs (not implemented, findings).** `MobFormRenderer` does not use the pipeline above: `OutlineMobShells.Scope` collects the cuboids while the game draws the mob and draws the shells when its scope closes (`close` → `captureContours`, `routeGroups`, `draw`), with a silhouette built from the recorded faces (`OutlineMobMask.render(parts)`, with the model-view matrix of the moment) and its own queueing of faint and translucent groups. To join the group it needs: (1) the faces of its body as a mask draw that can run at the end of the group (the `Part`s plus the view matrix), (2) its `draw()` deferred to the frame with the union mask in place of its own (the mask is read inside `drawGroup`), (3) the queued routes (`routeGroups`, `noteQueued`) to read the union too. About 1900 lines of class and three queue routes, with no way to check them here, so it is its own phase, **P3b**, to be decided by the author: do it, or leave the mob contours per form (a mob as the base or as a part of a mixed group keeps its own contour, and its body is not in the union of the others).

**P3b implemented (mobs, not verified in game).** The reading was simpler than feared: a mob **already** draws its shells after its body, at the close of `OutlineMobShells.Scope`, always hidden by a silhouette of its own body (`renderMask`). So the adapter only changes whose silhouette that is:
- `Scope.close` → `deferToGroup()`: when a group is open, the mob is opaque (`opacity >= 0.999`), drawn live (not queued, not a replay) and there is no shader pack, it leaves its body (`OutlineMobMask.drawInto(parts)`, the faces of its cuboids, built once as `maskParts()`) and its shells (`draw()` with `unionMask` set) in the frame, after freezing a copy of its stack (the stack of the form moves on). `drawGroup` takes `unionMask` instead of its own silhouette when it is set.
- The mixed groups (a cubic or BOBJ base with a mob part and the reverse) share the one silhouette, since each body is a draw of the same mask.
- Not covered: translucent or queued mobs, shader packs (P5) and the contour that the Visual outline makes (`captureContours`, which keeps its own silhouette); a mob that does not meet the conditions draws as before and its body is not in the union of the others.
- In-game checks: a mob with a model body part (and the reverse) with an outline: only the outer rim; a mob alone unchanged; a mob with glow and glint; a translucent mob unchanged.

---

## 4f. P4 — flat forms and hulls

**P4a (read).**
- **Recorded hulls** (item, block, structure; `OutlineRecordedHulls`): the shells are drawn per form by `drawGroups` → `drawHandle`, and the hull already supports a silhouette mask (`maskOf`, the faces of the form kept on the GPU, `OutlineMobMask.Mesh`), used today only when the form is translucent or see-through. A sprite (a flat item) takes the flat way.
- **Flat quads** (billboard, extruded, framebuffer, video, label, text): the shells are a sheet behind the image plus walls (`OutlineFlatPass`, `OutlineFlatWalls`, `OutlineTextGeometry`), hidden only by the depth of the image; there is no silhouette mask in those passes, and the forms are almost always drawn from the sorted soft queue (`SoftFlatDraw.tryDefer`), after the group closed.

**P4b implemented for the hulls (not verified in game).** An opaque, not see-through hull of cubes, live, with no pack, in a group: `drawGroups` registers its body (`OutlineMobMask.drawInto(mesh, atlas, matrix)`, once per draw) and leaves each group of shells in the frame (`drawHandle` with the union mask in place of its own, on a copy of the stack). Anything else (sprites, see-through, translucent, packs) draws as before.

**Left, as limits.** The flat quads and the label / text shells: a union there needs (1) a flat silhouette of the image (alpha cut) drawn into the group mask, (2) the mask read by the flat shell program, and (3) the soft queue carrying the group, as P2c does for the cubic forms; three parts on eight renderers, so it is a phase of its own (**P4c**) if the author wants it. A flat form as a body part of a model base keeps its own contour and its image is not in the union.

**P4c implemented (billboard, extruded and framebuffer forms; not verified in game).** All three draw their shells through `OutlineFlatPass.draw` and the glint through `OutlineFlatPass.glint`, so the group path lives there:
- `draw` / `glint` of an **opaque form drawn live** (not a replay of a queue), no pack, a group open and layers present: the body is registered once per draw (`OutlineGroupShells.addBodyOnce(drawStack, ...)`: the image as two triangles, cut by its texels, `bodyPart` + `OutlineMobMask.drawInto`), and the shells and the glint are left for the end of the group (`withMask(union, ...)`, copies of the stack and of the quad and UV arrays). The glint is drawn after the shells and hidden by the same silhouette (`GlintModelPass.withBodyMask`).
- The program of the shells reads the silhouette where it emits: `OutlineGeometryPaint.groupMask(program)` around the three emit points (`OutlineFlatPass.draw`, the two of `OutlineMobWalls` that the flat walls and the sheets use), through `OutlineGroupShells.unionMask()`.
- Left: **label and text** (`OutlineTextGeometry` has its own grid and emit points), the sprites of the hulls, translucent or queued flat forms (the soft queue replays after the group closed and their body would have to be registered live), and packs (P5). Those keep their own contours and their bodies are not in the union.
- In-game checks: a billboard or an image form as a part of a model base with an outline: no contour line of the part inside the base; a framebuffer form with an outline and a body part in the scene; an extruded form; the flat form alone unchanged; the glint over the outline of a flat form.

---

## 4g. P6 — the Visual outline

**Cause (confirmed in the shaders).** The composite draws a contour wherever a pixel has a neighbor with a **different non-zero id** (`outline_composite.fsh`: `style.x == selfId` is skipped; `outline_horizontal.fsh` compares ids). Each outline entry of a group takes an id from its view (`addGroup`). Since Include body parts is on, a body part that the modifier of its owner reaches gets a table of its own, `ModelOutlineRenderer.begin` makes a **new group** for it with new entries and new ids, and the base and the part then have a contour between them where they touch.

**Change (not verified in game).**
- Domain: `OutlinePart.source` (the id of the modifier) for the Form-scope parts, kept by `OutlineTable.contribute(..., source)` and `OutlineModifier.contributeOutline`; the limb parts have none.
- Client: `ModelOutlineRenderer.begin`, for a nested form with entries of its own, looks in the group of its owner for the entry of the **same modifier** and takes its view and its id (`Group.entryOf`); the group does not count it again (`entry.id == 0` check). A part that has a modifier of its own has another source and keeps an entry of its own, so its contour stays (decision 2 of section 5).
- A new line in `OutlineCheck` covers the source.
- Not covered: the shells of an Outline (Geometry) that enter the silhouette of the Visual outline (`captureShells`) keep their own silhouette per form; a part whose modifier ids differ (a copy) keeps its own entry.
- In-game checks: an Outline (Visual) on a form with a body part and Include body parts on: one contour around both, none where they touch; the same with a part that has an Outline of its own; limb scope unchanged; a gradient or rainbow outline across both.

---

## 4h. P5 — shader packs (the plainest case)

**Reading.** Under a pack the shells go through the vanilla entity program of the pack (white texture, color on the vertices, `OutlineImmediateLayers.run`), and `OutlineLayerPaint.drawLayer` already hides them with the silhouette when the program was patched to read it (`PackBodyMask`, uniforms `bbsUseMask` / `bbsBodyMask`), so a union mask given to `drawColor` works the same as the own silhouette does for a translucent form. The shells of the group are drawn at the close of the frame, which is still inside the entity pass of the pack (the whole `FormRenderer.render` is), so they keep going through its gbuffers.

**Change (not verified in game, needs Iris and the packs of the author).** `ModelFormDrawPipeline.canGroupShells` no longer excludes a pack when the shells are the plainest: opaque, no glow, no luminous layer, no glint, no color effect (`plainUnderPack`). The body registered in the silhouette is drawn with the native programs (`forcingNativePrograms`), as the silhouette of a translucent body is, and bodies are registered under a pack too (also for forms that draw their shells the old way: they hide the shells of the others where they are).

**Left, as limits.**
- Under a pack: glow, luminous layers (bloom and the draw after the frame), glint, color effects and translucent forms keep their own contours per form; the translucent branch of `shellColor` does not read the union under a pack.
- Mobs, hulls and flat forms (`deferToGroup`, `joinsGroup`, the flat pass) stay out under a pack.
- A pack whose program was not patched to read the silhouette hides the shells by depth only, which is what remains of the contour inside a body.
- Checks with a pack: a form with an Outline (Geometry) and a body part, plain colors: no contour line of the base inside the part; the same with a luminous or glint outline (expected: as before); a pack that is not patched.

---

## 5. Decisions (signed off as proposed)

1. **Default.** The union is always on (it is what "one outline for the form" means). With Include body parts off nothing changes, because the parts have no outline.
2. **A body part with an outline of its own.** If a body part has its own Outline modifier (a different one), it forms its own group: its contour is kept, and the contour of the outer modifier hides only where the part's body covers it. *Proposed: yes.*
3. **Body parts that are not in the reach** of the modifier (excluded by limb scope or by layers) do not join the union, so their bodies do not hide the rim of the others. *Proposed: yes; a body that is not part of the group is just scenery.*
4. **Cost.** One extra mask render per form of the group per frame. P1 measures it; if it hurts, the mask is rendered once for the whole group (P2).

---

## 6. Risks

- Shader packs (Iris): the mask and the shells run in the pass the pack leaves open; every change is checked with and without a pack.
- A body part that is large or far from the base (a floating form): the union is by pixel, so it is right by construction; a part that only touches the rim at a distance gives a rim around both, as expected.
- Translucent bodies (opacity < 1): the existing rule (the silhouette leaves out translucent bodies) is kept; P1 must not make a translucent base hide the contour of its body part.

---

## 6. Refactor R — one group mask from a pre-pass (R0 read, no code)

**Why.** Sections 4b–4h make every family leave its shells for the end of the group (deferral, registered bodies, copies of stacks and poses, queues that enter the group again, adapters per family). That is what keeps glow, bloom, glint, translucency and packs out. The shells already take a silhouette mask (`UseMask`, `PackBodyMask`, `firstMask` / `shellMask`); only the **content** of the mask is wrong for a group (the own body, not all of them). If the union exists **before** any form of the group draws, every form can draw exactly as it does today and be given that mask. Safety tag of the current design: `outline-union-v1` (commit `92ccbdca`).

**R0 findings (read, not measured).**
- The editor already renders the same renderer chain a second time each frame for picking: `BaseFilmController` builds a `FormRenderingContext` with `.stencilMap(...)` and calls the renderers (`FormRenderer.render` → `render3D` → `renderBodyParts`) into a framebuffer of its own (`StencilFormFramebuffer`). So a second render of a subtree per frame has a precedent (`applyStates` / `undoStates`, `captureMatrices`, `updateStencilMap` run twice).
- Picking support by family (mentions of `stencilMap` / `picking`): Model, Mob, Billboard, Extruded, Framebuffer, Block, Item, Structure, Label, Particle handle it; **Video, VanillaParticle, Trail and Anchor have little or none** (no geometry of their own or not made for it).
- The picker programs (`picker_models.fsh`, `picker_billboard.fsh`) write the index in RGB with **alpha 1 and discard texels under alpha 0.1**: their output is already an alpha-cut silhouette, and `OutlineBodyMask` is an alpha mask, so the same texture can be read by the shells with a shader that reads alpha, or the picker can be given a flat variant.
- The picker programs are the mod's own, drawn into its own framebuffer: a shader pack does not touch them, so the silhouette would be the same with and without a pack (the point of the refactor for P5).
- Open questions, not answered by the reading: (1) which render state the picker programs expect in the world (matrices, viewport, fog) and what `StencilFormFramebuffer` sets; (2) the cost of one extra flat render of the subtree per group per frame; (3) bodies that are hidden or fade (the picker draws them at alpha 1 above 0.1: is that the silhouette wanted for a translucent body, or does the old rule — a translucent body hides nothing — stay?); (4) the families without picking support (video, label text?) and what a group without them should do (keep the old per-form contour); (5) whether trails and copies (`CopyFilmRenderer`) enter the pre-pass.

**Phases (proposed).**
- **R1 — Group mask provider.** At `FormRenderer.render` of a form with parts, render the subtree into a mask target of the group with a throwaway `StencilMap` (a flat variant of the picker output), once per frame, kept in a slot of `OutlineBodyMask`. Behind a setting, off by default. No change to any draw yet.
- **R2 — Use it for the cubic and BOBJ forms.** `bodySilhouette` and the places that pass `mask = 0` give the group mask when there is one; the deferral is not used when the setting is on. Verify in game with and without a pack, with glow, glint, translucency.
- **R3 — The other families**, one by one, only where they already take a mask (mobs, hulls, flat forms); the rest keep the old contour.
- **R4 — Remove the deferral** (`OutlineGroupShells.defer` / `addBody` / `within`, `deferGroupShells`, the adapters of 4e–4h) in a commit of its own once R2–R3 are verified. The parts of the plan that are independent (the common option, the framebuffer boundary, PG, P6) stay.

**What to decide before R1.** Whether the setting stays as a switch or the pre-pass replaces the deferral at once; what to do with the families that have no picking support.

**R0 measured (probe, removed).** With the picking pass run in the world into a mask of its own: 0.2–0.5 ms per pass (GPU-synchronized), no GL errors, no exceptions; the silhouette of a model form and of a model form with a billboard part was the right alpha-cut union (masks inspected). Not seen yet: items, structures, blocks and labels as parts, translucent bodies, packs.

**R1 implemented (not verified in game).**
- Setting `outline_group_mask` (`BBSSettings.outlineGroupMask`, Modifiers section, **off by default**, 22 languages).
- `FormRenderer.render`: when the setting is on and the form is the owner of a group (has parts, not picking, not a shadow pass, no frame open), it prepares a draw of its own tree with `context.maskCopy()` and a throwaway `StencilMap` and gives it to the frame as `preBody`.
- `OutlineGroupShells.open(enabled, owner, preBody)` keeps it; `OutlineGroupShells.premask()` renders it once into a slot of `OutlineBodyMask` held by the frame (and again if the slot was taken by another group) and returns the texture. It is called once when the group opens, so a problem shows up at once; **nothing reads it yet** (R2).
- The probe (`OutlineProbe`) is removed.
- In-game check for R1: with the setting on, nothing changes on screen and nothing is logged as an error; the form drawn twice per frame costs about half a millisecond.

**R2 implemented (not verified in game; needs the setting `outline_group_mask` on).** For the cubic and BOBJ forms of a group that has the silhouette of the whole (`OutlineGroupShells.usesPremask()`):
- They draw exactly as a form alone does (shells before the body, depth after it, glow, glint, color effects, translucent branches); `canGroupShells` is false (nothing is deferred) and their bodies are not registered.
- Every place that took the silhouette of the own body takes the premask instead: `bodySilhouette` (shell effects, the first draw of the color effects, the glint branches), the translucent branch of `shellColor` (now also for an opaque form, and with a pack, where the program reads it through `PackBodyMask`), and the depth of the shells (`drawDepth` with the premask, so it is written outside the silhouette only; not with a pack, as for the invisible body).
- The rest (mobs, hulls, flat forms; R3) keep their adapters, but the silhouette they are hidden by is the premask too: `Frame.flush` and `Frame.mask()` give it when the group has one, so the whole group is cut by the same silhouette while R3 is not done.
- With the setting off nothing changed.
- Known simplification: the silhouette is the whole tree drawn by the picking pass, so a form of the tree that has no outline also hides the shells of the others where it covers them (before, only the forms with shells registered).
- In-game checks (setting on): a player with a billboard on the head and an Outline (Geometry): the contour of the whole, no gap between the body and its outline, the head keeps its outline; the same with glow, glint, a color effect, a translucent base; a pack with plain colors; a mob or an item as the part; a single form unchanged.

**R3 implemented (not verified in game; setting `outline_group_mask` on).** The other families no longer defer anything when the group has the silhouette of the whole, and draw live as they do alone, hidden by it:
- **Mobs:** `OutlineMobShells.Scope.deferToGroup` returns false; `drawGroup` takes `premask()` where it built the own silhouette (`renderMask`).
- **Hulls (item, block, structure):** `joinsGroup` is false and no body is registered; `drawHandle` takes `premask()` as its mask (also for an opaque hull, which had none).
- **Flat forms (billboard, extruded, framebuffer):** `joinsGroup` is false; the three emit points already read `OutlineGroupShells.unionMask()`, which now gives the premask for a live draw (`OutlineGeometryPaint.groupMask`); the glint is drawn where it is, inside `GlintModelPass.withBodyMask(premask)`.
- `OutlineGroupShells.unionMask()` gives the premask when the group has one.
- Still not covered: label and text (own emit points, as before), translucent or queued forms of these families, and what a pack does to the shells of mobs, hulls and flat forms.
- With the setting off nothing changed. **R4 (remove the deferral: `OutlineGroupShells.defer` / `addBody` / `within`, `deferGroupShells`, `groupBody`, `deferToGroup`, `joinsGroup`, `bodyPart`) waits for the in-game verification of R2 and R3.**

**R4 done (not verified in game; the safety tag `outline-union-v1` has the design of sections 4b–4h).** The pre-pass is now the only way a group is cut:
- **Removed:** the deferral and its registrations (`OutlineGroupShells.defer` / `addBody` / `addBodyOnce` / `withMask` / `unionMask`, the bodies and shells lists, `flush`), `canGroupShells`, `plainUnderPack`, `deferGroupShells`, `groupBody`, `groupLater` and the `grouped` flag of `meshDrawBody`; `deferToGroup` of the mobs; `joinsGroup` and the registered body of the hulls; `joinsGroup`, `bodyPart`, `drawNow` and the deferred glint of the flat pass; the two `drawInto` of `OutlineMobMask`; the setting `outline_group_mask` and its 22 strings (the pre-pass is always made for a group).
- **Kept:** `OutlineGroupShells` as the frame of a group (`open`, `isolate`, `current`, `within`, `anchorFor`, `premask`, `usesPremask`); the slots of `OutlineBodyMask`; the places that now take `premask()` (`bodySilhouette`, the translucent branch of `shellColor`, the depth of the shells, mobs, hulls, the emit points of the flat shells, the glint of a flat form); the common option, the framebuffer boundary, PG, P6.
- A form alone (no frame) has no premask and draws as it always did.
- Still not covered: label and text, and what a pack does to mobs, hulls and flat forms.
- If a case fails in game that the old design handled, the tag is the way back to look at it; nothing else needs to be reverted.

**Fix after R4: the pre-pass is lazy, and the mask pass runs as an offscreen draw (framebuffer forms red under a shader pack; verified in game on NeoForge with Sinytra Connector).**
- **Symptom.** A framebuffer form (alone, or as a body part of a model form) drew in flat red, with no shadows, in the shape of its picture, as soon as a shader pack was on. With an Outline (Geometry) on the base form its own outline also showed inside the form, which the silhouette of the group should have cut away. Found by bisecting between beta-9 and HEAD: the first bad commit is `c7b675a64` (R4); `91a24255d` (R3) is good.
- **Cause 1, the pre-pass was always on.** R4 removed the setting `outline_group_mask` (default off) and `FormRenderer` took `premask()` as soon as a group opened, so every form with body parts drew its whole tree once more with the picking pass on every frame, outline or not. The eager call is gone: the pre-pass is made only when a draw reads `premask()` (shells, hulls, flat shells, the glint of a flat form, mobs), as it was built to be.
- **Cause 2, a lazy mask is made in the middle of a draw.** When a shell asks for the mask, the tree is drawn into it while the body is half drawn. `OutlineBodyMask.render` now puts back what those draws leave: the shader textures (12 units), the shader color, the lightmap and the overlay (a model form leaves them off). Without it the base form came out black in places, with and without a pack.
- **Cause 3, the mask pass was not an offscreen draw (the red itself).** Under a pack, `BBSRendering.renderOffscreen` turns the "main bound" of Iris off while a framebuffer form is filled and on again when it is done. From then on the rest of the mask pass was drawn with the pack active, and the picture of a framebuffer form in picking (a program of the game, `position_tex_color`) was taken by the pack, which binds its own framebuffer: the picking colours (red, one per part) landed on the screen and not in the mask, so the mask lacked the form and its outline was not cut. The body of the mask is now run with `BBSRendering.renderOffscreen(body)`, so the pack does not take the draws of the mask at all.
- **If it comes back,** look first at what binds a framebuffer in the middle of the mask pass (an Iris program applied, `setIsMainBound(true)`), then at what the pass leaves unrestored (`OutlineBodyMask.render`), and last at whether something asks for `premask()` that does not need it. The signs are: flat red or index colours with no shadows only with a pack, only when the base form has an Outline (Geometry), and a hole in the silhouette where the framebuffer form is.
- **Related fixes of the same investigation:** `BBSRendering.renderOffscreen` sets `renderingWorld` to false while a framebuffer is filled, as 2.2 does (a draw is no longer replayed later in the main framebuffer with the matrices of the buffer: the picture showed upside down from the screen centre); the picture of a framebuffer form with No shading keeps the depth test in the post-composite queue (it showed through walls); the picking pass of the stencil sets its own depth state (not verified in game).
- **The outline of a framebuffer form is cut by the silhouette of its group (verified in game, with and without a pack).** `FramebufferFormRenderer.renderBodyParts` wrapped the whole of `renderFramebuffer` in `OutlineGroupShells.isolate()`, a frame with no pre-body, so `premask()` was 0 for the quad too and its outline showed inside the base form. `isolate()` now wraps only the fill (the forms drawn into the buffer, whose silhouette is not on the screen of the form that holds them); the quad belongs to the group of the base form.
- **Shells of a group under a pack that was not patched.** A pack program does not read the silhouette (`UseMask` absent, `PackBodyMask.supports` false), so the shell was hidden by the depth only and a form with no scene depth of its own (the picture of a framebuffer form with No shading, drawn after the pack) showed its outline inside. `OutlineGroupShells.packReadsMask()` is true when there is no silhouette or the pack was patched to read it; the places that choose the program of the pack for a shell (`OutlineAfterComposite.usesPackProgram`, `OutlineFlatPass`, `OutlineRecordedHullEffects`, `OutlineGeometryRenderer`) take it into account, so with an unpatched pack the shells of a group use the program of the outline, which cuts. The outline of a grouped form then has no light of the pack, as before R4 (`plainUnderPack`).
- **Brightness of the picture of a framebuffer form with No shading, turned by the cursor (verified in game, with a pack).** After the pack the quad is drawn with the program `model` of BBS, which turns the normal with `NormalMat` and reads `Unlit`; only `ModelVAORenderer` set them, so the quad took those of the last model drawn (a preview of the UI turned by `mouseX`). `TexturedQuadPass` sets `NormalMat` to the identity (the normal of the vertex is turned by the stack already, as every other draw of a mesh with that program does) and `Unlit` to 0. If it shows again for another flat form, look for a draw with the program `model` that does not set them.
- **Limits of the pre-pass.** The pass is made only when a draw reads `premask()`, and only the shells read it (nothing in the hover of the film editor does: that silhouette is made by the picking pass of the editor and `ModelOutlineRenderer`). `FormRenderer` builds `preBody` only when the modifiers are on and the program of the outline exists, since without them no draw can read it. **Still open:** building `preBody` (`maskCopy()` and a `StencilMap`) on every frame for a form with body parts, which has to capture the stack when the group opens and so cannot be lazy; knowing without a walk of the tree whether it has an Outline (Geometry) (the modifiers can come from the form, from its parents or from the context of a film).

**Fix after R4: the mob in the silhouette under a shader pack.** A probe of the silhouette (removed) showed that with a pack the picking draw of a mob did not reach the mask (coverage 0.73 % against 2.09 % without a pack; only the model part was there), so the contours of the mob were not cut and its inner faces showed. Now `FormRenderingContext.maskPass` (set by `maskCopy()`) makes `MobFormRenderer.render3D` open `OutlineMobShells.beginMask`, which only collects the cuboids the mob draws and, when closed, draws their faces flat into the mask (`OutlineMobMask.drawInto`, the silhouette a mob alone is cut by). With it the coverage under a pack is 2.63 % and the mask shows the mob and its part. Other families under a pack have not been measured.

**Gradient anchor for the other owners (cause 2 of the later list; not verified in game).** The anchor of 4c was set only by `ModelFormDrawPipeline`, so a mob, a billboard, a hull or a flat form as the **owner** left no box and no matrix, and the parts with an inherited gradient started it again at their own feet; and those families as **parts** never took the anchor. Now each of them calls `OutlineGroupShells.anchorFor` with the box it measures its gradient in and the matrix of its form, and draws inside `OutlineGradientAnchor.with`:
- **Mobs:** at the close of `OutlineMobShells.Scope` (the box of the cuboids is known then, and the owner closes before its parts draw), the anchor is kept in the scope and given to `drawGroup`, so the queued and faint draws have it too.
- **Flat forms (billboard, extruded, framebuffer):** `OutlineFlatPass.draw`, with `gradientBounds(quadXY, 0)` and the matrix of the stack.
- **Hulls (item, block, structure):** `OutlineRecordedHulls.drawHandle`, with the box of the form and the matrix of the stack.
- The rows are made by `OutlineGradientPaint.row` in all of them, which already reads the anchor for a gradient that is inherited.
- Not covered: label and text, the sprites of the hulls, and a queued or translucent draw of a flat form (the frame is closed by then, so it keeps its own gradient).
- In-game checks: a mob with a model part, a billboard part and an item part, and each the other way round, with a gradient outline (and with translation, rotation and cycles): the colors run on from the owner to the part at any place of the part; a part with an outline of its own keeps its gradient.

**Flat shells under a shader pack (cause 3, first part; not verified in game).** `OutlineGeometryPaint.groupMask`, which the three emit points of the flat shells call, only knew the own program of the outline (`UseMask`); the program of a pack has no such uniform, so the ring of a flat form was not cut by the silhouette of its group and showed over the body it overlaps (a billboard on a player's head). It now also gives the mask to a pack program that was patched to read it (`PackBodyMask`, as the shells of the mobs and the hulls do); where the program was not patched the ring is hidden by the depth only. Open: whether the patch reaches the program the flat shells use in the packs of the author.

**Flat forms in the silhouette under a shader pack (cause 3, second part; silhouette measured, picture not verified).** A probe of the silhouette (removed) showed that with a pack the picking draw of a billboard did not reach the mask either (model owner with a billboard part: only the player was in it). `OutlineFlatPass.drawIntoMask` now draws the image of a flat form, flat and cut by its texels, into the mask being made; `BillboardFormRenderer` and `FramebufferFormRenderer` call it when `picking && OutlineBodyMask.drawing()`. With it the silhouette under a pack has the billboard (coverage 3.55 % against 3.57 % without a pack; the mask shows the extra block at the head) and the emit points of the flat shells see a mask and a program that reads it (`PackBodyMask`). The extruded forms do not do it yet, and the mask of a group with a mob owner was 0 once in that run (a mob out of the view).

**Hole along the hidden contour under a pack (fix; not verified in game).** With the silhouette in place the colors of a hidden contour were discarded, but the cubic forms write the **depth** of their shells in a pass of their own after the body (`shellDepth`), and that pass was given the silhouette only without a pack. The depth of the hidden ring of the base then rejected what was drawn after it (the image of a billboard part behind the head), which left a band of sky along the edge of the head. The depth pass now takes the silhouette with a pack too (`OutlineGroupShells.premask()` in every case; the pack program reads it through `PackBodyMask` in `OutlineLayerPaint`). The other families write the depth in their color pass, which discards what is hidden, so they do not have it.

**Verified in game by the author:** the mob with a model part under a pack (inner faces of the outline gone), the billboard on a model form under a pack (the contour cut by the silhouette) and the band of sky along the hidden contour (depth pass). The temporary probes were removed. The table of what depends on patches of shader packs (`shader-pack-patches.md`) has the rows of what the pack changes in the silhouette of a group.

**Flat shells with "Walls in flat parts" off (fixes; not verified in game).** With the option off the flat shells use the old path (a sheet from the silhouette field of the image, `OutlineFlatPass#prepare`), which was never exercised on body parts. Two causes were found by reading and by a GL-state diagnostic (removed; it showed no state leak, `silhouette=made` for both forms):
- **The extruded form vanished without a shader pack.** `prepare` binds the silhouette of the image as the first texture, a hollow one (transparent inside the image), and `OutlineImmediateLayers#run` put the first texture back only with a pack (`if (pack)`), so without one the body drawn next used it as its texture. It is now always put back.
- **The item (a sprite of the atlas) lost its contour.** The field of the silhouette is made for the **whole image** at about 256 pixels, so a sprite of 16 texels in an atlas of 1024 got a field of about 4 pixels, finer than the width of the outline. `OutlineRecordedHulls#drawFlat` now cuts the sprite into an image of its own (`OutlineAnimatedSprites#ofAny`, the union image that was made only for animated sprites, now also for a static one), so the field is made at the size of the sprite.
- Items also take the gradient anchor now (`drawFlat` fixes it with the rectangle of the sprite), and labels do (`LabelFormRenderer`, with the box of the text).

**Item sprites with "Walls in flat parts" off, second try (not verified in game).** The author reported the item still had no flat contour after the sprite-sized image. A note in the three paths showed the item takes `OutlineRecordedHulls#drawFlat` and the old path (`flat.prepare silhouette=made`, `16x16`, `walls=false`), i.e. the field was made at the right size and the ring was still not seen (the same numbers as the extruded form, which works), so the old path was left for the sprites: `OutlineFlatWalls#withSheetsOnly` makes the layers of a sprite come from the exact shape of the image (the path that works with the option on) whatever the option says, and `OutlineFlatWalls#draw` draws the side walls only when the option is on. A sprite with the option off has then the flat sheet, centered in the plane, with no walls. The temporary notes were removed.

**Item sprites: the image of a static sprite was empty (fix; the notes showed it, not yet seen in the picture).** The sprite image made for the flat shells (`OutlineAnimatedSprites#ofAny`) read `SpriteContents.image`, which is not kept once the sprite is uploaded: for a static sprite it came out transparent (`opaque=0`), the exact shape had `rects=0`, and the contour of the item vanished with the option on **and** off (the second try, `withSheetsOnly`, made no difference to that). `makeFromAtlas` now cuts a static sprite out of the atlas texture on the GPU (`opaque=37` for the stick, `rects=192`), cached per sprite; the animated ones keep the union of their frames. The two notes (`hull.drawFlat`, `flatWalls.draw`) and `OutlineDiag` were removed.

**Items, blocks and structures in the silhouette under a pack (not verified in game).** The author saw, with a shader pack, a contour where other body parts are behind (the ring of a sword over a block and a chest) and the contour of a part over another part: the same defect as the mob and the billboard, since the picking draw of those forms does not reach the mask with a pack, the bodies of the block, the chest and the item were not in the silhouette and nothing hid the rings over them. Now, when the silhouette is being made (`OutlineBodyMask.drawing()`), the picking branch of each renderer contributes its own body: `OutlineRecordedHulls#drawIntoMask` draws the faces of a recorded hull (or the image of a sprite, cut out of the atlas) flat through `OutlineItemHulls#drawIntoMask`, `OutlineBlockHulls#drawIntoMask` and `OutlineStructureHull#drawIntoMask`; an item or a block that draws cuboids (a chest, a bed) collects them with `OutlineMobShells#beginMask`, as the mob does. Not covered: the blocks that a structure draws with a block entity renderer, labels and the extruded forms (their silhouette under a pack was not made yet).

**Labels and the block entities of a structure in the silhouette under a pack (not verified in game).** The contour of a block still covered a label with a pack: the picking draw of a label does not reach the mask either. `LabelFormRenderer` now draws the exact silhouette of its text, flat, when the mask is being made (`OutlineTextGeometry#drawIntoMask`: the rectangles of the grid of the text, moved by the matrix of the text, drawn with the faces of the mobs). The block entities of a structure (chests, signs) collect their cuboids with `OutlineMobShells#beginMask` in the mask pass (`StructureFormRenderer`), as the item and block forms do. The author saw that the extruded forms already contribute their silhouette with a pack, so they were left as they are.

**The glint over a hidden contour (fix; not verified in game).** The author saw the glint over the contour of an item in front of a structure and of a label in front of a block, as body parts. By reading, the glint of the cubic and BOBJ forms, of the mobs, of the cuboids (a chest), of the recorded hulls (the faces of a block, an item or a structure) and of the flat forms (billboard, extruded, framebuffer) was already hidden by the silhouette of the group (`GlintModelPass#withBodyMask`); three paths were not: the glint over the **sprite of an item** (`OutlineRecordedHulls#drawFlat`), over the **outline of a label** (`LabelFormRenderer#drawOutlineGroup`), and the glint of a hull that a pack without a patched glint program draws **after the frame** (`deferGlint`, which made the silhouette of the hull alone). The first two now call it inside `withBodyMask(OutlineGroupShells.premask())`, and the deferred one keeps the frame of its group and asks it for the silhouette when it runs (the one of the hull alone if the form has no group). A form alone has no group: its silhouette is 0 and nothing changes. Known limit: under a pack whose `glint` program is not patched to read the silhouette (see `shader-pack-patches.md`), the glint of the families that draw it in the pass of the pack is not hidden.

**Fix: gradient anchor of translucent parts.** A translucent form is drawn from a soft queue after the frame of its group closed, so `OutlineGroupShells#anchorFor` found no open frame and the position-based gradient restarted on the part. `FormRenderer#render` now notes the frame each form is drawn in (`OutlineGroupShells#note`, a weak map) and `anchorFor` falls back to it when no frame is open or entered. Limit: the owner must register its box and matrix live; if the owner itself is a queued flat, hull or label form it may register after its parts replay.

**Fix: interior outline in soft (translucent) forms.** Only some queued draws re-entered their group (the model mesh draw and the deferred hull glint); the rest of the queues (flat, mob, item, block, label, model bones and stamps) replayed with no frame, so they used the silhouette of their own body and the interior contour came back. `SoftDrawQueue#submit` now wraps every draw with `OutlineGroupShells#bind`, which captures the frame open at submit time and replays under `within`, so every family that asks for `premask()` or the anchor gets the group ones when it replays.

**Fix (hypothesis, to verify in game): silhouette thinned by low opacity.** The model body is drawn into the group silhouette with the colour of the form, so an opacity under the alpha test of the draw (about 0.1) left the body out of the mask and the outlines of its block and label parts were no longer cut by it. `ModelFormWorldDraw` now draws the body opaque, with no Color Alpha plan, when `context.maskPass` is set.

**Fix (to verify in game): sorting of soft labels.** A translucent label was queued with the distance of its origin, which is not where the text is (it is anchored), while models are sorted by their limbs and billboards by the point of their face. `LabelFormRenderer#faceDistanceSq` now gives the key of the text rectangle (the point the look ray reaches, pulled 0.05 toward the camera, as the billboard does) to the three soft deferrals of the label.

**Fix (to verify in game): soft label among the limbs of its model.** The probe of the soft queue showed the label sorted after every limb (its distance is under the distances of their centers) while the limbs write no depth, so it was painted over limbs whose front face stands before it. `SoftOwnerStamp` keeps, for the model a form is a body part of, the distance of each limb and the one of its nearest surface (center minus half the diagonal of its box); `LabelFormRenderer#faceDistanceSq` is then raised to just beyond the farthest limb that reaches nearer than the label, so those limbs blend over it. Limit: limbs split in pieces count by their centers only; a label that is behind some limbs and in front of others is placed by the farthest of the first.

**Fix (to verify in game): invisible bodies write no depth.** With a Color Alpha of 0 a form is not queued, and the billboard, framebuffer, extruded, block and item bodies were drawn live anyway: their invisible fragments wrote depth and cut the entities and forms behind. `SoftFlatDraw#hiddenBody` (no opacity, not a preview or picking) now leaves out the body and glint draw of those families (the model and the mob already did); the outline and the cuboids of a built-in model still draw. The temporary probe of the soft queue was removed.

**Phase: more silhouette slots (performance).** `OutlineBodyMask.SLOTS` goes from 4 to 8, so up to 7 groups of a frame keep their silhouette instead of 3 (a group that finds its slot taken still draws its mask again, as before). A slot makes its texture only when used. `OutlineGroupShells#beginFrame`, called from `SoftFlushScheduler#onWorldRenderBegin`, and every frame opened outside the world (a preview) restart the slot counter, so a scene with few groups never makes the textures of the others (about 8 MB each at 1080p). Not measured in game.

**Fix (bug 2 certain, bug 1 to verify in game): glint over the flat outline of an item.** `OutlineFlatWalls#glint` drew the walls whatever the option "Walls in flat parts" said, and an item sprite is made from the exact shape even with the option off (`withSheetsOnly`), so its walls kept a glint with no outline under them; they are now made only with `style.walls()`. The sheet of the glint chose its layer by where the plane looks; it now makes both layers, wound as the ones of the color, and draws them with the culling on, so the layer the color shows is the one that gets the glint.

**Luminous paints and glows with a mask or limbs on the shells of a group (fix, 2026-11-23; not verified in game).** The redraws of the color effects over the outline (`Redraw.PAINT`: the `added` draw, `shellOnly` and `shellOnlyDraw` of `ModelFormDrawPipeline`) were the only draws of the shells that did not take the silhouette of the body (the whole group for a body part): a glow with a mask or limbs, or a luminous paint, showed on the faces of the outline that stay hidden. They now go through `withBodyMask` and pass the same mask as the color and the whole-form glow of the outline (the silhouette of the color of the outline, else the one of the first draw).
