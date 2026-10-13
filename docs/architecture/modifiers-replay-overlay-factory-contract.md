# Replay overlay — `IKeyframeFactory` channel contract

> **Status:** MVP landed (C0–C4).  
> **Parent:** [modifiers-replay-properties-scope-blueprint.md](modifiers-replay-properties-scope-blueprint.md)  
> **Operator guide:** [how-to-modifier-replay-properties.md](how-to-modifier-replay-properties.md)

## Goal

Future keyframe factories declare overlayable float channels once; Replay/Properties
UI + runtime consume that contract instead of hard-coded factory whitelists.

## Decisions

- Defaults on `IKeyframeFactory` (empty / no-op = not overlayable).
- Pose transform mask ids live in `KeyframeOverlayChannels` (utils); keep in sync
  with `ModifierTransformComponent` ids.
- No persistence migration: channel ids stay `*`, shape-key names, `translate_x`, …
- Form Properties: resolve factory from `BaseKeyframeFactoryValue.getFactory()` or
  runtime type via `KeyframeFactories.resolveOverlayFactory`.

## Phases

| Phase | Deliverable |
|-------|-------------|
| **C0** | Doc + `KeyframeOverlayChannels` + defaults on `IKeyframeFactory` ✅ |
| **C1** | Impl: Float/Double/Int/Long/Bool, ShapeKeys, Pose ✅ |
| **C2** | Bridge `KeyframeFactories.resolveOverlayFactory`; wire FromSheet / FormCandidates / FromFormValue ✅ |
| **C3** | Wire binding-row channel lists + `ModifierReplayOverlay` numeric apply ✅ |
| **C4** | How-to / blueprint cross-links ✅ |

Pose bone tree + `ModifierTransformShakeApply` remain specialized; only the **mask
channel id list** comes from the Pose factory contract.

## Authoring a new overlayable factory

1. Override `supportsKeyframeOverlay()` → `true`.
2. Implement `listOverlayChannels` / `defaultOverlayChannels` / `readOverlayChannel` /
   `writeOverlayChannel`.
3. Keep channel id strings stable once shipped (bindings + companion tracks key them).
