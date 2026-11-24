# Modifiers — Body-part modifier tracks on the film / state timeline

> **Status:** **Blueprint signed off (product answers 2026-10-18)** — **All phases implemented ✅** (Ph0–Ph6, Ph2b, Ph4b, Ph6b; compile only, in-game check pending). Operator guide: [how-to-modifier-limb-scope.md](how-to-modifier-limb-scope.md).  
> **Related:** [modifiers-limb-form-tree-selector-blueprint.md](modifiers-limb-form-tree-selector-blueprint.md) (target ids, ancestor playback),  
> [how-to-modifier-limb-scope.md](how-to-modifier-limb-scope.md),  
> [modifiers-sequential-composition-blueprint.md](modifiers-sequential-composition-blueprint.md),  
> [modifiers-replay-properties-scope-blueprint.md](modifiers-replay-properties-scope-blueprint.md)

---

## 1. Problem

A modifier stored on a nested body-part form already **plays** in film (the replay tree is armed with the replay keyframes and the nested stack is synced from the source form) but it has **no track** on the Modifiers timeline, so it cannot be keyed or reordered there. The timeline only reads two stacks: the replay root form's `modifiers` (form mirror) and the film/state context stack.

Since Ph3 of the limb selector blueprint, a root or context modifier can already reach nested bones (`bp/<id>/limb/<bone>`, `bp/<id>/self`) and is keyable; this blueprint adds **modifiers that live in the nested form itself** to the timeline.

### Current behaviour (read from code, not tested in game)

| Piece | Today |
|-------|-------|
| Storage | Root-form modifiers live in the form asset; keys live in the replay (`replay.modifierKeyframes`, by `instanceId`); context modifiers live on the replay / animation state. |
| Playback | `FilmModifierPlayback.applyTree` arms every nested form with the replay maps and syncs each nested stack from its source form. Nested stacks evaluate with keys. |
| Remove with keys | `ModifierOwnershipUi.removeOrPromoteFromForm` promotes a root modifier to the context stack (keys kept) and notifies; without keys it is deleted. |
| Unique ids | `ModifierTrackListModel#ensureUniqueInstanceId` only covers form + context stacks. |
| Property bindings | Paths are relative to the form and use body-part **list positions** (`0/transform`, `1/0/pose`). `applyPropertyOverlays` walks every level of the tree and applies the **context stack at every level**. |
| Pose bindings | Applied to whichever host is drawn; only `pose` / `…/pose` suffix is checked. |
| Entity-channel bindings (`x`, `yaw`, …) | Read only from the root form stack and the context stack. |

---

## 2. Product decisions (locked)

| # | Decision |
|---|----------|
| D1 | **Group by host (body part), not by modifier type.** Order on screen = evaluation order: root form tracks, then one group per body part that owns modifiers, then context tracks. |
| D2 | A body-part modifier is **stored in the nested form** (travels with the asset, like root form modifiers); its keys live in the replay by `instanceId`. **Amended:** the timeline action *Add to a body part…* now creates a film modifier aimed at the part ([modifiers-body-part-add-as-film-blueprint.md](modifiers-body-part-add-as-film-blueprint.md)); nested storage remains for modifiers created from the form editor on that form. |
| D3 | Dragging works **inside a group** only. Root form ↔ context keeps today's ownership transfer. Nested groups cannot be dragged into other groups, the root or the context. |
| D4 | Timeline context menu: **"Add to a body part…"**, shown only when the replay form has body parts, with a read-only form tree picker (same tree as the Limbs selector). |
| D5 | Removing a body-part modifier **that has keys** promotes it to the context stack **retargeting** its targets (Form → `bp/<chain>/self`, Limb `limb/x` → `bp/<chain>/limb/x`), re-keying `targets/…` and `phase/limb/…`. Without keys it is deleted. Same notification as the root promotion. |
| D6 | Instance ids are unique **across the whole tree** (create, duplicate, paste, form copy). |
| D7 | The Replay scope is offered for body-part modifiers: property (`FORM_VALUE`) and pose (`POSE_TRACK`) bindings, **not** entity-channel (`NUMERIC_TRACK`) bindings. Promotion prefixes each binding path with the **chain of persistent body-part ids** to the body part (see D14). |
| D8 | Context property overlays become **absolute from the root form** and run once at the root; pose bindings check the host path. Context bindings stop applying by name to same-named properties of nested forms (accepted behaviour change; consistent with Ph3 where the context stack is owned by the root form). |
| D9 | Promotion moves the modifier to the end of the context stack, so evaluation order can change (same as promoting a root modifier today). Accepted; revisit after real use. |
| D10 | Applies to the **film replay timeline and the animation-state timeline** (same view). Moving a context modifier *into* a body part (inverse of promote) is out of scope. |
| D11 | Body parts without modifiers show no group; they are reachable through "Add to a body part…". Groups are flattened by depth (indent + form name). |
| D12 | Known limits kept: property paths of the replay's own tracks (positions) can point at another part after reordering; Limb targets and, after Ph4b, binding paths use persistent ids. Strings: en + es only. |
| D13 | **Stable body-part ids** (added 2026-10-18): today `BodyPart#getId()` is its list position (`ValueList#sync` renumbers on add / remove / move and the id is not saved), so removing a part shifts the ids of the others. A new phase **Ph2b** gives each body part a persistent id; it affects the whole body-part system, not only modifiers. D12's body-part id limit is lifted once it lands (property paths stay position-based). |
| D14 | **Stable Replay-binding paths, level 1 only** (added 2026-10-18): `ModifierReplayBinding.targetPath` stores body-part segments as persistent ids (`p3a9f21c/transform`) instead of list positions, resolved through a translating helper at every use site (about ten: overlay, form compat, companion weights, binding row UI, sheet builder, and the two creators from sheet / form value). Old positional paths keep working because a legacy body part's id is its old position. **Level 2 is rejected**: the replay's own property tracks (`FormProperties`, replay / state sheets) stay position-keyed. Accepted limitation: after removing or reordering body parts the *base* replay track of a part can move to another part while the overlay binding keeps following the right one. |
| D15 | **Re-link orphans** (added 2026-10-18): a persistent id also means that deleting a body part and adding an identical one gives the new one a different id, so Limb targets and bindings that pointed at the old one show as "Not found" (positional ids used to match by luck). A **re-link** action rewrites the orphan's body-part prefix to the part chosen by the user. Only the prefix changes: a bone (Limb) or track / binding (Replay) whose **name differs on the new part is not mapped** and stays an orphan. Per-row by default, with an optional "re-link every orphan with this prefix". |

---

## 3. Design

### 3.1 Region model (client, new classes)

`ModifierTrackListModel` stays the read model but stops being a two-stack special case. It exposes ordered **regions**, each with a stack, an owner form (null for context), a body-part chain (`bp/<id>/…`, empty for root) and an ownership kind (`FORM`, `NESTED`, `CONTEXT`):

```text
[FORM root] [NESTED bp/a/] [NESTED bp/a/bp/b/] … [CONTEXT]
```

- Entries carry their region; `visualIndexOf`, `findModifier`, `ownershipOf`, `orderFingerprint` work across regions.
- Region discovery walks the replay form tree once per bind and again when the part structure changes; only body parts that own modifiers produce a region.
- `ModifierKeyframeSheetBuilder` builds one `ModifierTrackGroup` section per nested region (header = nested form name, indentation by depth, fold key per chain) and the existing per-modifier groups inside it. Limb / Phase labels use `ModifierLimbTargetLabels` with the nested form as owner.
- New logic goes in new classes (`ModifierTrackRegion`, region discovery, region drag rules); `UIModifiersTimelineView` (~2600 lines) only wires them.

### 3.2 Drag and ids

- Drag resolves the region of the source and refuses targets in a different nested region. `moveWithinStack` is used inside a region; cross FORM ↔ CONTEXT stays as today.
- Instance-id uniqueness checks every stack of the tree plus the context stack.

### 3.3 Add to a body part

- Menu entry builds the region owner list from the replay form tree; the picker marks forms that cannot receive modifiers (none today) and returns the chain.
- *(Superseded, see [modifiers-body-part-add-as-film-blueprint.md](modifiers-body-part-add-as-film-blueprint.md).)* The new modifier is now created as a film / state modifier aimed at the body part; it used to be created in `part.getForm().modifiers`.
- Scopes offered: Form and Limb in Ph2; Replay joined in Ph5.

### 3.4 Promotion with retargeting

A small domain helper retargets a modifier clone to a chain prefix:

| Piece | Rewrite |
|-------|---------|
| Form scope | Becomes Limb scope with target `<prefix>self` (same visual transform). |
| Limb targets | `limb/x` → `<prefix>limb/x`, `self` → `<prefix>self`, `bp/…` → `<prefix>bp/…`. |
| Keys | `targets/<id>` and `phase/limb/<id>` renamed with the same prefix; all other keys keep their `instanceId` path. |
| Replay bindings (Ph5) | `targetPath` prefixed with the chain of persistent ids (stable paths from Ph4b); binding ids and channel keys unchanged. |

### 3.5 Context overlays absolute from the root (Ph4)

- `applyPropertyOverlays` walks the context stack only at the root level; nested forms still walk their own stack with relative paths.
- Pose bindings apply only when the binding path equals the host's stable path + `pose` / `pose_overlay` (after Ph4b).
- Documented as a behaviour change.

### 3.6 Ph0 implementation notes

- `ModifierTrackOwnership.NESTED` marks region modifiers. Regions are **not** part of `ModifierTrackListModel#getEntries()` (concat indices, drag and the order handles keep working on the form and context stacks only); `getAllEntries()` adds them for fingerprints and sheet building, and `findModifier`, `ownershipOf`, `ownerFormOf` and the unique-id check also see them. `getStack(NESTED)` is `null`.
- `ModifierRegionDiscovery` (zero-UI) walks the replay form tree and returns a `ModifierTrackRegion` for every nested form that owns modifiers (parent before child). `UIModifiersTimelineView#sync` binds them on every sync.
- `ModifierKeyframeSheetBuilder` builds form groups, then one `ModifierRegionGroup` per region (header = nested form name, folded state in the layout settings under `region/<chain>`, default expanded), then context groups. Limb and Phase labels use the nested form as owner. Each modifier group is built by the extracted `buildGroup`.
- The inspector opened from a nested track is rooted at the nested form (`ownerFormOf`).
- The reorder handle only appears on form and context tracks; the drag height list folds region header heights into the next entry so the form↔context drop math still lines up.
- Nested tracks currently offer only "Clear keys" in the context menu; moving, removing, adding and promotion arrive in Ph1–Ph3.
- Instance ids are already checked against nested stacks when a modifier is added from the timeline; duplicate / paste of whole forms is Ph1.

### 3.7 Ph1 implementation notes

- **Drag inside a region.** `ModifierTrackDragProcessor#beginRegion` starts a drag over the tracks of one nested region (`ModifierTrackListModel#moveInRegion` commits it with `ModifierStack#moveModifier`); nothing can leave its region and the concat form/context drag is untouched. `ModifierTrackHeaderChrome` picks the mode from the dragged track's region and asks the view for the region's geometry (`RegionLayout`: offset of the first track and per-track heights; `null` while the region is folded). Highlight indices of region tracks are offset by `(ordinal + 1) * 10000` so they never match concat indices.
- **Menu.** Nested tracks get Move up / Move down inside their region (plus Clear keys); removal is Ph3.
- **Tree-wide unique ids.** `ModifierTreeIds.ensureUnique(owner, added)` renames modifiers of a form being attached whose instance id already exists anywhere in the tree (root found through `getParentForm`). It runs at the top of `BodyPartManager#addBodyPart`, which every add, paste and duplicate goes through, so nothing changes for data that is only loaded. The timeline's `ensureUniqueInstanceId` also checks nested regions (Ph0).
- Loading a file that already contains duplicate ids across a tree is not repaired; only newly attached forms are.

### 3.8 Ph2 implementation notes

- Timeline context menu gains **"Add to a body part…"**, shown outside the Clip workspace when the replay form has at least one body part with a form. It opens `UIBodyPartPickerOverlayPanel` (the read-only `UIFormTreeSelector` in an overlay; the owner row is dimmed and not selectable). Picking a form closes the overlay and opens the usual type picker with that form's capabilities; the new modifier was added to the nested form's own stack *(superseded: it is now a film / state modifier aimed at the part, see the add-as-film blueprint)*.
- `UIModifierPanel#setBodyPartOwner` is set by the timeline for NESTED tracks: scope cycling skips Replay (Form and Limb only until Ph5). A nested modifier that already has Replay scope keeps showing it.
- Strings (en/es): `add_to_body_part`, `pick_body_part`.
- `phase_tooltip` no longer mentions the removed stack-index phase (reworded in all 22 locales).

### 3.9 Ph2b implementation notes

- `BodyPart#uid` (a `ValueString`, saved as `uid` in the part data) is the persistent id; `BodyPart#getId()` stays the list position because `ValueList` and the property-path code rely on it. `BodyPartManager#findByUid` looks a part up by it.
- `addBodyPart` gives a part a new id (`p` + 8 hex characters) when it has none or a sibling already uses it, so paste and duplicate never share ids. `moveBodyPart` and `removeBodyPart` leave ids alone.
- `BodyPartManager#fromData` assigns the old list position as id to parts without one (legacy data) without notifying listeners, so references written before this phase keep resolving. Generated ids are non-numeric and cannot collide with them.
- Switched to the persistent id: `ModifierHostChain`, `ModifierPosePlayback` (`bp/<uid>/self`), `ModifierRegionDiscovery`, `UIFormTreeSelector`, `ModifierLimbTreeFiller`, `ModifierLimbTargetLabels`, `FilmModifierPlayback#findNestedSource`.
- Not changed: `UIBoneTreeList#formNodes` and Replay binding property paths (positions).
- Compatibility: an old build ignores the extra `uid` key (expected, not yet checked in game); if it re-saves the form the ids are lost and the new build falls back to positions, leaving stale targets as "Not found" rows without deleting data.

### 3.10 Ph3 implementation notes

- The context menu of a nested track gains **Remove**. It runs `ModifierOwnershipUi.removeOrPromoteNested`: it enumerates the keyed contexts exactly like the root promotion (animation states of the root form and every open film replay with non-empty channels for the instance id).
- With keys and a Form / Limb modifier, `ModifierBodyPartPromotion.promote` adds a clone (same instance id) to each keyed context stack, retargeted: scope becomes Limb, Form scope becomes the single target `<prefix>self`, Limb targets get the chain prefix (unparseable ones are dropped). It then re-keys that context's channels (`ModifierKeyframeMaps#renameChannels` / `removeChannels`, one undoable step each): `targets/<id>` and `phase/limb/<id>` get the prefix; a keyed `scope/form` weight becomes the `scope/limb` weight; `scope/replay` and any Form weight that would leak onto the root host are removed. Keyed Form+Limb crossfades cannot be represented: those scope keys are dropped and the user is told (`promoted_scope_keys_dropped`). Everything else (amount, speed, phase, masks, binding keys) keeps its instance-id path.
- Without keys the modifier is deleted. A Replay / Clip modifier cannot be retargeted yet (Ph5): it is removed together with its keys and the user is told (`removed_keys_cleared`).
- Open replay forms drop the instance everywhere in their tree (the previous strip only looked at the root stack).
- New strings (en/es): `promoted_scope_keys_dropped`, `removed_keys_cleared`; `promoted_to_context` is reused.
- Re-keying was checked with an isolated run (target / phase / scope cases); the UI flow is not verified in game yet.

### 3.11 Ph4 implementation notes

- `ModifierReplayOverlay#applyPropertyOverlays` takes the **root** form: each form walks its own stack with paths relative to itself, and the context stack is walked **once, at the root**, with root-relative paths (`0/transform` reaches a child). It no longer re-applies by name to same-named properties of nested forms.
- `FilmModifierPlayback#apply` now arms the whole tree (`armTree`: stack sync + playback frames) and calls the overlay **once**. Before, `applyTree` also called it for every nested form on top of the overlay's own recursion, so nested forms were overlaid several times per frame.
- Pose bindings: `matchesPoseTargetPath(path, hostPath)` accepts `pose` / `pose_overlay` only when the path prefix equals the host's path from the stack owner (`ModifierHostChain#uidPathFrom`; since Ph4b a path of persistent ids, before it was a position path). An empty path means the owner's own pose. Ancestor stacks now evaluate their pose bindings too, with their own position path, so a root binding `1/pose` reaches child 1's pose; before, any `…/pose` binding applied to every pose that was drawn.
- Behaviour changes to remember: context bindings stop reaching same-named properties of nested forms by name; nested-form properties are overlaid once instead of once per depth; pose bindings stop applying to unrelated forms.
- Not touched: entity-channel (`NUMERIC_TRACK`) overlays, the replay's own property tracks, `FormProperties`, the state editor. The matcher was checked in an isolated run; film and state playback are not verified in game.

### 3.12 Ph4b implementation notes

- `FormPropertyPaths` (domain, next to `FormUtils`) converts form property paths between the positional format (`1/0/transform`) and the stable one (`p3a9f21c/transform`, body-part segments = persistent ids): `toStable`, `toPositional` and `getProperty(root, stablePath)`. Segments that are property names, or that do not resolve, stay as written. Reading a stable path looks the segment up by id first and by position second, so bindings saved before Ph2b (position = id on load) keep working.
- New bindings store stable paths: `ModifierReplayBindingFromFormValue` (the picker lists positional paths, the stored one is converted) and `ModifierReplayBindingFromSheet.create(sheet, form)` for property and pose tracks (entity channels like `x` are untouched). The panel hands the form to `ModifierTrackPickInteraction#bindForm` before a pick.
- Readers resolve through the helper: `ModifierReplayOverlay` (property overlays), `ModifierReplayBindingFormCompat` (shared `isOverlayableProperty`), the binding row UI. `ModifierFormPropertyCandidates` still checks positional picker paths directly.
- Pose bindings compare in the same stable space: `ModifierHostChain#uidPathFrom(k)` replaced the Ph4 position paths (positions no longer need revalidating).
- Not changed (level 2, rejected): the replay's own property tracks, `FormProperties`, sheet ids. Pose-bone bindings still store the plain `pose` path (root pose) as before. The picker for a nested-owner modifier still builds paths relative to the owner form (Ph5 will cover Replay scope on body parts).
- Not run in game; the conversion is checked by reading only (the helper needs the Minecraft form classes).

### 3.13 Ph5 implementation notes

- **Replay scope on body-part modifiers.** The scope button cycles Form / Limb / Replay for nested tracks too (the Ph2 restriction is gone). At runtime a nested stack already evaluates its Replay bindings relative to its own form (property overlays and pose bindings, Ph4).
- **Binding picks are owner-relative.** The panel receives `setNestedOwner(root, ownerPath)` from the timeline; `ModifierTrackPickInteraction#bindForm(root, ownerPath)` hands it to `ModifierReplayBindingFromSheet.create(sheet, root, ownerPath)`. Picked sheets are converted to stable paths and must lie inside the owner's subtree: the stored path is relative to the owner, and a sheet outside it, including entity channels such as `x`, is rejected (no binding created). Pose bone sheets keep their pose path (`<pose path>/<bone>`); a bare bone name means the root pose and is rejected for nested owners.
- **Promotion supports Replay scope.** `ModifierBodyPartPromotion.retargetedClone` keeps Replay scope, prefixes Limb targets, and prefixes every property / pose binding path with the owner's persistent-id path (`LimbTarget.chainPath`: `bp/a/bp/b/` → `a/b/`). Entity-channel bindings (numeric tracks outside the properties families) are dropped together with their `replay/<bindingId>/` companion channels, since the root's stack would apply them to the entity. Scope keys: `scope/replay` and `scope/limb` stay, a keyed `scope/form` is dropped (and reported) because it would leak onto the root. Binding ids are unchanged, so companion and phase keys keep their paths.
- `removed_keys_cleared` now only applies to Clip modifiers (not stored in forms).
- Checked in an isolated run with a real Shake modifier (scope, targets and the four binding kinds); the timeline flow is not verified in game.

### 3.14 Ph6 notes

- Docs: [how-to-modifier-limb-scope.md](how-to-modifier-limb-scope.md) gained a section for body-part tracks (groups, reorder, add, remove / promotion, owner-relative bindings) and updated known limits.
- Reviewed by reading: empty regions are never built (a region needs at least one modifier); a body part removed while its inspector is open drops the panel through the existing orphan check on the next sync; the animation-state host exposes the editor form, its state's keys and context stack, so regions, add, reorder and promotion go through the same code (targets come from the root form's states and the open replays). None of this has been run in game.
- Left open on purpose: Ph6b (re-link orphans), the replay base tracks staying position-keyed (level 2, rejected), the Form + Limb crossfade being dropped on promotion (accepted).

### 3.15 Ph6b notes

- **Limbs.** Right-click an orphan (red) row in the bone list: with a body part selected in the tree on the left, the menu offers **Re-link to the selected body part** (that row) and, when several orphans share the same old body part, **Re-link every orphan of this body part to the selected one**. `ModifierTargetRelink` plans the move (only ids whose bone or `self` exists on the new part, never onto an id the modifier already has) and applies it: targets are rewritten and the keyed `targets/<id>` and `phase/limb/<id>` channels renamed in both banks. Unmatched ones stay orphans. The action marks the edit unmergeable like the other structural writes.
- **Replay bindings.** An orphan property binding shows a refresh icon in its header ("Choose the property again"): the list offers only properties with the same name as the missing one, on any body part; the pick is stored as a stable path. Pose and clip bindings do not orphan this way and show no icon.
- Checked in an isolated run (single, bulk, missing-bone, duplicate and key-renaming cases); the menu and the icon are not verified in game.

---

## 4. Impact (Phase 0)

| Layer | Classes |
|-------|---------|
| Domain | `ModifierOwnershipTransfer` (retargeting promotion), `ModifierReplayOverlay` (absolute context walk, pose path check), key re-prefix helper next to `ModifierKeyframePaths` |
| UI (timeline) | `ModifierTrackListModel` (regions), new region classes, `ModifierKeyframeSheetBuilder`, `ModifierTrackDragProcessor`, `UIModifiersTimelineView` (wiring only), `ModifierTimelineHost` implementations (film replay, animation state) |
| UI (menu / panel) | context-menu entry, nested picker reuse of `UIFormTreeSelector`, `ModifierOwnershipUi` (remove / promote), `UIModifierPanel` scope availability for nested owners |
| Resources | `UIKeys.java`, `en_us.json`, `es_es.json` |
| Docs | this file, `how-to-modifier-limb-scope.md`, `bbs-3.0-modifiers-and-variables.md` ownership section, README |

More than 5 files: architecturally significant. Blast radius: film replay and state timelines, promotion/removal flow, context bindings in film (Ph4).

---

## 5. Implementation phases

One phase per request; each compiles with `./gradlew compileClientJava` and is checked in game before the next. "Reasoning" is the suggested model effort.

| Phase | Reasoning | Content | Check in game |
|-------|-----------|---------|---------------|
| **Ph0** ✅ | **High** | Region model in `ModifierTrackListModel` + discovery; nested groups on the timeline (read-only: show, fold, keys editable, no drag or add yet). Film replay and state hosts. | A body-part Shake created in the form editor appears in its own group; its keys play back; root and context tracks unchanged. |
| **Ph1** ✅ | **High** | Drag inside a group and refusal across groups; tree-wide unique ids (create, duplicate, paste, copy); order fingerprint and undo. | Reorder inside a group; cross-group drag refused; root ↔ context drag still works; duplicate form keeps ids unique. |
| **Ph2** ✅ | **Medium** | "Add to a body part…" menu + picker, creation in the nested stack, Form and Limb scopes. Strings en/es. | Menu hidden without body parts; modifier created on the chosen part; Limbs selector rooted at that part. |
| **Ph2b** ✅ | **High** | **Stable body-part ids, before Ph3.** New persistent id on `BodyPart` (e.g. `uid`): generated on creation, saved in the form data, kept on move and remove, regenerated on paste / duplicate (like modifier ids). Files without it get ids on load. Switch every consumer that uses the position id: Limb targets and `targets/` / `phase/limb/` keys, region fold keys, `FilmModifierPlayback#findNestedSource`, `ModifierHostChain`. `UIBoneTreeList#formNodes` keeps the position id on purpose: its paths are matched against position-based property paths. Property paths of Replay bindings keep positions. | Remove or reorder a body part: other parts keep their id and their modifier targets, keys and timeline groups; copy / paste gives a new id; old files load. |
| **Ph3** ✅ | **High** | Promotion on remove with retargeting (Form/Limb) and key re-prefixing; notification; no-keys delete. | Remove a keyed nested Shake: it moves to context, moves the same bones, keys keep working; unkeyed one just disappears. |
| **Ph4** ✅ | **High** | Context property overlays absolute from the root; pose-binding path check. Behaviour-change note in docs. | Context binding on the root no longer moves same-named nested properties; existing root bindings unchanged. |
| **Ph4b** ✅ | **Medium–high** | **Stable Replay-binding paths (level 1), before Ph5.** Helper that converts between positional property paths and stable ones (body-part segments as persistent ids), used by every `targetPath` consumer; new bindings store stable paths; old positional ones still resolve. Includes the pose-binding path format. | Create a property binding on a body part, remove / reorder other parts: the binding keeps its part; open an older film: bindings still resolve. |
| **Ph5** ✅ | **High** | Replay scope for body-part modifiers (FORM_VALUE + POSE_TRACK, no NUMERIC_TRACK); promotion retargets binding paths by prefixing the id chain (needs Ph4b). | Nested Replay Shake works keyed; promote keeps the same effect on the same property. |
| **Ph6b** ✅ | **Medium** | **Re-link orphans** (after Ph4b and Ph5, reuses their path rewriting). Limbs: context action on a red row (and a bulk variant) to replace its prefix with the form picked in the tree, renaming the matching `targets/<id>` and `phase/limb/<id>` keys; only ids whose bone / `self` exists on the new part are rewritten. Replay: "Choose again" on an unresolved binding row, reusing the property selector and swapping the prefix. | Delete a body part, add an identical one, re-link: targets, keys and bindings follow; ones whose names differ stay red. |
| **Ph6** ✅ | **Low–medium** | Docs, strings, edge cases (empty regions, removed parts, states host parity), mark phases ✅. | Full pass on replay and animation-state timelines, with and without shaders. |

---

## 6. Risks and alternatives

- **Promotion rewrite** (Ph3, Ph5) is the most delicate: wrong re-keying would silently lose animation. Test with both Form and Limb targets and with phase extras.
- **Behaviour change** in Ph4: any film that relied on context bindings reaching same-named nested properties needs explicit paths.
- **Order on promotion** (D9) can alter the result slightly; documented.
- **Entity-channel bindings** do nothing in nested stacks (runtime reads only root + context), so they are not offered.
- **Performance:** the timeline rebuilds regions when the part structure changes; entries are allocated per call today, so cache by structure fingerprint.
- **Rejected:** grouping nested tracks under a "parent" track of the same type (order semantics are per host, the parent type may not exist); moving only keys into the root stack without retargeting; a single flat list interleaving all hosts.

---

## 7. Unverified assumptions (check during implementation)

- That the animation-state host builds its tracks through the same `ModifierKeyframeSheetBuilder` path (the view is shared; the state stack and form binding may differ).
- Whether `ModifierOwnershipTransfer` can be generalised for a nested source stack without touching the form-mirror promotion tests in game.
- How the form editor keeps nested stacks and instance ids when forms are duplicated or pasted (needed for D6).
- Whether context bindings reaching nested properties by name is relied on by existing films (Ph4).
