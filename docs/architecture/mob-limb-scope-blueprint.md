# Limb scope for mob forms

Master added poses for the bones of mob forms. This plan gives the modifiers that have a Limb scope (colour, glint, outline, Step, Shake, Trail) the same scope on a `MobForm`:
the user picks bones of the mob and the modifier acts on those bones only.

## Decisions (signed off)

* **Each bone is its own target**, as in the `ModelForm` tree: picking an arm does not pick its hand. The tree only lists the children under their parent.
* **Layers follow their bone:** wool, armor and saddle (which are separate models) are drawn or left out with the bone of the same name.
* **Translucent mobs are included from the first phase.** The filter sits before the cuboids are recorded for sorting (`MobQuadSorter`, `MobCapture`), so a sorted mob only queues what the filter lets through.
* Order: M1 tree and filter, M2 colour and mask, M3 glint and outline, M4 Step and Shake, M5 Trail. One phase per request.

## Phases

* ✅ **M1 — Tree of bones and filter of parts.**
  * The bone ids of a mob are `limb/<name>`, with the names of `MobSkeleton` (a nested part is `parent.child`). `ModifierLimbTreeFiller` lists them as a tree
    (`mobBonesOf`, `emitMobBones`) and counts them as resolved (`collectResolved`), so none is shown as lost; `FormCapabilitiesBuilder` gives a mob form a bone rig,
    so the "no limbs" notice does not show for it.
  * `MobLimbFilter` (`only` / `except` / `during`) restricts a draw of the mob to some bones. `ModelPartMixin` skips the cuboids of a part the filter does not reach
    and still draws its children. `MobPoseRenderContext#boneOf` gives the bone of a part: its own name, or for a part of a layer the bone of the same name
    (`MobSkeleton#nameOf`); a part that is no bone is `null` (left out by `only`, kept by `except`).
  * **Not run in game and no modifier uses the filter yet:** M1 can be checked in the tree only (pick a mob form, Limb scope, the bones are listed and can be ticked); the filter
    is exercised in M2.
  * **Known gaps:** items held or worn as items (hand, head) are drawn by item renderers, not by `ModelPart`, so the filter does not reach them; they follow the whole mob for now.
    The hidden-bones eye of the tree does nothing for mobs.
* ⬜ **M2 — Colour and Mask.** `ColorLimbDraw` passes per bone drawn with `MobLimbFilter`.
* ⬜ **M3 — Glint and Outline.**
* ⬜ **M4 — Step and Shake.**
* ⬜ **M5 — Trail.**
