# Add-binding pick UX (film) — P1→P4 plan

Preserves the approved blueprint for replacing the temporary sheet-name list picker with the 2.2-style flow: centered overlay → category → Channels tip/pick → restore Modifiers. Bindings use `UISection` chrome.

**Related:** [modifiers-replay-properties-scope-blueprint.md](modifiers-replay-properties-scope-blueprint.md) §5.3 / R2 · [how-to-modifier-replay-properties.md](how-to-modifier-replay-properties.md)

---

## Goal

Film **Add binding…** must:

1. Open a **centered 2-step overlay** (timeline family → Replay category).
2. Focus the **Channels** dock tab, apply the chosen category, show the interaction tip.
3. Let the user **click a dope-sheet track** (no name list as the primary path).
4. On pick or Esc: restore prior dock tab, prior Channels category, and Modifiers inspector ownership.
5. Render each Replay binding as a **`UISection`**.

Form **Properties** keeps the value list picker (no dock).

---

## Closed decisions

| Topic | Decision |
|-------|----------|
| Menu | Centered `UIOverlay` wizard (not classic context menu) |
| Dock | Prefer `activateDockStackTab` to Channels; no live `copyWithInsertStackAt` for v1 |
| Category | Ephemeral for the pick session; restore previous category on pick/Esc |
| Chrome | Each binding = one `UISection` |
| Variables | Stub family entry (“coming soon”), disabled |
| Name list | Removed as film primary path |

---

## Phases

| Phase | Deliverable | Status |
|-------|-------------|--------|
| **P1** | Overlay wizard: family (Channels) + Variables stub → category step | Done |
| **P2** | After category: tip + `ModifierTrackPickInteraction`; remove film name list | Done |
| **P3** | Snapshot/restore dock tab + category + Modifiers inspector | Done |
| **P4** | `UIModifierReplayBindingRow` extends `UISection` | Done |

---

## Architecture

```
UIModifierPanel.beginAddBinding()
  └─ ModifierReplayBindingPickLauncher.launch(modifier, after, before)
       └─ ModifierReplayBindingPickSession
            ├─ UIModifierReplayBindingPickWizard (P1)
            ├─ activateChannels + setCategory + trackPick.begin (P2/P3)
            └─ onEnded → restore snapshot (P3)
```

| Type | Role |
|------|------|
| `ModifierReplayBindingPickHost` | Film dock / category / pick surface |
| `ModifierReplayBindingPickSession` | Snapshot protocol + wizard → pick orchestration |
| `UIModifierReplayBindingPickWizard` | 2-step centered overlay |
| `ModifierTrackPickInteraction` + `UIModifierTrackPickOverlay` | Existing click-to-pick + tip (unchanged Esc) |

### Snapshot fields

- Active timeline tab id (`modifiersTimeline` or `replayTimeline`)
- `UIReplaysEditor.ReplayCategory` at enter

Restore order: category first (cheap), then `activateDockStackTab` back to snapshot tab so `FilmEditorModeController` reassigns inspector ownership.

---

## Out of scope

- Real Variables timeline (P5 later)
- Block K full toolbar / channel-id typing
- Camera-clip modifiers

---

## Interaction mode completion (post-P4)

Follow-ups vs 2.2 `TimelineInteractionHints` / `UIInteractionModeOverlay`:

- Graph left-click → `UIKeyframes.tryTrackPick` before select/insert
- Pulse: 1200 ms period; eligible 0–0.25 alpha, hover 0.1–0.5 (`ModifierTrackPickVisuals`)
- Hint card bottom-left of Channels timeline (not a separate invisible UIElement)
- Esc / RMB cancel on `UIKeyframes` + `UIFilmPanel.subKeyPressed` (before dashboard close)

Still out of scope: full Block K timeline toolbar port.

## Verification

- [ ] Add binding → family → category → Channels focused with tip + pulsing tracks
- [ ] Click eligible track (graph or label) → binding added → Modifiers + category restored
- [ ] Esc / Cancel → same restore, no binding
- [ ] Closing wizard before category → no dock mutation
- [ ] Binding rows fold as `UISection`; scroll reflows
- [ ] Form Properties **Add value…** unchanged
- [ ] Locales parity for new keys
- [ ] `python tools/organize_imports.py` on touched Java
- [ ] `./gradlew runClient` smoke
