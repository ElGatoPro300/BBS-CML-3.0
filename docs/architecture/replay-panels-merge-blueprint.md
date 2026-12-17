# Merged Actors + Properties panel — blueprint

> **Status:** Blueprint signed off in conversation. **M0 ✅ (setting + 22 languages, inert; in-game check pending)**, **M1 ✅ (domain placement memory; pure check passes)**, **M2 ✅ (normalization honors merged mode; pure check passes)**, **M3 ✅ (merged panel mounts at startup; compiled, in-game check pending)**, **M4 ✅ (live toggle; compiled, in-game check pending)**, **M5 ✅ (docs and automated checks; the in-game smoke below is the developer's to run)**. All phases landed. Phases **M0–M5**. Implement **one phase per request**, stop, wait for commit / in-game verification, and mark ✅ here before the next one.
> Related: [shared-dock.md](shared-dock.md), [film-shell.md](film-shell.md), [film-replays-alignment-plan.md](film-replays-alignment-plan.md).
> Functional spec (2.2, **spec only, never copy**): `UIFilmPanel` (`separate_replay_properties_panel`, `migrateReplaysPropertiesPanel`, `syncReplaysPropertiesLayoutMode`) and `UIReplaysOverlayPanel.setPropertiesExternal` in [BBS-CML-EDITION](https://github.com/ElGatoPro300/BBS-CML-EDITION).

## 1. Problem

The film editor docks **Actors** (`replaysList`) and **Properties** (`replayProps`) as two independent panels. In 2.2 the user could embed the properties inside the replays panel, so both lived in one window (list on top, properties below). 3.0 only offers the separate form. This blueprint adds an **opt-in setting** (off by default) that merges them into one panel, **without** breaking layouts, presets, layout undo or hidden panels.

## 2. How 2.2 does it (what to learn, what not to copy)

- A boolean `separate_replay_properties_panel` (default `true` there). When off, `UIReplaysOverlayPanel.setPropertiesExternal(false)` re-parents the properties elements **into** the replays panel (list on top, resizer, properties below). When on, the properties get their own dock leaf (`replaysPropertiesPanel`).
- Elements are always `removeFromParent()`-ed before being re-added: the UI framework does not detach them, and a leftover parent keeps rendering and hit-testing.
- 2.2 keeps the leaf in the saved tree and merely hides it. **3.0 cannot**: `EditorLayoutApplier` computes a cell for every leaf, so an unmounted leaf would leave an empty hole. 3.0 must remove the leaf and remember where it was (decision D-M2).
- Do **not** port 2.2's 9000-line `UIFilmPanel` plumbing, floating-window handling or legacy preset migrations. 3.0 already has `FilmDockRequiredPanels`, `FilmLayoutController` and `FilmDockLayout`.

## 3. Current 3.0 facts (verified in code)

| Fact | Where |
|------|-------|
| Panel ids `replaysList`, `replayProps`; both mounted as children of the workspace | `FilmWorkspace.mount()`, `UIFilmPanel.panelById` (lines ~214–215) |
| Default layout: `replayProps` **above** `replaysList` in a vertical splitter (0.38) | `EditorLayoutNode.defaultFilmLayout()` |
| Tree normalization: renames, drops unknown ids, removes hidden ids, re-adds missing ones next to an anchor (`replayProps` → top of `replaysList`; anchor missing → first panel by sorted id) | `FilmDockRequiredPanels.ensure()` / `add()` |
| `KNOWN_PANELS` whitelist (unknown ids are stripped) | `FilmDockRequiredPanels` |
| Show/hide a panel, preset apply, reset all go through `ensure()`; menu lists every key of `getDockPanels()` | `FilmLayoutController` (`setVisible`, `applyPreset`, `reset`, `fillPanelsMenu`) |
| Layout undo snapshot = stored root + hidden set | `DockLayoutSnapshot` |
| Visibility of every `panelById` entry is overwritten from "is it the active tab of a stack" | `FilmTabVisibilityCoordinator.updateTabVisibility()` |
| Click focus iterates `panelById` | `FilmWorkspace.childrenMouseClicked()` |
| Hidden ids persisted per layout id; free-form float map `splitSizes` already persisted | `ValueEditorLayout` (`hiddenByLayout`, `getSplitSize` / `setSplitSize`) |
| Editor category settings (`builder.category("editor")`) | `BBSSettings` ~line 592 |
| UI strings live in client resources, 22 languages | `src/client/resources/assets/bbs/assets/strings/*.json` |

## 4. Decisions

| # | Decision |
|---|----------|
| D-M1 | **Setting:** `editor.merge_replay_properties` (`BBSSettings.editorMergeReplayProperties`, `ValueBoolean`, default **false**). Label + comment localized in all 22 languages. Lives in the **Editor** category. |
| D-M2 | **Restore position.** On merge, record where `replayProps` sat as a relative placement `{anchorPanelId, edge | STACK, ratio}` and persist it. On unmerge, re-insert it at that placement. Relative, not a full-tree snapshot, so edits the user made while merged survive. Fallback when the anchor no longer exists: below `replaysList` (list on top, properties under it). |
| D-M3 | **Divider persistence.** The internal list/properties divider ratio is stored with `ValueEditorLayout.setSplitSize("film.replays.merged")`, so it survives restarts (2.2 persisted its height too). |
| D-M4 | **Merged panel identity.** It keeps the id `replaysList` and the label Actors. `replayProps` stops being a dock panel while merged: absent from the tree, from `getDockPanels()`, from `KNOWN_PANELS` handling in `ensure()`, and from the Windows menu. |
| D-M5 | **Hidden state is preserved, not consumed.** `replayProps` stays in the persisted hidden set across merge/unmerge; the merged mode just ignores it. Hiding the merged panel hides `replaysList` (both at once). Un-merging restores the exact previous visibility of each. |
| D-M6 | **Internal order** inside the merged panel is always list on top, properties below, regardless of the tree. |
| D-M7 | **Scope:** film editor only. Particles / model settings docks are untouched. |
| D-M8 | **Not in Settings UI only:** the toggle takes effect live (no restart). (No layout-undo step: see M4, deviation.) |

## 5. Architecture (3.0 rules)

- **Domain** (`src/main/java`, pure Java, zero `net.minecraft.*`): `EditorLayoutNode` gets the placement helpers (`describePlacement`, `copyWithPlacement`); `ValueEditorLayout` persists the placement record. These are testable without the client.
- **Client**: a thin composite element (list on top, divider, properties below) owned by the film dock layer; `FilmDockRequiredPanels` / `FilmLayoutController` learn the `merged` flag; `UIFilmPanel` only wires. No new splitter engine, no new god methods in `UIFilmPanel` (it is already over its soft limit: add classes, not lines).
- Zero mutable global state: the placement and divider ratio live in `ValueEditorLayout`, not in statics.

## 6. Phases (with difficulty for AI agents)

Legend — **Difficulty:** 🟢 low · 🟡 medium · 🔴 high. **Suggested model power:** the lightest model that can do it safely.

### M0 — Setting and localization · 🟢 ✅

- Add `editorMergeReplayProperties` (default `false`) under the editor category with key `merge_replay_properties`.
- Add `bbs.config.editor.merge_replay_properties` and `...-comment` in **all 22** language files, reviewed in the target language (native script, terminology). No English copies.
- Run `python tools/organize_lang.py --parity`, validate JSON, `python tools/organize_imports.py`.
- **No behavior yet**: the setting exists and is inert.
- **Why easy:** one field + strings. **Where it goes wrong:** copying English into non-English files, or inventing a key outside `bbs.config.editor.*`. Re-read the AGENTS.md localization rule first.
- Model: small/fast is enough; the translations deserve a human glance.
- Done when: setting visible in Settings → Editor, parity script clean, game starts.

### M1 — Domain: placement memory · 🟡 ✅

- In `EditorLayoutNode`, add pure helpers:
  - `describePlacement(root, panelId)` → `{anchorId, edge or STACK, ratio}` or `null`. Anchor = the first leaf of the sibling subtree (prefer `replaysList` when it is inside it). A stack mate gives `STACK`.
  - `copyWithPlacement(root, panelId, placement, fallbackAnchorId)` → inserts at the placement; if the anchor is missing, inserts below `fallbackAnchorId` (list on top).
- Persist the placement in `ValueEditorLayout` (`toData` / `fromData`, bump nothing if additive; unknown data must still load).
- **Reasoning:** the tree is immutable and split by identity of subtrees; the helpers must not mutate `splitters` shared by `getFilmSplitters()` (it caches by identity, so every setter that changes the root must go through `setFilmLayoutRoot`).
- **Hard parts:** the sibling can be a splitter (choose a stable leaf), a stack, or the whole remaining tree; the removed leaf's parent splitter disappears on removal, so `describePlacement` must run **before** removal. Edge/ratio math for "dropped first vs second" is easy to invert: reuse the conventions of `copyWithInsertSplitAt` (`EDGE_TOP`/`EDGE_LEFT` put the dropped panel first).
- **Landed as:** `PanelPlacement` (new pure class in `settings.values.ui`, so `EditorLayoutNode` does not grow past its soft limit): `describe(root, id)`, `apply(root, id, placement, fallbackAnchorId)`, `leafIds(node)`, `toData` / `fromData`. The placement records the **whole former neighbour block** (`anchorIds`, its leaves in reading order), the edge, the splitter ratio and, for stack tabs, which side of the anchor tab it was on. Restore wraps the block that still has exactly those leaves; if the user rearranged it, it wraps the block of the first surviving neighbour; with none left it goes below the fallback anchor, then below the first panel. `ValueEditorLayout` persists placements under `placements` keyed `layoutId/panelId` (`getPlacement` / `setPlacement`; absent data loads as before).
- Check: `tools/checks/PanelPlacementCheck.java` (since removed) (run with the compiled `build/classes/java/main` on the classpath; prints `PASS`).
- Model: mid-tier, careful. Add a small `tools/checks/...Check.java` style self-check (like `SelectionCatalogCheck`) since there is no test suite: round-trip placement for default layout, stack, missing anchor.
- Done when: pure checks pass; no client files changed.

### M2 — Normalization honors `merged` · 🔴 ✅

- `FilmDockRequiredPanels.ensure(root, hidden, merged)`: when merged, **remove** `replayProps` from the tree and never re-add it; when not merged, behave exactly as today.
- `FilmLayoutController`: pass the setting into every `ensure()` call (`ensurePanels`, `setVisible`, `applyPreset`, `reset`) and into layout-undo restore. `fillPanelsMenu` must skip `replayProps` while merged.
- `UIFilmPanel.getDockPanels()` (or the map it exposes) must not expose `replayProps` while merged (see M3 for the element itself).
- **Reasoning:** this is the single choke point for every layout source (stored tree, preset, undo snapshot, reset, drag/drop result). If any source bypasses `ensure()`, a stale `replayProps` leaf reappears and the dock draws an empty cell. Grep every call site of `setFilmLayoutRoot`, `ensureRequiredPanels` and `DockLayoutSnapshot` consumers before editing.
- **Hard parts:** presets saved in the other mode (contain / lack `replayProps`); layout-undo across a mode change; `reset()` must still produce the default layout (which includes `replayProps`) in separate mode and its merged equivalent otherwise.
- **Landed as:** every layout source already ends in `FilmDockLayout.setup()` → `host.ensureRequiredPanels()`, so `ensure()` is the single choke point (stored tree, preset, layout undo, reset, panel menu all verified by reading the call sites). `FilmDockRequiredPanels.ensure(root, hidden, merged, replayPropsPlacement)` (class and method now `public` so the pure check can reach them): while merged it strips `replayProps` (a lone-`replayProps` layout becomes `replaysList`) and never re-adds it; otherwise it behaves as before, except that a remembered placement is used to put `replayProps` back (`PanelPlacement.apply`, falling back below the list). `FilmLayoutController.ensure()` wraps it: it records the placement from the tree **before** stripping (only when it changed, to avoid writing on every setup) and forgets it once `replayProps` is back in the tree. `fillPanelsMenu` and the preset "all hidden" guard use `availablePanelIds()`, which omits `replayProps` while merged. `getDockPanels()` still returns the element (M3 owns its lifecycle).
- Check: `tools/checks/FilmMergedLayoutCheck.java` (since removed) (classpath: `build/classes/java/main` and `build/classes/java/client`).
- Model: strongest available. Many call sites, easy to miss one.
- Done when: switching the flag in code (temporary) and loading a layout either way never leaves a hole or a ghost tab.

### M3 — Composite panel UI · 🔴 ✅

- New client class (e.g. `ui.film.replays.UIReplayPanelsMerged`) hosting `replaysList` (top), a divider and `replayProperties` (bottom). Divider ratio persisted via `setSplitSize` (D-M3); clamp so neither section collapses below a minimum height.
- `FilmWorkspace.mount()` / the merge toggle re-parent the two elements: always `removeFromParent()` before `add()` (2.2 lesson). Exactly one parent at any time.
- Remove `replayProps` from `panelById` while merged and re-insert it when unmerged, so `FilmTabVisibilityCoordinator` (which overwrites visibility of everything in `panelById`) and `FilmWorkspace.childrenMouseClicked` never treat the embedded element as an independent panel. The composite (still registered as `replaysList`) is the thing the dock shows/hides.
- Preserve `refreshEditPanelOffset()` behavior of both children.
- **Hard parts:** input routing (clicks must reach the property widgets, not the list), focus (`editorModes.focusPanel("replaysList")`), tooltips/dropdown overlays opened from properties while the divider is dragged, and resize order (resize the composite, then children).
- **Landed as:** `ui.film.replays.UIReplayPanelsMerged` hosts the existing `replaysList` (top), a `UIDraggable` divider and `replayProperties` (bottom). Section sizes come from the persisted ratio (`ValueEditorLayout.setSplitSize("film.replays.merged")`, default 0.55, saved when the drag ends) and are clamped to 80 px per section in `afterResizeApplied()`, once the real height is known. `release()` detaches both and clears their flex. `FilmWorkspace.mergeReplayPanels()` / `splitReplayPanels()` do the re-parenting (always `removeFromParent()` first) and rebuild `panelById` keeping the order of the other entries: merged registers the composite under `replaysList` and drops `replayProps`; split restores both. `mount()` merges when `FilmLayoutController.isReplayPropertiesMerged()` (now static) is true. The dock, `FilmTabVisibilityCoordinator` and click focus only see the composite, so the embedded Properties is never hidden or focused as a panel of its own.
- Not done here (M4): flipping the setting live; until then it needs a game restart.
- Model: strongest; UI geometry + element lifecycle.
- Done when: forced-merged build shows list over properties, divider drags and persists, no input leakage.

### M4 — Live toggle transitions · 🔴 ✅

- Setting listener → `FilmLayoutController` transition, as **one** layout-undo step:
  - **Merge:** compute placement of `replayProps` (`describePlacement`) and store it; remove the leaf; swap `panelById`; rebuild.
  - **Unmerge:** re-insert via `copyWithPlacement` (fallback below the list); restore `panelById`; rebuild.
- Hidden semantics (D-M5): do not touch `hiddenByLayout` entries on toggle; `ensure()` consults `merged` before `hidden`.
- Matrix to handle explicitly:
  - merge while `replayProps` hidden → stays hidden state preserved; unmerge → still hidden.
  - merge while `replaysList` hidden → merged panel hidden; unmerge → list hidden, properties as before.
  - `replayProps` was a tab in a stack with other panels → placement `STACK`, restored as a tab.
  - merge twice in a row (toggle spam) → placement not overwritten by a layout that no longer contains `replayProps`.
  - editing the layout while merged (drag, split) then unmerge → placement relative to the anchor still valid; anchor gone → fallback.
  - layout locked/unlocked during the transition.
- **Reasoning:** most bugs are ordering bugs: record the placement **before** removing the leaf, apply `ensure()` **after** the setting and hidden set are final, and call `dock.setup(false)` once.
- **Landed as:** `UIFilmPanel` registers a `postCallback` on `BBSSettings.editorMergeReplayProperties` that calls `FilmLayoutController.applyReplayPanelsMode(workspace)` (guarded so a callback left by a discarded dashboard does nothing). It is a no-op when the mounted state already matches the setting, so toggle spam is harmless. **Merge:** `ensure()` records the placement from the current tree and strips the leaf, then `workspace.mergeReplayPanels()`, then the drag handle of `replayProps` is unregistered. **Unmerge:** `workspace.splitReplayPanels()` first (so the restored leaf has an element), the handle is registered again, then `ensure()` re-inserts the leaf from the stored placement (and forgets it). Both end in `refresh()` (`dock.setup(false)` + resize). Hidden ids are never touched.
- **Deviation from D-M8:** no layout-undo step is pushed. The setting is not part of the layout, so an undo to a tree from the other mode would just be normalized back by `ensure()` and look like a dead step; the transition is reversed by flipping the setting, which restores the position.
- Model: strongest; state machine + persistence.
- Done when: the whole matrix above behaves; Ctrl+Alt+Z undoes the transition in one step; restarting the game keeps both the setting and the restored placement.

### M5 — Verification and docs · 🟢 ✅

- **Automated (re-run at closure, all pass):** `compileClientJava`; `organize_lang.py --check` and `--parity` (22 languages); `tools/checks/PanelPlacementCheck.java` (since removed); `tools/checks/FilmMergedLayoutCheck.java` (since removed).
- **In-game smoke: not run by the agent** (no UI access). Record results here when done:
- In-game smoke (record results here): toggle on/off with default layout; custom drag layouts; hidden combinations; preset save/load across modes; undo; restart; divider persistence; film opened/closed rapidly while merged.
- `shared-dock.md` has the merged-mode note and smoke line (done); this file's status is updated; add `.cursor/rules/PROJECT-STRUCTURE.mdc` entry **only if the developer asks** to document the landed subsystem.
- Model: small.

## 7. Risks

- **Skipped call site in M2** is the most likely source of ghost leaves/empty cells. Mitigation: exhaustive grep and a checklist in the PR.
- **Duplicate parent** of `replayProperties` after a toggle (renders twice or swallows clicks). Mitigation: single helper that detaches before attaching.
- **Presets from 2.2 or the other mode** containing `replayProps`. Mitigation: `ensure()` is authoritative.
- **File growth:** `UIFilmPanel` is already large. New code goes in new classes; only wiring lines in the panel.

## 8. Engineering checklist for every phase

- Read `AGENTS.md`, `FEATURE-RULES-PROTOCOL` / `ARCHITECTURE` rules and `shared-dock.md` before editing. Search before creating.
- Code style: braces on new lines, `this.` for instance access, no `var`, `/* */` inline comments, max ~150 lines per method.
- `python tools/organize_imports.py` after every change; `./gradlew compileClientJava` to verify compile; do not touch Gradle files.
- Localization: any new user-visible string via `UIKeys` and all 22 languages in the same change.
- One phase per request; mark ✅ in this document when verified.
