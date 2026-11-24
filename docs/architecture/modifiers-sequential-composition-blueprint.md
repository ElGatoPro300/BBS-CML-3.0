# Modifiers — Sequential composition blueprint (Blender-style stack)

> **Status:** Sign-off recorded; **4l-a/b/c/d** landed (StructuralWalk).  
> **Trigger:** Post-4k observation that reordering two same-type Shakes (default
> Form + translate XYZ) did not change the pose under world-space `+=`.  
> **Product intent (confirmed):** stack order must matter even for same-type
> DATA modifiers, Blender-style — each step sees the result of steps below.  
> **Rejected approach:** types introspecting previous/next modifier types in the
> stack (couples types; not how Blender’s stack works).

**Related**

- Product: [bbs-3.0-modifiers-and-variables.md](bbs-3.0-modifiers-and-variables.md)
  (§ overlay + stacking — transform compose vs numeric `deltaBuffer`).
- Core skeleton: [modifiers-core-blueprint.md](modifiers-core-blueprint.md)
- Plan row: **4l** in [../plans/modifiers-implementation-phases.md](../plans/modifiers-implementation-phases.md)

---



## 1. Problem statement


| Today                                                                                                                                                                                       | Desired                                                                                                      |
| ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------ |
| `ModifierTransformShakeApply` adds `dx/dy/dz` onto translate (and euler-add / scale-add for other mask bits)                                                                                | Each enabled modifier in stack order **composes** onto the running transform/pose                            |
| Reordering two translate-only Shakes is a no-op visually                                                                                                                                    | Reordering changes the result whenever composition is non-commutative; UI order matches evaluation semantics |
| Form-scope and Limb-scope are applied in **separate** renderer entry points (`applyToFormTransform` vs `applyToPose`), so interleaved Form/Limb order in one stack is not a single pipeline | (Decision) either keep split pipes with documented limits, or unify a single bottom→top walk                 |


Asymmetric ownership (4i: form stack then context stack) stays; this blueprint
is about **composition inside** a walk, not about promote/demote or keyframes.

---



## 2. Design principle (Blender analogy)

Blender does **not** make each modifier query sibling types. It runs a
**sequential pipeline**: output of modifier *i* is input of modifier *i+1*.

BBS equivalent:

1. Start from a **base** transform/pose copy (already includes timeline pose, etc.).
2. Walk the resolved stack **top → bottom** (index 0, the top row, first).
3. Each DATA modifier samples its params (keys / defaults) and **writes into the
  running state** via a shared compose API — not a blind global `+=` that
   ignores prior deltas’ frames.
4. Types do **not** look up neighbors; they only see `ModifierEvalState` /
  running `Transform` / `Pose`.

---



## 3. Proposed composition model (v1)



### 3.1 Running state

Introduce a small domain helper (name TBD; suggestion:
`ModifierTransformCompose`) used only from adapter playback today:

```text
Input:  base Transform (or PoseTransform) copy
Walk:   for each applicable modifier in stack order:
          sample → delta (translate / rotate / scale / pivot bits from mask)
          compose(running, delta)   // sequential
Output: mutated running transform
```

**Compose rule (recommended default for Shake / transform DATA):**

1. Build a `Transform delta` from the sampled offsets and component mask
  (unset channels = identity contribution).
2. Apply delta in the **local frame of** `running`:
  - Rotate `delta.translate` (and pivot offsets if masked) by
   `running.createRotation()` before adding to `running.translate`.
  - Compose rotation via existing `Transform.addRotation` (quaternion path
  when needed — **non-commutative**).
  - Scale: prefer **multiply** onto `running.scale` for masked axes (matches
  `Transform.add`), not `+=` of shake noise onto scale (today’s `+=` is
  awkward and still order-weak).

Pure translate + **identity** running rotation still **commute as compose math**
(`T(a)+T(b)=T(b)+T(a)`). That was never “broken” and must not be faked inside
`composeLocal`. > **Update (limb form-tree selector blueprint, Ph0):** the stack-index
> (golden-angle) procedural phase was removed. Translate-only Shakes now
> commute, so reordering them does not change the result; identical Shakes add
> up and users desync them with the explicit Phase. Rotate/scale compose remains
> the non-commutative path for true TRS chaining, so order still matters there.

### 3.2 Stack walks (4i unchanged unless decided otherwise)

Keep evaluate-from-source ownership:

```text
1) form.modifiers          (top → bottom)
2) contextModifiers        (top → bottom), skipping instanceIds already in form
```

Sequential compose applies **within** each walk. Cross-stack order is
**form then context** by default; a context modifier can be anchored between
form modifiers (see [modifiers-order-anchors-blueprint.md](modifiers-order-anchors-blueprint.md)).

### 3.3 Form vs Limb scopes

**Option A — Keep split pipes (smaller change)**  

- Form-scoped: sequential compose in `applyToFormTransform`.  
- Limb-scoped: sequential compose per bone / body-part path in `applyToPose` /
`applyToBodyPartTransform`.  
- Interleaving Form and Limb in one stack still does **not** mean Form step
then Limb step in one global sequence (renderer order stays
form-transform vs pose). Document as known limit until a unified pass.

**Option B — Unified ordered pass (larger)**  

- Single walk of the concat-relevant modifiers; each item dispatches to form
root or limb target but **compose order follows stack index across scopes**.  
- Requires one orchestrator called from both FormRenderer and ModelFormRenderer (or a pre-pass that stamps results). More churn; better Blender fidelity for mixed stacks.

**Sign-off: Option B** as **StructuralWalk** (4l-d ✅): one ordered
form-then-context pass dispatches by `ModifierScope` to non-null targets
(`ModifierPosePlayback.applyOrdered`). Form root and limb/body-part matrices
remain independent — interleaved Form×Limb Shake order does not change the
`FormT * BoneT` product. Value is one walk for future Array/RENDER pre-pass.
Facades `applyToPose` / `applyToFormTransform` / `applyToBodyPartTransform`
kept for renderers; addons implement `IModifierType` (FORM | LIMB only;
legacy `body_part` → LIMB).

### 3.4 What we explicitly do **not** do

- No `modifier.getPreviousType()` / stack neighbor APIs on types.
- No sorting modifiers by type id.
- No change to `instanceId`, keyframe paths, promote/demote, or clearTree/applyTree.

---



## 4. Affected classes and roles


| Class                                            | Role                                                                                         |
| ------------------------------------------------ | -------------------------------------------------------------------------------------------- |
| `ModifierTransformCompose` (domain)              | Pure compose; after quat mul, sync Euler for Cubic `Model.applyPose`                         |
| `ModifierTransformShakeApply`                    | Either thin wrapper over compose, or replaced by compose+sample call sites                   |
| `ModifierPosePlayback`                           | StructuralWalk `applyOrdered` + `applyTo*` facades; sample Shake; compose                     |
| `ModifierEvaluator` / `ModifierContext`          | Doc + future: align “deltaBuffer” language with sequential state; no full Math rewrite in 4l |
| `FormRenderer` / `ModelFormRenderer`             | Call sites unchanged if PosePlayback API stays; only internals change                        |
| Docs: product § stacking, plan **4l**, this file | Contract update after sign-off                                                               |


**Domain vs Adapter:** compose math = Domain (zero MC imports). Playback
orchestration stays client where it already lives (`ModifierPosePlayback`).

---



## 5. Implementation slices (suggested)

```text
4l-a  Domain compose helper + Shake Form-scope sequential path — ✅
4l-b  Limb / body-part sequential path + cross form↔film timeline reorder — ✅
4l-c  Docs: product + core blueprint wording; reorder_hint IKey — ✅
4l-d  StructuralWalk (applyOrdered + applyTo* facades) — ✅
```

**Potencia:** 4l-a/b **Media**; 4l-d **Fuerte** if taken.

**Out of 4l:** Array instance fork, Math `getFinalValue()`, Outline RENDER,
variables (5a+), UI list vertical flip (separate if desired).

---



## 6. Public API sketch (domain)

```java
public final class ModifierTransformCompose
{
    /** Compose delta onto running in running's local frame (v1 Shake rule). */
    public static void composeLocal(Transform running, Transform delta) { ... }

    /**
     * Build a delta Transform from masked shake sample (identity on unused axes).
     */
    public static void writeShakeDelta(
        Transform deltaOut,
        ModifierComponentMask mask,
        List<String> defaultsWhenEmpty,
        float dx, float dy, float dz
    ) { ... }
}
```

`ModifierPosePlayback` keeps `applyToPose` / `applyToFormTransform` signatures
so renderers need no churn.

---



## 7. Risks and trade-offs


| Risk                                                        | Mitigation                                                                       |
| ----------------------------------------------------------- | -------------------------------------------------------------------------------- |
| Translate-only compose still mathematically commutes        | Stack-index Shake phase so reorder changes the waveform mix; docs clarify both   |
| Scale `+=` → multiply changes look of existing stacks       | One-time behavior change; note in plan; test worlds disposable                   |
| Split Form/Limb pipes (Option A) still confuse mixed stacks | Document; offer 4l-d                                                             |
| Perf: rotate vector per modifier per bone                   | Cheap vs pose work; keep domain alloc-light (reuse temp vectors if needed later) |
| Doc contradiction (“additive deltaBuffer” vs sequential)    | Product/core wording updated in **4l-c** (transform compose vs numeric buffer)   |


---



## 8. Relationship to BBS CML 2.2

2.2 is functional reference for “stack order matters” UX only. Do **not**
copy 2.2 modifier monoliths; implement compose as a small domain helper +
existing PosePlayback walks.

---



## 9. DoD (phase 4l)

1. Two Form-scope Shakes with **rotate** (or translate after a rotate-masked
  shake) produce a **visibly different** result when stack order is swapped
   (form editor + film).
2. Reorder via form list drag and film chrome drag both affect that result
  (same stack).
3. Translate-only pair: compose still commutes; **stack-index phase** makes
  reorder change the sampled mix (timeline + form list).
4. No sibling-type introspection APIs.
5. Imports organized; `compileClientJava` clean; smoke with/without shaders
  optional (no shader contract change).

---



## 10. Decisions (developer sign-off)

1. **Compose rule:** local-frame translate + **quaternion mul** rotation + scale
   multiply. ✅
2. **Form/Limb:** Option **B** (unified ordered pass as target); 4l-a shares
   compose helper on both Shake paths; full cross-scope walk = **4l-d**. ✅
3. **form then context:** keep. ✅
4. **UI vertical semantics:** index 0 at top = applied first (unchanged). ✅
5. **Plan slot:** **4l** before **5a**. ✅
6. **Tooltip / IKey:** yes — update `reorder_hint` (and review in-game). ✅

---



## 11. Suggested next steps after sign-off

1. Land answers in §10 into this file + plan EN/ES **4l** brief. ✅
2. Implement **4l-a** only; smoke Form rotate-masked pair. ✅
3. **4l-b** limb path + timeline cross form↔film reorder (`moveVisual`). ✅
4. **4l-c** docs. ✅ **4l-d** StructuralWalk. ✅ Next plan row: **5a** variables.

