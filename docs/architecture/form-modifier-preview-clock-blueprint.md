# Form editor — modifier preview clock (play / pause / restart)

> **Status:** **Done** — decisions locked (product answers 2026-10-17); Ph0–Ph3 and Ph5 landed and verified in game (play/pause, restart icon, both trackpads, smooth playback, scrub bar, child body parts, layout with several modifiers, state editor and film playback unchanged). Ph4 partial by design: en/es strings only; other languages fall back to English.  
> **Related:** [modifiers-core-blueprint.md](modifiers-core-blueprint.md),  
> [modifiers-shake-phase-blueprint.md](modifiers-shake-phase-blueprint.md),  
> [bbs-3.0-modifiers-and-variables.md](bbs-3.0-modifiers-and-variables.md)

---

## 1. Problem

In the offline form editor, modifier animation is driven by the continuous UI clock:

```text
UIFormEditor.preFormRender  →  formTick = tick + context.getTransition()
                            →  form.modifierPlayback.set(FORM_DEFAULTS, null, formTick)
```

A Shake modifier therefore moves all the time while the form editor preview is visible. Authors cannot inspect the rest pose, step through a wave, or restart it.

The goal is a session-only preview clock with play/pause, restart, a scrub timeline, and an editable real tick. The clock must not change saved form data and must not affect film or animation-state playback.

---

## 2. Product decisions (locked)

| Topic | Decision |
|-------|----------|
| Scope | Offline form editor preview only (`UIFormEditor`, offline branch). Film and animation-state playback are unchanged. |
| Persistence | **Session only.** Never serialized to `Form`, `Replay`, `AnimationState` or any file. |
| Lifetime | Reset each time the form editor is opened (`UIFormEditor.edit`) and closed (`UIFormEditor.finish`), through `resetPreviewClock()`. Body-part switches inside one session keep the clock. |
| Unit | **Ticks.** |
| Default state | **Paused**, at tick `0`. Shake is at its rest pose until play is pressed. |
| Shake while paused | Frozen at the current tick. The displacement reached at pause time is kept (no snap back to the stored form transform). |
| Shake source | Driven by the **real tick**. The real tick is the time the shake uses. |
| Visual window | Length configurable through a trackpad, default **1200 ticks**. The scrub timeline spans `0…window`. |
| Past the window | The **scrub playhead** stops at the window end and does not restart. The **real tick** keeps counting, and the shake keeps moving with it. |
| Real tick editing | Editable through its own trackpad. It is shown even when it is past the window. |
| Restart | Sets the real tick to `0`. Keeps the current play/pause state. |
| Drag on timeline | Dragging pauses the clock. |
| Editor of animation states | Unchanged. It keeps its own timeline and playhead, and the new clock is not used there. |
| Other previews | Unchanged (`UIFormRenderer`, particles, and other preview clocks keep their current behaviour). |
| Child forms | Verified in code: nested body-part forms without an explicit frame fall back to `clientTick()` (world time), so they were not controlled by the clock. Included: `UIFormEditor.armPreviewTree` arms the form and every nested body-part form with the clock tick; the editor-states branch clears nested frames so they keep their previous `clientTick()` behaviour. |
| Languages | `en_us` and `es_es` in this change, per the user's exception. Other languages fall back to English (see `project-translation-fallback` memory). |

---

## 3. Runtime contract

### 3.1 Clock

```text
ModifierPreviewClock (domain, pure Java)
  playing : boolean        default false
  time    : float          ticks, default 0
  window  : float          default 1200

  advance(delta)          if playing: time = max(0, time + clamp(delta, -MAX_DELTA, MAX_DELTA))
  play() / pause() / toggle()
  restart()               time = 0, playing unchanged
  setTime(value)          time = max(0, value)
  setWindow(value)        window = max(1, value)
  visibleTime()           min(time, window)   // what the scrub playhead shows
```

`MAX_DELTA` (100 ticks, about 5 s) bounds a single step so a stalled window cannot jump the animation by minutes. Deltas may be negative. Clamping negative deltas to 0 and capping every step at 5 ticks were both tried and both lost time during render hitches. The delta now comes from wall-clock time (see §3.2).

### 3.2 Frame hook

In the offline branch of `UIFormEditor.preFormRender` (currently around line 840):

```text
now = System.nanoTime()
delta = (now - previousNanos) / NANOS_PER_TICK     // 50 ms per tick, i.e. 20 ticks/s
previousNanos = now
clock.advance(delta)
formTick = clock.getTime()
```

When the clock is paused, `advance` changes nothing, so the shake holds its pose. The previous timestamp is still updated every call, so resuming does not produce a jump.

The delta comes from wall-clock time, not from `context.getTick() + context.getTransition()`. Measured in game: while the form editor is open, `context.getTransition()` stayed at a constant value (0.94 over 524 playing frames), so the UI tick only advanced in whole ticks about every 53 ms, and the shake stepped at 20 Hz on a 60 fps render. The same frozen transition affected the previous absolute `tick + transition` formula, which is why the motion looked choppy before the clock too. The wall-clock delta gives continuous motion at render rate and the 20 ticks/s Minecraft speed (measured: about 0.27 ticks per 13 ms frame).

### 3.3 What each control changes

| Control | Changes |
|---------|---------|
| Play / pause | `playing` |
| Restart | `time = 0`, `playing` unchanged |
| Scrub timeline | `time` (drag pauses playback) |
| Window trackpad | `window` |
| Real tick trackpad | `time` (editable even past the window) |

---

## 4. Architecture

| Class | Layer | Responsibility |
|-------|-------|----------------|
| `ModifierPreviewClock` | Domain (`main/.../modifiers/runtime`) | Holds state and time arithmetic. No Minecraft imports. No static mutable state. |
| `UIModifierPreviewControls` | Adapter (`client/.../modifiers/ui/stack`) | Row with play/pause, restart, real-tick trackpad and window trackpad. Reads and writes the clock. |
| `UIModifierPreviewTimeline` | Adapter (`client/.../modifiers/ui/stack`) | Minimal scrub bar over `0…window`, showing `visibleTime()`. Dragging pauses the clock. |
| `UIFormEditor` | Adapter | Owns the clock instance, advances it in `preFormRender`, and passes `clock.getTime()` to the offline branch. |
| `UIModifiersFormPanel` | Adapter | Receives the clock through a setter, as it does for other shared state. |
| `UIModifierStackPanel` | Adapter | Mounts the controls and the timeline directly below `listZone`. |

The clock is owned by `UIFormEditor`. It is never stored in `Form`, so it cannot reach serialization.

---

## 5. Serialization guarantee

1. The clock is UI-owned state, not a `Value`, and is not registered on `Form`.
2. The only data that reaches the form is `modifierPlayback`, a transient frame documented as never serialized (`ModifierPlaybackFrame`, `Form.java` line 77).
3. Implementation must confirm that no `Value*`, `add(...)` or `register` call refers to the clock.
4. The clock uses no static state.

---

## 6. UI layout

Order inside the modifiers panel, top to bottom:

1. Add / Remove row (existing).
2. Modifier list (`listZone`, existing).
3. **Preview controls (new), two rows:**
   - Row 1: play/pause, restart, scrub bar (`0…window`, playhead at `visibleTime()`, primary UI colour), then the window length trackpad with a "Limit:" / "Límite:" label in front.
   - Row 2: "Real tick:" / "Tick real:" label, then the real-tick trackpad across the full width.
4. Selected modifier inspector (existing).

Icons: `Icons.PLAY`, `Icons.PAUSE`, `Icons.REFRESH` for restart. `REFRESH` is provisional and must be checked in game.

Tooltips: play/pause reuses the existing "Play/pause" key; restart and window length have tooltips (window length says it is in ticks). The real-tick trackpad has no tooltip: its visible label replaces it. New label keys `preview.tick_label` and `preview.window_label` in `en_us` and `es_es`.

---

## 7. Phases

| Phase | Scope | Done when |
|-------|-------|-----------|
| ✅ **Ph0** | Domain: `ModifierPreviewClock` with its arithmetic | Compiles with no Minecraft imports. Fields and methods match §3.1. Landed in `main/.../modifiers/runtime/ModifierPreviewClock.java`. |
| ✅ **Ph1** | Frame hook in `UIFormEditor.preFormRender` (offline branch) | Shake is still when paused, moves with the real tick when playing, and film/state playback is unchanged. Landed in `UIFormEditor` (clock field, delta advance in the offline branch). The client starts and runs; the rest pose and moving-while-playing are not yet verified in game (checked in Ph5). |
| ✅ **Ph2** | Preview row: `UIModifierPreviewControls` (play/pause, restart, both trackpads) | Controls update the clock and the shake reacts in the preview. Landed in `modifiers/ui/stack/UIModifierPreviewControls.java`, mounted by `UIModifierStackPanel` under the list; the clock reaches it from `UIModifiersFormPanel.startEdit`. In-game check passed (play, pause, restart, both trackpads). Choppy-playback fix: the clock advances with wall-clock time at 20 ticks/s (see §3.2; the UI transition is frozen while the editor is open, measured). Both trackpads display integers and are rewritten only when the displayed integer changes or they are not focused. The clock keeps its float time. Verified in game: smooth motion. |
| ✅ **Ph3** | Scrub timeline: `UIModifierPreviewTimeline` | Dragging moves the playhead within the window, pauses playback, and the playhead stops at the window end while the real tick keeps counting. Landed in `modifiers/ui/stack/UIModifierPreviewTimeline.java` under the preview row. Click or drag pauses the clock and seeks within `0…window`; the playhead uses `visibleTime()`. In-game check pending. |
| 🟨 **Ph4** (partial, landed with Ph2) | Strings in `en_us` and `es_es` | Three new keys (`modifiers.preview.restart`, `.tick`, `.window`). Play/pause reuses the existing `bbs.ui.camera.editor.keys.editor.plause` ("Play/pause"), so no fifth key. Other languages fall back to English by design. `organize_lang` not run (its parity reference is the legacy `src/main` file). |
| ✅ **Ph5** | Verification (§8) | Verified in game: rest pose and freeze on pause, play/pause/restart (restart icon included) and both trackpads, smooth playback, scrub bar and window end, child body parts, layout with several modifiers, state editor and film playback unchanged. |

Each phase must compile with `./gradlew compileClientJava`, and the final state must pass `./gradlew runClient`.

---

## 8. Verification and open items

**Verify in code (Ph0–Ph1):**
- That `Form.modifierPlayback` has no serialization path.
- Child forms: resolved (see the Child forms row in §2). In game, check a body part with a Shake modifier: still when paused, moving with the root when playing.
- That the state editor and film playback do not call the new hook. (Checked in code: the hook is only in the offline branch of `preFormRender`; the state editor clears nested frames and keeps its own timeline.)

**Verify in game (Ph5):**
- Rest pose when paused, frozen displacement after pausing, and the restart icon.
- Scrub behaviour at the window end, and the real tick past the window.
- Layout with one modifier and with many (the row must not overlap the inspector).

**Decided in Ph3:**
- After releasing the scrub playhead, playback stays paused (no automatic resume).

**Open:**
- None.

---

## 9. Out of scope

- Persisting the preview time or the window length.
- Changing film, animation-state or other preview playback.
- Keyframing the preview clock.
