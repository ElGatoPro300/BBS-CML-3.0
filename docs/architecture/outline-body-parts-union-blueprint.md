# Outlines across body parts — one contour for the whole

> **Status:** **Plan, not signed off.** No code yet. One phase per request; mark each ✅ when it lands.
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
| **P0 — Read and measure** | No behaviour change. Trace, for a base form with one body part and an Outline (Geometry) with Include body parts on: the order of draws (base body, base shells, part body, part shells), what each mask holds, and which fragments produce the interior lines. Same trace for the Outline (Visual) with and without a geometry outline on the same form. Confirm or correct H1 and H2, and list which forms families are affected (cubic, mob, BOBJ, flat). Output: findings added to this document and the exact call sites to change. | H1 / H2 settled in writing; no code |
| **P1 — Group silhouette (cubic models)** | A small object owned by the outline renderer for one frame: the union mask of the bodies of the forms that share a modifier group (domain-free, client only). The body mask of a form is merged into it as the form draws; the geometry shells of every form of the group read the union instead of their own mask. Cubic models only; the group is the owner plus the body parts the modifier reaches (`LimbReach` / the `includeBodyParts` option). | The captured player with a player on its head shows only the outer rim in game; a single form is unchanged |
| **P2 — Draw order of the group** | If P1 shows that a shell can still be drawn before the mask of a later body part exists, make the order explicit: bodies of the group first into the mask, then the shells (still before the visible body for shader packs). Keeps the OG4 order between nested layers. | No interior line depends on the order of the parts (swap the order of two body parts and compare) |
| **P3 — Visual outline** | Apply the same union to the Visual outline wherever P0 found a seam (probably the shells that enter its silhouette, `captureShells`). Nothing is done here if P0 shows the Visual outline already unions. | A Visual outline over a form with body parts has no interior line |
| **P4 — Other families** | Mob, BOBJ, flat forms, item / block / structure hulls: same union, one family at a time, each with its own check. | Per family: the rim only |
| **P5 — Checks and closure** | Java check for the union rule (pure part: which forms belong to a group, the merge of masks as data); the existing outline checks stay green; the options that disable it (Include body parts off must give the old per-form contours); notes in `outline-geometry-modifier-blueprint.md` and the README index; in-game checklist. | Checks pass; in-game list written |

---

## 5. Decisions to sign off before P1

1. **Default.** The union is always on (it is what "one outline for the form" means). With Include body parts off nothing changes, because the parts have no outline.
2. **A body part with an outline of its own.** If a body part has its own Outline modifier (a different one), it forms its own group: its contour is kept, and the contour of the outer modifier hides only where the part's body covers it. *Proposed: yes.*
3. **Body parts that are not in the reach** of the modifier (excluded by limb scope or by layers) do not join the union, so their bodies do not hide the rim of the others. *Proposed: yes; a body that is not part of the group is just scenery.*
4. **Cost.** One extra mask render per form of the group per frame. P1 measures it; if it hurts, the mask is rendered once for the whole group (P2).

---

## 6. Risks

- Shader packs (Iris): the mask and the shells run in the pass the pack leaves open; every change is checked with and without a pack.
- A body part that is large or far from the base (a floating form): the union is by pixel, so it is right by construction; a part that only touches the rim at a distance gives a rim around both, as expected.
- Translucent bodies (opacity < 1): the existing rule (the silhouette leaves out translucent bodies) is kept; P1 must not make a translucent base hide the contour of its body part.
