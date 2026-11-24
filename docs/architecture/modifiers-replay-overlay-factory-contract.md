# Replay overlay — channel provider contract

> **Status:** MVP + ISP peel landed.  
> **Parent:** [modifiers-replay-properties-scope-blueprint.md](modifiers-replay-properties-scope-blueprint.md)  
> **Operator guide:** [how-to-modifier-replay-properties.md](how-to-modifier-replay-properties.md)

## Goal

Future keyframe factories declare overlayable float channels once; Replay/Properties
UI + runtime consume that contract instead of hard-coded factory whitelists.

## Decisions

- **ISP:** overlay API lives on `IOverlayChannelProvider`, not on `IKeyframeFactory`
  (create / interpolate / serialize stay separate).
- Overlayable factories implement both interfaces; resolve via
  `IOverlayChannelProvider.of(factory)` or `KeyframeFactories.resolveOverlayProvider`.
- Channel ids stay stable `String`s in `KeyframeOverlayChannels` (no persistence migration).
  `ModifierTransformComponent.ALL_IDS` / `SHAKE_DEFAULT_IDS` alias those lists.
- Form Properties: prefer `BaseKeyframeFactoryValue.getFactory()`; runtime-type map in
  `resolveOverlayProvider` is an MVP bridge — long-term every overlayable Value should
  carry its factory.
- Pose is a **partial** provider: mask channel ids only; bones + shake apply stay on
  the Replay binding / `ModifierTransformShakeApply`.
- Boot check: `KeyframeOverlayContract.assertConsistent` in `KeyframeFactories.setup()`.

## Phases

| Phase | Deliverable |
|-------|-------------|
| **C0–C4** | Initial contract on `IKeyframeFactory` + wiring ✅ |
| **C5** | Extract `IOverlayChannelProvider`; factories implement it; consumers use provider ✅ |
| **C6** | `KeyframeOverlayContract` + Pose/bridge docs ✅ |

## Authoring a new overlayable factory

1. `implements IKeyframeFactory<T>, IOverlayChannelProvider`.
2. Implement `listOverlayChannels` / `defaultOverlayChannels` / `readOverlayChannel` /
   `writeOverlayChannel` (`supportsKeyframeOverlay` defaults to `true`).
3. Keep channel id strings stable (bindings + companion tracks key them).
4. Pose-like mask rows: extend `KeyframeOverlayChannels.POSE_TRANSFORM_IDS` (and matching
   `ModifierTransformComponent` if UI grouping is needed).
5. Do not put overlay logic on `IKeyframeFactory` alone.
