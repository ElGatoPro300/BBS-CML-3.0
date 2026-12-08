# Modifiers track fold unify — blueprint

**Status:** Landed (fold = package UI; always multi-track / `expanded/` bank).  
**Since phase R3 of the modifiers audit (2026-12-04):** `ModifierKeyframeBank`, the active banks and `ensureExpandedBank` are gone; every path is built under `expanded/` and a save that still has `compact/` channels is moved when it is read (see `modifiers-audit.md`, section 9). The mentions below are history.  
**Product:** [bbs-3.0-modifiers-and-variables.md](bbs-3.0-modifiers-and-variables.md) (track header / fold).  
**Related:** [modifiers-keyed-component-mask-blueprint.md](modifiers-keyed-component-mask-blueprint.md) §3.1 / §5.4–5.5.

## Problem

Compact vs expanded used **two keyframe banks** plus a header mode button.
Users expected a single data model with fold controlling whether the parent
looks like a package track or shows nested param / companion rows.

## Approach

| Layer | Rule |
|-------|------|
| Data | Always `ModifierKeyframeBank.EXPANDED` (`ensureExpandedBank` on sync/build). |
| Sheets | Always `ModifierTrackGroup` + children (no lazy omit). |
| Fold | `group.collapsed` (layout `modifier_track_folds`, default **true**). |
| Collapsed UI | ~~Package sheet = first dope param~~ **Superseded:** the folded parent row is the package channel (`enabled`) for every modifier; no child stands in for it (see `how-to-modifier.md`, *Timeline UI expectations*). |
| Unfolded UI | Package = `enabled`; children + Phase + companions visible. |
| Insert (column anchor) | Seeds dope siblings **and** missing companions (same set as paste). |
| Chrome | Drag handle only; **no** LIST/arrow bank mode button. |
| Workspaces | Same in Replay and Clip hosts. |

## Anti-patterns

* Reintroducing a compact↔expanded bank toggle or writing `COMPACT` from UI.
* Building children only when unfolded (breaks interp on hidden channels).
* Forking fold semantics between Replay and Clip.
* Migrating dormant `compact/` keys in this landing (out of scope).

## DoD smoke

- [ ] No bank compact/expanded button on the track header.
- [ ] New instance: group **collapsed**; parent edits as package; unfold shows all tracks (incl. weights when companions on).
- [ ] Keys under `expanded/` only; playback coherent folded or unfolded.
- [ ] Replay and Clip behave the same.
- [ ] Children exist in the sheet model while collapsed.
- [ ] Compile + `./gradlew runClient`: fold/unfold, keys on parent, weights only when unfolded.
