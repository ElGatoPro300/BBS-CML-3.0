# Modifiers — several parameters with extras

> **Status:** **Blueprint, awaiting sign-off.** Nothing implemented.  
> **Builds on:** "Parameter with extras" in [modifiers-shake-phase-blueprint.md](modifiers-shake-phase-blueprint.md) (`IModifierType#getExtrasParam`).

---

## 1. Problem

A modifier type can mark **one** dope param as having extras (per limb and per Replay binding). The extras channels of every type live under the fixed `phase/` namespace of the instance (`phase/limb/<id>`, `phase/bindings/<id>[/bones/<bone>]`), and about 17 classes (paths, `ModifierPhaseExtras`, sink, cache expander, promotion / demotion / re-link, companion copy / move / remove, three runtime overlays, builder, view) know that namespace. A second extras param on one type would collide with it.

## 2. Decisions to lock (proposed)

| # | Decision |
|---|----------|
| E1 | The extras namespace is **per param**. The param `phase` keeps the legacy segment (`phase/limb/…`, `phase/bindings/…`), so saved films, states and forms need **no migration**. Any other param `p` uses `extras/p/limb/…` and `extras/p/bindings/…`. |
| E2 | One function owns the mapping (`extrasSegment(param)`); path builders and parsers take the param id. Existing `phase*` builders stay as thin wrappers for param `phase`. |
| E3 | `IModifierType#getExtrasParam()` becomes `getExtrasParams()` (list, default empty); Shake returns `["phase"]`. The old method is removed (no external users). |
| E4 | Each extras param gets its own timeline subgroup (same rule as today: plain child while alone, subgroup from two tracks), with its own fold key (`phase` keeps its current key). |
| E5 | Operations that rename or move channels (promotion, demotion, re-link, companion copy / move / remove, column cache) handle **every** extras namespace of the instance, found from the path, not from the type. |
| E6 | Playback consumption of a new extras param is the business of the type that declares it (Shake's `phase` playback stays as is). This blueprint only provides storage, UI and operations. |
| E7 | Limb and binding extras use the same visibility rule for every param as `phase` today (selected targets plus keyed channels; bindings of the modifier plus orphan keyed channels). |

## 3. Design

- **Paths (zero-UI):** `ModifierKeyframePaths` gains `extrasLimbPath(instanceId, bank, param, id)`, `extrasBindingPath(…)`, `extrasBindingBonePath(…)`, and parsers returning `(param, kind, id[, bone])` for any extras path (`phase/…` legacy or `extras/<param>/…`). `isPhaseExtraPath` / `isPhaseLimbPath` keep working for `phase`; a generic `isExtrasPath` / `extrasParamOf(path)` covers all.
- **Collectors:** `ModifierPhaseExtras` is generalised into a param-aware `ModifierExtras` (same rules, param argument); `ModifierPhaseExtras` stays as a wrapper until its callers are moved.
- **Builder / view:** one `phaseExtraSheets`-style pass per extras param; fingerprint (`P` / `B` entries) includes the param id; `isExpandedPhaseExtraSheet` uses the generic path test.
- **Sink / expander:** sink resolution of `phase/…` relative ids generalises to `extras/<param>/…`; cache expander recognises both prefixes.
- **Operations:** the rename maps of promotion / demotion / re-link iterate all extras namespaces found in the instance's channels instead of the single `phase/limb/` prefix.

## 4. Impact (Phase 0)

| Layer | Classes |
|-------|---------|
| Domain | `ModifierKeyframePaths`, `ModifierPhaseExtras` → `ModifierExtras`, `ModifierKeyframeCompanionCopy / Move / Remove`, `ModifierKeyframeMaps`, `ModifierBodyPartPromotion`, `ModifierBodyPartDemotion`, `ModifierTargetRelink`, `IModifierType`, `ShakeModifierType`, runtime users (`ModifierPosePlayback`, `ModifierReplayOverlay`, `ModifierClipOverlay`) |
| UI | `ModifierKeyframeSheetBuilder`, `ModifierTimelineAnimatableSink`, `ModifierColumnCacheExpander`, `UIModifiersTimelineView`, `ModifierCompanionTrackGroup` (fold key per param) |
| Docs | this file, shake-phase blueprint, `README.md` |

About 17 files, 60+ call sites, and a persisted channel-id format: architecturally significant. Blast radius: every Shake with phase extras (data is unchanged by E1, but every path call moves behind the new API).

## 5. Phases

One phase per request; each compiles and is checked in game before the next.

| Phase | Reasoning | Content | Check |
|-------|-----------|---------|-------|
| **E0** | **High** | Path layer and collectors generalised with the legacy `phase/` mapping; wrappers keep every current caller compiling; isolated run: legacy ids parse to param `phase`, new ids round-trip, no collisions with `mask/`, `scope/`, `targets/`, `replay/`. | No behaviour change; old data loads. |
| **E1** | **Medium** | `getExtrasParams()`, builder / fingerprint / sink / expander for several params, subgroup + fold key per param; Shake migrated to the list API. | Shake looks and behaves as before; a test type with two extras params shows two subgroups. |
| **E2** | **Medium–High** | Operations (promotion, demotion, re-link, companion copy / move / remove) over all extras namespaces; isolated run with two params. | Move to film / body part, re-link and remove keep every extras track of every param. |
| **E3** | **Low** | Docs, README, remove wrappers that nothing uses, mark phases. | Full pass on a Shake with limb and binding phase extras. |

## 6. Edge cases

- A param whose id equals a reserved segment (`mask`, `scope`, `targets`, `replay`, `extras`): rejected at registration of the type.
- Two params with extras on one type and the same limb: independent channels, one subgroup each.
- A saved instance whose type no longer lists the param: its extras channels stay in the maps and are ignored by the builder, as orphan channels are today.

## 7. Open questions

1. **E1:** keep the legacy `phase/` segment for `phase` and use `extras/<param>/` for the rest (no migration, two formats), or migrate everything to `extras/<param>/` (one format, needs a one-time load migration)? Proposed: keep legacy.
2. **E7:** should every extras param offer both limb and binding extras, or should the type declare which kinds it supports? Proposed: both, for now.
3. **E6:** confirm that runtime use of new extras params stays out of this work.
