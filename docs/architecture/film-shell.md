# Film shell

Orientation for the film editor after Waves F0–F6: `UIFilmPanel` is an **orchestrator**; sizing, modes, lifecycle, actions, tick/render, and Host wiring live in focused collaborators.

## Scope

| In | Out |
|----|-----|
| `UIFilmPanel` orchestration + `DockLayoutHost` glue | Heavy FPS / `PassPipelineExecutor` (evidence-only; Phase D hygiene D0–D7 closed) |
| Film-shell collaborators (F0–F6) + F7a–F7d peels | Per-type `UIClip*` rewrite; PROJECT-STRUCTURE Iris entry unless asked |
| Shared dock via `FilmDockLayout` | |

## F7a replays (landed)

List and editor stay orchestrators; batch math and sheet construction live in collaborators. Detail: [`film-replays-alignment-plan.md`](film-replays-alignment-plan.md).

| Metric | Approx. LOC |
|--------|-------------|
| `UIReplayList` | ~971 (was ~2240) |
| `UIReplaysEditor` | ~931 (was ~1074) |
| Process package | `ui.film.replays.process.*` |
| List CRUD | `ReplayListActions` + `ReplayCategoryController` |
| Sheets | `ReplayChannelSheetBuilder` (+ existing `ReplayBatchProcessor` / `UIReplaysEditorUtils`) |

## F7b clips timeline (landed)

`UIClipsPanel` stays thin; `UIClips` orchestrates actions / drag / paint collaborators. Detail: [`film-clips-alignment-plan.md`](film-clips-alignment-plan.md).

| Metric | Approx. LOC |
|--------|-------------|
| `UIClips` | ~1111 (was ~1919); residual Host adapters + mouse/selection |
| Actions | `ClipTimelineActions` + `ClipTimelineHost` |
| Drag / snap | `ClipTimelineDragController` + `ClipTimelineDragHost` |
| Render | `ClipTimelineRenderer` + `ClipTimelineRenderHost` (`UIClips.renderCursor` facade kept) |

## F7c actor control (landed)

`UIFilmController` orchestrates control / recording / picking / POV collaborators; onion stays on `FilmEditorController` + `UIOnionSkinContextMenu`. Detail: [`film-actor-alignment-plan.md`](film-actor-alignment-plan.md).

| Metric | Approx. LOC |
|--------|-------------|
| `UIFilmController` | ~608 (was ~1072); residual Host adapters + insertFrame / replay menu / keybind wiring |
| Actor control | `FilmActorControl` (~244) + Host |
| Recording | `FilmRecordingSession` (~234) + Host (`insertFrame` stays on controller) |
| Picking / HUD | `FilmPickingController` (~269) + Host |
| POV / camera | `FilmPovController` (~143) + Host; `OrbitFilmCameraController` kept |

## F7d Iris / Sodium + Phase D hygiene (landed)

F7d kickoff (I0–I4) plus Phase D **hygiene** D0–D7 (D6 skipped). Heavy FPS / `PassPipelineExecutor` remain evidence-only. Detail: [`iris-sodium-alignment-plan.md`](iris-sodium-alignment-plan.md) (§7).

| Piece | Outcome |
|-------|---------|
| I1 | `ShaderCurves` private registry + accessors; `BBSRendering` Iris gate docs |
| I2 | `shouldSkipFormInShadowPass` / `useIrisWorldEntityShader` |
| I3 | Hot-path notes; `PassPipelineExecutor` deferred |
| I4 | Docs close-out (no PROJECT-STRUCTURE Iris entry unless asked) |
| D0–D1 | Phase D wave plan; recolor tint via `RecolorVertexConsumer` ThreadLocal (no `BlockFormRenderer.color`) |
| D2 | `ModelFormUiPreview` / `ModelFormWorldDraw` / `ModelFormDrawPipeline`; `IrisVertexAttributes` |
| D3 | `MobPoseRenderContext`; particle invalidation via `ParticleManager` revision |
| D4 | ThreadLocal `CustomVertexConsumerProvider` layer hijack + try/finally writers |
| D5 | `MorphRenderer.setHidePlayerForFilm` session accessors |
| D6 | Skipped (bug-driven `BBSRendering` flags) |
| D7 | Hygiene close-out checklist (parity + light memory); Phase D hygiene Done |

## Layout of responsibilities

| Piece | Type | Role |
|-------|------|------|
| Orchestrator | `UIFilmPanel` | Wire collaborators; dashboard lifecycle facades; dock host; fill/data |
| Preview sizing | `FilmPreviewSizing` | Export / preview fake window math |
| Editor modes + icon bar | `FilmEditorModeController` | Camera/replay/action switch, viewport X, lock/presets chrome |
| Lifecycle + flight | `FilmLifecycleController` | open/close/appear/disappear, flight, `notifyServer` |
| Actions + menu | `FilmShellActions` | Gear menu body, in-editor dupe, rename/delete helpers |
| Keybinds | `FilmKeybindRegistrar` | Editor keybinds (+ cycle via mode controller) |
| Tick | `FilmEditorTickLogic` | Loop, flight keyframes, rewind (deduped) |
| Session | `FilmEditorUserActivity` | AFK active-time + far-camera warning |
| Tab chrome | `FilmTabVisibilityCoordinator` | Dock panel / selection visibility |
| Host adapters | `FilmPanelHostWiring` | Package-local Host impls (keeps panel thin) |
| Dock helpers | `FilmDockRequiredPanels`, `FilmRecordingMerge` | Required panels; recorder merge |
| Existing | `UIFilmPreview`, `UIFilmRecorder`, `UIFilmController`, `UIClipsPanel`, `UIReplaysEditor` | Viewport, export, gizmos, timelines |
| Replays process (F7a R1) | `ui.film.replays.process.*` + `ReplayBatchProcessor` | Process overlay peeled from `UIReplayList` |
| Replays list CRUD (F7a R3) | `ReplayListActions` + `ReplayCategoryController` + Host | Add/dupe/remove, categories, create-from overlays |
| Replays sheets (F7a R4) | `ReplayChannelSheetBuilder` | Channel / form / pose-tab sheet construction |
| Clips timeline (F7b C1) | `ClipTimelineActions` + `ClipTimelineHost` | Add/paste/cut/convert/selection helpers |
| Clips drag (F7b C2) | `ClipTimelineDragController` + Host | Grab/move/resize + snapping |
| Clips render (F7b C3) | `ClipTimelineRenderer` + Host | Timeline chrome paint |
| Actor control (F7c A1) | `FilmActorControl` + Host | Puppeteer, mouse modes/sticks, control HUD guides |
| Recording (F7c A2) | `FilmRecordingSession` + Host | Start/stop/countdown/groups + record badge |
| Picking (F7c A3) | `FilmPickingController` + Host | Stencil pick, gizmo, alt-pick, chrome HUD |
| POV (F7c A4) | `FilmPovController` + Host | POV modes, orbit menu, first/third follow |
| Iris curves (F7d I1) | `ShaderCurves` accessors + `BBSRendering` Iris gate | Private variable registry; prefer `BBSRendering.isIris*` |
| Iris shadow/world (F7d I2) | `shouldSkipFormInShadowPass` / `useIrisWorldEntityShader` | Form + ModelForm gates centralized |
| Iris FPS notes (F7d I3) | Plan §I3 (+ `code-organization` §2.4 note) | Hot paths documented; pass executor deferred |

## Size gate (F6)

| Metric | Value |
|--------|-------|
| `UIFilmPanel` LOC (post-F6) | ~969 |
| Soft target | ≤ ~800 |
| Residual | Dock host + fill/data + ctor bootstrap + thin facades (~170 over). Host boilerplate extracted; further peel is optional F6b, not shell-blocking. |

## Rules of thumb

- Do **not** grow business logic back into `UIFilmPanel` — extract or extend a collaborator.
- Gear button stays on mode controller; menu **body** on `FilmShellActions`.
- `disappear` does not send `STOP` (only `close`) — preserve that asymmetry.
- UI strings: `IKey` / `UIKeys`. Dock geometry only via `ui.dock`.
- 2.2 is a functional spec only — no monolith paste.

## Smoke

`./gradlew runClient`: open film → switch camera/replay/action → scrub/play/loop → flight on/off → gear menu (history/move/insert) → dock unlock/resize/lock → leave/re-enter panel → record/export size modes.

**Replays (F7a):** context process (normal/advanced) → list add/dupe/category/from-camera → keyframe sheets + pose tabs + sheet filter.

**Clips (F7b):** add/cut/paste/convert → drag move/resize + snap → loop region + tick markers + selection box.

**Actor (F7c):** toggle control → mouse modes / ESC → record start/stop/countdown/outside → alt-pick / gizmo → POV cycle / first–third; onion menu + editor render unchanged.

**Iris (F7d + Phase D hygiene D0–D7):** curves + shadow/world gates; recolor / ModelForm / mob pose / particles / RenderLayer hijack; film `hidePlayer` accessors; D6 skipped; D7 checklist closed. `PassPipelineExecutor` / heavy FPS still deferred (evidence-only).

## Residual (gizmo chrome)

Configurable **film gizmo toolbar** strip is still open (Block K). Shared Values/menus/`GizmoDrawMode` already landed via form track G1–G5 — film mount is plan **G7** ([`../plans/form-gizmo-toolbar-port-plan.md`](../plans/form-gizmo-toolbar-port-plan.md)); do not re-inflate `UIFilmPanel`.

## Related

- Alignment plan: [`film-shell-alignment-plan.md`](film-shell-alignment-plan.md)
- Replays (F7a): [`film-replays-alignment-plan.md`](film-replays-alignment-plan.md)
- Clips (F7b): [`film-clips-alignment-plan.md`](film-clips-alignment-plan.md)
- Actor (F7c): [`film-actor-alignment-plan.md`](film-actor-alignment-plan.md)
- Iris / Sodium (F7d): [`iris-sodium-alignment-plan.md`](iris-sodium-alignment-plan.md)
- Shared dock: [`shared-dock.md`](shared-dock.md)
- Structure: [`code-organization.md`](code-organization.md)
- Dashboard shell: [`dashboard-shell.md`](dashboard-shell.md)
