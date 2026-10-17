# How to use Shake Phase (Fase)

> **Status:** Landed (blueprint phases **Ph0–Ph5**).  
> **Design:** [modifiers-shake-phase-blueprint.md](modifiers-shake-phase-blueprint.md)  
> **Replay bindings:** [how-to-modifier-replay-properties.md](how-to-modifier-replay-properties.md)  
> **System context:** [bbs-3.0-modifiers-and-variables.md](bbs-3.0-modifiers-and-variables.md) § Shake Modifier

Operator guide for the Shake **Phase** parameter. Phase offsets the procedural
wave; it is **not** a time delay in ticks.

---

## What Phase does

Shake samples:

```text
angle = tick × speed
      + phaseGeneral             // keyed / instance Phase (default 0)
      + phaseExtra               // 0, or limb path, or binding (+ bone)
```

Then `dx/dy/dz` (and Replay numeric `scalarWave = 2·dy`) are unchanged.

| Term | Meaning |
|------|---------|
| **Phase (general)** | Author control on the Shake instance (inspector + dope). Default `0` = same look as before Phase existed. |
| **Phase extras** | Optional offsets per limb path or per Replay binding (pose: + per bone). Empty key → `0` (does **not** fall back to general). |

Range: unbounded float (`−∞ … +∞`). Semantics: **additive on `angle`**, not `delay × speed`.

---

## Form / Limb / Replay

| Scope | General Phase | Extra |
|-------|---------------|--------|
| **Form** | Yes (whole form mask) | — |
| **Limb** | Yes | Per limb path (bones **and** body parts), summed with general |
| **Replay / Properties** | Yes | Per binding; pose bindings also per bone (binding + bone + general) |

Two Shake instances with the same amount/speed move in lockstep and their
movement adds up; use different Phase values to desync them. Stack order does
not offset the wave. It changes the result only where composition is
non-commutative (rotation, scale, translate after rotation); translate-only
Shakes commute, so swapping them looks the same.

---

## Timeline (dope)

Unfolded group: always-visible **Phase** subgroup under the modifier package
(independent of **Show companion tracks**). Keys live under `expanded/`.

| Sheet | When |
|-------|------|
| General `phase` | Always (also a dope sibling with amount/speed for column sync) |
| `phase/limb/…` | Limb targets in the filter (and keyed extras) |
| `phase/bindings/<id>` | Replay binding exists |
| `phase/bindings/<id>/bones/<bone>` | Pose binding + bone in binding |

Selecting a key on **amount / speed / general `phase` / `phase/…` extras** opens
the keyframe factory only (no Replay binding list). Binding weight tracks under
**Show companion tracks** are separate (`replay/<bindingId>/…`).

Folded package: parent track still keys amount/speed/phase together via column
sync; unfold (or use the inspector) for Phase extras.

---

## Inspector

- Shared rows: **Amount**, **Speed**, **Phase** (tooltip explains wave offset).
- **Limb:** with the bone tree shown and a checked limb focused → Phase trackpad
  writes `phase/limb/…` (not companion-gated).
- **Replay:** each binding row has Phase; pose bindings also list Phase per
  selected bone.

Extras are **keys only** (no instance Value). They require a film/state
animatable sink.

---

## Bake / remove

- Bake playhead → form defaults includes general **phase** with other animatable
  params.
- Stripping film-only Replay bindings (bake demote or inspector remove) also
  drops `phase/bindings/<id>/**` channels for that binding id.

---

## Keyframe paths (short)

```text
instances/<id>/<bank>/phase
instances/<id>/<bank>/phase/limb/<targetId>              # canonical LimbTarget id, e.g. limb/head, bp/0/self
instances/<id>/<bank>/phase/bindings/<bindingId>
instances/<id>/<bank>/phase/bindings/<bindingId>/bones/<bone>
```

Helpers: `ModifierKeyframePaths.phasePath` / `phaseLimbPath` /
`phaseBindingPath` / `phaseBindingBonePath`.

---

## Non-goals (v1)

- Per-channel Replay phase (`*` / shape-key ids).
- Random phase on create.
- Delay-in-ticks UI mode (possible later alias).

---

## Related code

| Area | Entry |
|------|--------|
| Field / type | `ShakeModifier.phase`, `ShakeModifierType` dope/animatable lists |
| Paths / extras | `ModifierKeyframePaths`, `ModifierPhaseExtras` |
| Form / Limb sample | `ModifierPosePlayback` |
| Replay sample | `ModifierReplayShakeSample`, `ModifierReplayOverlay` |
| Dope Phase group | `ModifierKeyframeSheetBuilder.appendPhaseSubgroup` |
| Inspector | `UIShakeModifierPanel`, `UIModifierReplayBindingRow` |
