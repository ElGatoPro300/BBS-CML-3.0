# Modifiers — several parameters with per-target tracks

> **Status:** **Signed off (answers 2026-10-18, §7).** **E0 ✅** (path layer + collectors), **E1 ✅** (`getPerTargetParams`, builder / fingerprint / sink / expander), **E2 ✅** (operations over every param), **E3 ✅** (cleanup, docs). **All phases landed.** Compile-verified and isolated-run, not checked in game.  
> **Builds on:** "Parameter with extras" in [modifiers-shake-phase-blueprint.md](modifiers-shake-phase-blueprint.md) (now `IModifierType#getPerTargetParams`).

---

## 1. Problem

A modifier type can mark **one** dope param as having extras (per limb and per Replay binding). The extras channels of every type live under the fixed `phase/` namespace of the instance (`phase/limb/<id>`, `phase/bindings/<id>[/bones/<bone>]`), and about 17 classes (paths, `ModifierPhaseExtras`, sink, cache expander, promotion / demotion / re-link, companion copy / move / remove, three runtime overlays, builder, view) know that namespace. A second extras param on one type would collide with it.

## 2. Decisions to lock (proposed)

| # | Decision |
|---|----------|
| E1 | The namespace of the per-target tracks of a param is **the param id itself**: `<param>/limb/…`, `<param>/bindings/…`. For `phase` this is exactly today's format (`phase/limb/…`, `phase/bindings/…`), so no migration and one single format (nobody has used this version yet anyway). The concept is called **per-target tracks** (not "extras"), because the tracks are the same param keyed per limb / binding; the subgroup is titled with the param's own label. Reserved first segments (`mask`, `scope`, `targets`, `replay`) cannot be param ids. |
| E2 | Path builders and parsers take the param id (`perTarget*Path`, `perTargetParamOf`, `extractPerTarget*`); the existing `phase*` functions and `ModifierPhaseExtras` stay as thin wrappers for param `phase` until their callers move (E3 removes the unused ones). |
| E3 | `IModifierType#getExtrasParam()` becomes `getPerTargetParams()` (list, default empty); Shake returns `["phase"]`. Types declare it when they are registered, before the game starts. The old method is removed (no external users). |
| E4 | Each extras param gets its own timeline subgroup (same rule as today: plain child while alone, subgroup from two tracks), with its own fold key (`phase` keeps its current key). |
| E5 | Operations that rename or move channels (promotion, demotion, re-link, companion copy / move / remove, column cache) handle **every** per-target namespace of the instance, found from the path (`perTargetParamOf`), not from the type. |
| E6 | Playback consumption of a new extras param is the business of the type that declares it (Shake's `phase` playback stays as is). This blueprint only provides storage, UI and operations. |
| E7 | Limb and binding extras use the same visibility rule for every param as `phase` today (selected targets plus keyed channels; bindings of the modifier plus orphan keyed channels). |

## 3. Design

- **Paths (zero-UI):** `ModifierKeyframePaths` gains `perTargetLimbPath(instanceId, bank, param, id)`, `perTargetBindingPath(…)`, `perTargetBindingBonePath(…)`, the relative `perTarget*Param` forms, `perTargetParamOf(path)`, `isPerTarget*Path(path, param)` and `extractPerTarget*(path, param)`. `phase*` functions delegate with `phase`.
- **Collectors:** `ModifierPerTargetTracks` (param-aware resolvers and visibility collectors, same rules as before); `ModifierPhaseExtras` is its `phase` wrapper.
- **Builder / view:** one `phaseExtraSheets`-style pass per extras param; fingerprint (`P` / `B` entries) includes the param id; `isExpandedPhaseExtraSheet` uses the generic path test.
- **Sink / expander:** sink resolution of `phase/…` relative ids generalises to `extras/<param>/…`; cache expander recognises both prefixes.
- **Operations:** the rename maps of promotion / demotion / re-link iterate all extras namespaces found in the instance's channels instead of the single `phase/limb/` prefix.

## 4. Impact (Phase 0)

| Layer | Classes |
|-------|---------|
| Domain | `ModifierKeyframePaths`, `ModifierPhaseExtras` → `ModifierPerTargetTracks`, `ModifierKeyframeCompanionCopy / Move / Remove`, `ModifierKeyframeMaps`, `ModifierBodyPartPromotion`, `ModifierBodyPartDemotion`, `ModifierTargetRelink`, `IModifierType`, `ShakeModifierType`, runtime users (`ModifierPosePlayback`, `ModifierReplayOverlay`, `ModifierClipOverlay`) |
| UI | `ModifierKeyframeSheetBuilder`, `ModifierTimelineAnimatableSink`, `ModifierColumnCacheExpander`, `UIModifiersTimelineView`, `ModifierCompanionTrackGroup` (fold key per param) |
| Docs | this file, shake-phase blueprint, `README.md` |

About 17 files, 60+ call sites, and a persisted channel-id format: architecturally significant. Blast radius: every Shake with phase extras (data is unchanged by E1, but every path call moves behind the new API).

## 5. Phases

One phase per request; each compiles and is checked in game before the next.

| Phase | Reasoning | Content | Check |
|-------|-----------|---------|-------|
| **E0** ✅ | **High** | Path layer and collectors generalised with the legacy `phase/` mapping; wrappers keep every current caller compiling; isolated run: legacy ids parse to param `phase`, new ids round-trip, no collisions with `mask/`, `scope/`, `targets/`, `replay/`. | No behaviour change; old data loads. |
| **E1** ✅ | **Medium** | `getExtrasParams()`, builder / fingerprint / sink / expander for several params, subgroup + fold key per param; Shake migrated to the list API. | Shake looks and behaves as before; a test type with two extras params shows two subgroups. |
| **E2** ✅ | **Medium–High** | Operations (promotion, demotion, re-link, companion copy / move / remove) over all extras namespaces; isolated run with two params. | Move to film / body part, re-link and remove keep every extras track of every param. |
| **E3** ✅ | **Low** | Docs, README, remove wrappers that nothing uses, mark phases. | Full pass on a Shake with limb and binding phase extras. |

### E3 implementation notes ✅

- Removed from `ModifierKeyframePaths` the `phase*` helpers that nothing called any more (`phaseLimbPath`, the `isPhase*` predicates, the `extractPhase*` extractors, `phaseParam`). Kept as the Shake-case helpers still used by the Shake panel, the binding row and the timeline: `phasePath`, `phaseBindingPath`, `phaseBindingBonePath`, `phaseLimbParam`, `phaseBindingParam`, `phaseBindingBoneParam`.
- `ModifierPhaseExtras` stays as the facade the Shake playback uses (`phase` is Shake's own concern, E6); everything else goes through `ModifierPerTargetTracks` / the generic path API.
- **Adding a type with per-target tracks, in short:** list the param in `getDopeTrackParams()`, return it from `getPerTargetParams()` at registration, and read its tracks at runtime with `ModifierPerTargetTracks` (param argument). Timeline, undo, promotion, demotion, re-link, copy and binding removal need no changes.

## 6. Edge cases

- A param whose id equals a reserved segment (`mask`, `scope`, `targets`, `replay`, `extras`): rejected at registration of the type.
- Two params with extras on one type and the same limb: independent channels, one subgroup each.
- A saved instance whose type no longer lists the param: its extras channels stay in the maps and are ignored by the builder, as orphan channels are today.

## 7. Open questions

Answers (2026-10-18):

1. **E1:** keep `phase/`; for other params the segment is **named after the param**, not `extras` (hence the per-target tracks naming). No migration needed.
2. **E7:** every such param offers both limb and binding tracks.
3. **E6:** runtime use of new params stays with each type; types declare their params at registration, before the game starts.

### E0 implementation notes ✅

- `ModifierKeyframePaths`: generic per-target builders / parsers (see §3) with the reserved-segment rule in `isInvalidParam`; `phase*` builders, predicates and extractors delegate with `phase`, so every saved channel id is unchanged.
- New `ModifierPerTargetTracks` (resolvers, `collectVisibleLimbPaths`, `collectVisibleBindingIds`, `collectVisibleBindingBones`, all with a `param` argument); `ModifierPhaseExtras` is now a wrapper with `phase`, so no caller changed.
- Isolated run (`Check16`): legacy ids identical, generic ids round-trip, two params do not see each other's channels, reserved / slash param ids rejected, `scope/limb`, `targets/…limb…`, plain, general-phase and replay paths are not per-target.

### E1 implementation notes ✅

- `IModifierType#getExtrasParam()` is replaced by `getPerTargetParams()` (list, default empty); Shake returns `["phase"]`. Invalid ids (reserved names, slashes) and ids that are not dope params are ignored by the builder.
- `ModifierKeyframeSheetBuilder`: one pass per declared param builds its limb / binding / bone tracks (`perTargetSheets`); a param with none stays a plain child, one with at least one gets its own subgroup (`appendPerTargetSubgroup`, titled with `getAnimatableParamLabel(param)`). `ModifierCompanionTrackGroup.perTarget(instanceId, param, …)` folds under the param id, so `phase` keeps its historical fold key.
- `UIModifiersTimelineView` fingerprint adds `P<param>/…` and `B<param>/…` for every declared param; the former `isPhaseExtraPath` checks are now `isPerTargetPath` (any param), also in the sink and the cache expander (`isPerTargetParam` for relative ids).
- Compile-verified only; the builder needs the client. Moving, copying and removing companion keys, promotion, demotion and re-link still only know `phase` channels: that is E2.

### E2 implementation notes ✅

- `ModifierBodyPartPromotion#rekey` and `ModifierBodyPartDemotion#rekey` rename the limb tracks of **every** per-target param found in the instance's channels (found from the path with `perTargetParamOf`, not from the type), adding / removing the body-part prefix.
- `ModifierTargetRelink#apply` scans the instance's channels for per-target limb tracks of any param and renames those whose target is re-linked.
- `ModifierKeyframeMaps#removeChannelsForReplayBinding` uses `extractPerTargetBindingIdAny`, so removing a binding clears the binding / bone tracks of every param.
- `ModifierKeyframeCompanionCopy` copies / seeds the limb and binding tracks of every param the type declares (`getPerTargetParams`); companion move and remove already treated any per-target path as a companion.
- Isolated run (`Check17`): promotion, demotion and re-link move both `phase` and a second param, binding tracks stay put in the rekeys, binding removal clears both params. The UI paths that call these (menus, drag) are unchanged.

