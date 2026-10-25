# CML 2.2 → CML 3.0: film editor, actors and non-actors — port study

> **Status:** study only (Phase 0–1 of the planning protocol). No 3.0 code was changed for this document.
> **Baselines:** 2.2 `master` at `da1132744` (2026-10-09, 4381 commits); 3.0 `master` at `fbe6d6c6`.
> **Scope asked for:** the film editor with actors and non-actors in 2.2 — "Enable actor control" (also with emoticon/BOBJ models), the
> *Actor* replay mode (stub vs real entity), relative mode off for actor replays, the "pause animations with the timeline" settings and
> everything around them. Companion docs in 2.2: `docs/architecture/actor-mode.md`, `keyframes.md`, `replays.md`.
> **Evidence rule:** a claim about 3.0 says *absent* only when the symbol was searched in `src/` and not found; otherwise it says
> *different mechanism* or *unknown — test in game*.

## 1. The finding that shapes the whole port

2.2 and 3.0 do **not** share an actor implementation. They come from different lineages:

| | 2.2 (CML) | 3.0 |
|---|---|---|
| Dual representation | Client-only `StubEntity` **and** server `ActorEntity`, kept in sync on the client (`ActorReplayStateSync`, `BaseFilmController.syncActor…`), see `actor-mode.md` | Same two entities, but the actor is **server-authoritative**: `ActorReplayAdapter` samples the keyframes on the server (`ActorPlaybackState`, `ActorInventory`), the client only forces angles and calls `ActorAnimationAdapter.applyReplay` |
| Player pose / action state | Many new `IEntity` / `MCEntity` / `StubEntity` flags (swimming, crawling, sleeping, using item, mount targets, fire ticks…) | A single `PlayerAnimationState` (`IEntity#getPlayerAnimationState`, `PlayerAnimationChannels`) |
| Size of the core files | `ActorEntity` 1278 lines, `ActionPlayer` 1129, `BaseFilmController` 2583, `UIFilmController` 2612 | 301, 482, 672, 777 (control peeled into `FilmActorControl`, `FilmRecordingSession`, `FilmPickingController`, `FilmPovController`) |
| CML actor mechanisms | ~35 methods/fields (list in §3) | **none present**: `syncFromSource`, `setPauseNaturalAnimations`, `isCameraRelative`, `ActionState.PUPPET`, `EditorSpectatorHelper`, `centerCursor`, `setupActorControlPlayer`, `invulnerable`, `death_time`… all return 0 files in `src/` |

Consequences:

1. **Port behaviors, not code.** Most of the ~200 actor commits of 2.2 (2026-08-04 → 2026-09-17) fix defects *of the 2.2 pipeline*
   (desyncs, ice-sliding, snapping, stale death visuals). 3.0's design may not have them, so each item below needs a **baseline
   reproduction in 3.0 before porting** (§6, phase P0). Several of the "Actor mode" bugs the 3.0 branch showed this week
   (no walking in a film, control stuck in place) were 3.0-side and are already fixed on `feature/modifiers-and-variables`.
2. The **settings** are the cleanest, most user-visible port: they do not exist in 3.0 at all (§4).
3. `FilmActorControl` (3.0) is the upstream "replace the player with the replay entity" design. The 2.2 control improvements are layered
   on that same idea (they changed *how* the player is set up, kept grounded and mirrored), so they map onto `FilmActorControl` well.

## 2. How 2.2's actor pipeline works (the parts that matter)

- **Spawn / bind:** `ActionPlayer` spawns an `ActorEntity` per `actor` (or `fp`) replay; the client learns the entity ids through
  `ServerNetwork.sendActors` and resolves them each tick (`BaseFilmController.getActors()`).
- **Per tick (client, `BaseFilmController.updateEntities`)** for a living actor: copy angles from the stub; `ActorReplayStateSync.syncFromSource`
  (pose flags, sprint, sneaking, hurt/death, item use, limbs); `syncActorEquipmentFromStub`; one-shot `syncActorWorldPositionFromStub`
  when the entity just bound (`lastSeenActorEntityIds`); paused/controlled/playing branches (see §D); name tag and shadow sync;
  `replay.applyClientActions` unless the entity is being controlled.
- **Per tick (server, `ActionPlayer`):** teleports the actor to the sampled keyframe, `ActorReplayStateSync.applyFromKeyframes`, applies
  action clips, combat/death/HP bookkeeping (`combatFinishedIds`, `computeSilentHealth`, `discardFinishedActors`), respawn of missing
  actors (`ensureMissingActors`), and the **new action states** `PUPPET` (skip the replay the client is controlling) and `SYNC` (move
  the tick without re-firing clips). `controlledReplay` and `exception` are the two "do not snap this one" switches.
- **Draw:** the stub body is skipped for actor replays except for stencil/gizmo (`physicalActor` flag in `FilmControllerContext`,
  `getPhysicalActorEntity` / `getRenderEntity` / `renderActorModeEntity`); `ActorEntityRenderer` draws the real entity, forms render
  death tilt through `FormDeathTilt`; `ShadowRendererMixin` skips stub bodies of actor replays (Iris).

## 3. Catalogue by theme

Legend for "3.0 today": **absent** = symbol not found; **diff** = a different mechanism exists; **?** = unknown, verify in game.
Risk: **L** low, **M** medium, **H** high (touches the actor lifecycle or the server/client contract).

### A. "Enable actor control" (puppeteering a replay)

| # | Behavior in 2.2 | 2.2 source | 3.0 today | Port notes | Risk |
|---|---|---|---|---|---|
| A1 | Control starts from a **neutral vanilla player**, not a copy of the replay's physics (no keyframed velocity / flying / sprint / swimming / crawling / climbing / riptide leaking into the puppet); form is set from the replay | `UIFilmController#setupActorControlPlayer`, `toggleControl` (`09aecc044`, `b85d8c16c`) | diff: `FilmActorControl#toggleControl` does `player.copy(controlled)` for every replay | Add the actor branch to `toggleControl` (only when the replay is an actor) | M |
| A2 | **Creative flight is dropped to grounded** on entering control and restored on leaving | `applyGroundControlFlight`, `restoreControlFlight` (`b85d8c16c`) | absent | Needs the Host to expose the abilities save/restore | L |
| A3 ⛔ | ~~**Soft stop** when WASD is released (coast velocity with decay, no ice slide)~~ | `dampenActorControlDrift`, `actorControlCoastVelocity`, `KeyboardInputMixin` (`4f08b400e`, `09aecc044`) | absent | Mixin hook already exists in 3.0 (`KeyboardInputMixin`); must be re-read before porting **Discarded and replaced:** ported in P4, then removed because it made the stop more abrupt than the plain vanilla friction (it cut the slide at a higher speed and clamped the starting speed); the neutral start of P3 already prevents the ice slide. Hooks, `dampenDrift` and the mixin call no longer exist. | M |
| A4 | **Server is told which actor is puppeted** so `ActionPlayer` stops snapping it to keyframes | `notifyActorPuppet` → `ClientNetwork.sendActionState(PUPPET, replayIndex)`; `ActionState.PUPPET`; `ServerNetwork` handler; `ActionPlayer.controlledReplay` (`38614b828`) | absent (`ActionState` has only SEEK/PLAY/PAUSE/RESTART/STOP) | Protocol change: new enum values on both sides | H |
| A5 | **Spectator handling:** the editor puts the player in spectator; control suspends it (swipe, shield, damage, break/place blocks work) and resumes after | `EditorSpectatorHelper#suspendForControl`, `resumeAfterControl`, `ensurePlayableForControl`, `MinecraftClientInvoker`, `UIBaseMenu` mouse capture, `UIDashboard` (`9130ae45d`, `5dbde6835`); setting **`auto_spectator_in_editors`** | absent (and the setting) | Decide first whether 3.0 should auto-spectate at all; if not, only the "playable for control" part is needed | M |
| A6 | **Clicks while controlling** are routed to vanilla attack/use from the *player's* eye (not the film camera crosshair): attack entity/block, interact, break blocks over time; the visible actor mirrors the swing / item use | `handleControlMousePress/Release`, `performControlAttack`, `performControlUse`, `raycastControlTarget`, `updateControlBlockBreaking`, `finishControlUse`, `swingVisibleActor`, `ClientPlayerInteractionManagerMixin` (`9130ae45d`, `5dbde6835`, `ddf195f32`) | absent | Large (≈ 400 lines in 2.2); needs recording interplay | M |
| A7 | **Item-use animation** (bow pull, eating) reaches the visible actor: live remaining use time is copied | `BaseFilmController#syncActorItemUseFromSource`, `LivingEntityItemAccessor` (`ddf195f32`) | absent | Accessor mixin + sync | M |
| A8 | **Sprint particles** are suppressed on the actor body while controlling (they were drawn at the replay position) | `ActorEntity#setSuppressSprintParticles`, `FilmEditorController` (`4fa254192`) | absent | Tiny once the `ActorEntity` hook exists | L |
| A9 | **Procedural / emoticon jump & fall** work while controlling: the live velocity is passed as an *animation hint* around `Form#update` while the physical velocity stays zero | `ActorEntity#setAnimationVelocityHint` (`8334a54c5`, and `5a9829306`, `7b076fa0c`, `4e2465457` for limb synchronisation) | absent | Needed for the "also with emoticon models" part of the request | M |
| A10 | **Mouse capture:** cursor is *centered* before `GLFW_CURSOR_DISABLED`; the first look/stick delta is skipped (`controlLookPrimed`); a deferred second grab on the next client tick (`regrabControlMouse`); deltas come from Minecraft's `Mouse.getX/Y` (not `glfwGetCursorPos`); `Window.centerCursor` also force-syncs `Mouse` through `MouseAccessor`; hand-off to flight free-look without a NORMAL flash; record/insert overlays unlock the cursor but keep `canControl()` false | `UIFilmController#toggleMousePointer`, `regrabControlMouse`, `syncLastMouseFromGrabbedCursor`; `Window#centerCursor`; `MouseAccessor`; `UIFilmPanel#captureFreeFlightMouse` (`56cbdec99`, `c5deaa1da`, `09b95413b`) | absent (`FilmActorControl#toggleMousePointer` only switches the GLFW mode) | Fixes "actor rotation jumps when enabling control"; needs `MouseAccessor` mixin | M |
| A11 | `PlayerUtils#teleport` **seeds the previous yaw/head/body/pitch** to the teleported pose (otherwise the first look delta lerps from the old look and snaps the procedural head) | `PlayerUtils` (`c5deaa1da`) | ? (3.0 calls `PlayerUtils.teleport`; whether it seeds prev values was not checked) | One-line check | L |
| A12 | Control while **recording** (viewport recording): only record when controlled, `recordingCountdown` / `countdownControl` rules, `canControlWithKeyboard` excludes the countdown | `UIFilmController#isCountdownControlEnabled`, `toggleCountdownControl` | diff: `FilmActorControl#canControlWithKeyboard` is the upstream version | See §F | M |

### B. The *Actor* replay mode (stub ⇄ real entity)

| # | Behavior in 2.2 | 2.2 source | 3.0 today | Port notes | Risk |
|---|---|---|---|---|---|
| B1 | **Toggle order** on the *Actor* switch: `notifyServer(SEEK)` before `actor.set` (HP matches the cursor), `updateChannelsList(true)`, `createEntities()` at the **current tick** (tick 0 wipes later equipment), preserve the active editor tab, do not steal Properties | `UIReplaysOverlayPanel` actor toggle; `actor-mode.md` | diff: `UIReplaysOverlayPanel` / `UIReplayPropertiesPanel` only call `replay.actor.set` | Adapt to the two 3.0 panels | M |
| B2 | One-shot **world-position snap** when the actor body binds or respawns (low-end PCs desynced); one-shot, never every tick | `lastSeenActorEntityIds`, `syncActorWorldPositionFromStub` (`a470790b3`, `8340f8cb5`, `0d3b57ce3`) | ? 3.0 server teleports from keyframes each tick, so this may be N/A | Verify in P0 | L |
| B3 | **Undo/redo of the film re-syncs actors** (full-film undo respawns, stale poses avoided) | `UIFilmUndoHandler` recognises `Film`, `ActionPlayer` respawn, `syncFilmUndo` (`0d3b57ce3`, `8340f8cb5`) | ? | Verify (Ctrl+Z with *Actor* on) | M |
| B4 | **Equipment** keyframes are copied to the visible actor; enchanted stacks no longer vanish when toggling with keyframes ahead of the timeline | `syncActorEquipmentFromStub`, `ReplayKeyframes` equipment interpolation, `ItemStackKeyframeFactory` encode/decode (`2f42dd52d`, `2474ee3b2`) | diff: 3.0 has `ActorInventory#seedEquipment` | Verify with enchanted items | L |
| B5 | Name tag and shadow **follow the replay while editing**; nametag always shown for custom names; shadow radius adapts to shader packs; shadow disappears with the visibility track | `ActorEntity#syncNameTag`, `syncShadow`, `ActorEntityRenderer#updateShadowRadius`, `BaseFilmController#resolveShadowSettings…` (`acf0757b6`, `f0ff886c1`, `d02041c49`, `c606b72c4`, `0b99923f8`) | absent (`syncNameTag`, `syncShadow` not found) | Depends on the 3.0 shadow track support | M |
| B6 | **Gizmo / picking** come from the live actor, are hidden while it dies, and picking is blocked for dead/dying actors (also for a keyframed `death_time`) | `getPhysicalActorEntity`, `isActorPickingBlocked`, `FilmEditorController#renderActorModeEntity`, `canShowGizmo` (`60c81caff`…`c0b9bd5dd`, `82243a11a`, `e1e8fec2a`) | diff: `BaseFilmController` has `context.replayGizmo && replay.actor` | Verify gizmo with *Actor* on first | M |
| B7 | Actor toggle **keeps the `physicalActor` render path**: never draw/pick the stub as fallback after combat death (standing ghost) | `actor-mode.md`, `FilmControllerContext#physicalActor` | absent | Part of B6 | M |
| B8 | `fp` (first person) replays use the real player, treated as actor-like only in spawn/ensure paths | `ActionPlayer#shouldUseServerPlayer`, `shouldTrackActor` | diff: `ActionPlayer` has `isActor = actor \|\| fp` | OK | L |

### C. Relative mode off for actor replays

| # | Behavior in 2.2 | 2.2 source | 3.0 today | Port notes | Risk |
|---|---|---|---|---|---|
| C1 | `Replay#isCameraRelative()` = `relative && !actor`; every render path (`BaseFilmController`, `UIFilmController`, `ShadowRendererMixin`) uses it instead of `relative.get()` | `Replay` (`bc46d989e`) | absent: 3.0 still reads `replay.relative.get()` in `BaseFilmController#getFilmControllerContext` | Replace the reads; add the helper | **L** |
| C2 | Turning *Actor* on **clears `relative`** (and the relative offsets), and the *Relative* toggle + offsets are **disabled with an explanatory tooltip** while Actor is on; turning it off restores the stored value | `UIReplaysOverlayPanel#updateRelativeAvailability`; `UIKeys.FILM_REPLAY_RELATIVE_ACTOR_DISABLED_TOOLTIP`; en/es strings (`bc46d989e`) | absent | Both 3.0 panels (`UIReplaysOverlayPanel`, `UIReplayPropertiesPanel`) have the toggle; one new string in 22 languages | **L** |

### D. "Pause animations with the timeline" and the paused-actor behavior

Settings (all `replays` category in 2.2, all default **off** except the two damage ones):

| Setting key | Field | What it does |
|---|---|---|
| `actor_pause_animations` | `editorActorPauseAnimations` | When on, an actor's natural limb swing and its emoticon/BOBJ animations **pause with the film timeline**; scrubbing advances them one natural step per tick from the move between keyframe positions (like non-actor replays). Off: they keep running in real time from the live body |
| `actor_paused_run_in_place` | `editorActorPausedRunInPlace` | Only when the above is off: paused emoticon/BOBJ forms **keep looping run/walk** from the keyframe at the playhead; otherwise they settle like a stopped player (idle) |
| `actor_paused_swipe_loop` | `editorActorPausedSwipeLoop` | Pausing on a swipe clip tick keeps repeating the arm swing; off (default) plays it once until the cursor leaves the tick |

| # | Behavior in 2.2 | 2.2 source | 3.0 today | Port notes | Risk |
|---|---|---|---|---|---|
| D1 | `ActorEntity#setPauseNaturalAnimations(pause)` skips real-time `LivingEntity` limb/age ticks and form animator updates so the timeline drives them; `WorldFilmController#syncPausedActorAnimationFreeze` applies it for world films (the UPDATE loop is skipped while paused) | `ActorEntity`, `BaseFilmController`, `WorldFilmController` (`8bc5f5168`, `eca0c858c`, `a43a35a3b`, `43caa837f`) | absent | Core of the feature; needs the 3.0 `ActorEntity#tick` hook | H |
| D2 | Deterministic **limb phase per film tick** (scrub lands on the same walk pose): `applyTimelineLimbPhase`, `ActorReplayStateSync#applyTimelineLimbs`, `limbSpeedAt`, `limbPosUntil`; form clock advances only when the timeline tick changes (`syncTimelineFormTick`, `advanceFormAnimationTicks`, `anchorTimelinePauseState`) without dropping `age` (that restarted the emoticon animator) | `ActorEntity`, `ActorReplayStateSync` (`a43a35a3b`, `43caa837f`, `260ac459f`) | absent | The most intricate part; port after D1 | H |
| D3 | **Settle natural stop** when paused with freeze off (`ActorReplayStateSync#settleNaturalStop`, `BBSSettings#shouldSettleActorNaturalStopWhenPaused`): clear sprint and limb cadence so emoticon/BOBJ leave run for idle | (`2699e97c9`, `6103acf43`) | absent | Needs setting `actor_paused_run_in_place` | M |
| D4 | **Resume blend:** after unpausing, walk velocity ramps in over a few ticks (`playbackVelocityBlendTicks`, `markPlaybackResumed`, `consumePlaybackVelocityScale`) so limbs do not jump | (`75230ec45`) | absent | Server-side in `ActionPlayer` | M |
| D5 | **Swipe once while parked** unless `actor_paused_swipe_loop`; client-side swipes key by `clientSwipeKey` so stubs also work if a second swipe clip is 6 ticks before | `SwipeActionClip`, `CLIENT_ONE_SHOT_AT_TICK` (`8f6de9f29`, `ffa2cb15b`) | absent | Needs the setting + `SwipeActionClip` change | L |
| D6 | **Step sounds** evaluated once per film tick while parked (no spam) | `BaseFilmController#spawnReplayStepSound`, last-evaluated tick map (`540844c62`) | ? | Verify: pause the film while a replay walks | L |
| D7 | Non-actor **stubs**: finished hand swing is settled when paused so idle does not freeze (`StubEntity#settleFinishedHandSwing`, `FilmEditorController`); `swingArm` restarts swings like `LivingEntity#swingHand`; `isHandSwinging` prevents redundant swings | `StubEntity`, `FilmEditorController` (`e7c8bf538`, `3f2d72d2b`, `b0105f958`, `7c0d7381f`) | absent in `StubEntity` | Small, self-contained | L |

### E. Damage, death and invulnerability

| # | Behavior in 2.2 | 2.2 source | 3.0 today | Port notes | Risk |
|---|---|---|---|---|---|
| E1 | Settings **`actor_damage_flash`** (default on: red flash on live hits, in addition to damage keyframes) and **`actor_damage_animation`** (default on: hurt action for emoticon/BOBJ, limb-swing boost for player forms); `gateLiveDamageReaction`, `shouldPreserveLiveHurtLimbSwing`, `consumePendingHurtAnimation`, `setKeyframeHurtActive`; `Animator` honours the setting | `ActorEntity`, `BBSSettings`, `Animator` (`dcc503649`, `c373c13de`) | absent (3.0: `setRecordedHurtTimer`) | Pair with 3.0's recorded hurt timer | M |
| E2 | **Invulnerability** keyframe track (actor-only on the timeline) + a *film invulnerability* toggle in the general form panel used when there are no keyframes | `ReplayKeyframes#isInvulnerableAt`, `ActorEntity#isInvulnerableTo`, `UIGeneralFormPanel`, `Form` property (`5d6650a59`, `403cf45e5`) | absent | New keyframe channel + UI + migration of tracks | M |
| E3 | **Death handling parts 1–4:** combat-death session sync, `ensureMissingActors`, dead actors do not revive when scrubbing/refreshing (`combatFinishedIds`, `syncPlaybackTick`), death burst particles, knockback not applied on lethal hits, dead actors stop attacking, `clearStaleCombatDeathIfAlive` | `ActionPlayer`, `ActorEntity`, `AttackActionClip`, `LivingEntityMixin` (`7ab35313f`, `8d0b37c44`, `c752e43dc`, `51dc7a27c`, `d3ccdbe29`, `989dceb4c`, `99a7c1736`) | diff: `ACTOR_REPLAYS.md` describes real death without revival | Verify the 3.0 behavior first; port only the gaps | H |
| E4 | Setting **`sync_death_timeline`** (default on): scrubbing before a combat death brings the actor back; off keeps dead actors removed until Restart (Alt+R) | `ActionPlayer#isReplayDeathTimelineSyncEnabled` (`6a28d645c`) | absent | Depends on E3 | M |
| E5 | **`death_time` track** for non-actors and non-mob forms through `FormDeathTilt` (no direct `ActorEntity.deathTime` writes; mob forms get the roll) | `FormDeathTilt`, `ActorEntityRenderer`, `MobFormRenderer#resolveDeathTimeForRender` (`10afc1928`, `b8bb7d311`, `159074740`) | absent (`death_time` not found) | New keyframe channel | M |
| E6 | First-person playback keeps the **vanilla hurt/death tilt** merged with the film roll (`GameRendererMixin`) | (`9c5d24a60`) | ? | Only if `fp` is in scope | M |

### F. Recording (viewport recording, re-recording)

| # | Behavior in 2.2 | 2.2 source | 3.0 today | Port notes | Risk |
|---|---|---|---|---|---|
| F1 | **Viewport action recording**: the film-editor `ActionPlayer` is kept (`recorderOnly`), `recordingReplayIndex`, `startViewportActionRecording/stop…`; client actions are skipped on controlled entities while recording; `SYNC` state restores the cursor without re-firing clips | `UIFilmController`, `ClientNetwork.sendActionRecording`, `ActionManager`, `ServerNetwork` (`f382816c1`, `14313ce8b`, `eaeb0d720`, `75b1086db`, `6614b3fb6`, `0d905a945`) | diff: `FilmRecordingSession` (upstream shape) | Protocol change (`recorderOnly`, `SYNC`) | H |
| F2 | **Re-recording an existing replay**: leftover keyframes at/after the cursor are cleared (`KeyframeChannel#removeFrom`, `ReplayKeyframes#clearFrom`), a **bridge** snapshots the interpolated values at the resume tick (`bridgeRecordingFrom`), position hard cut (`sealPositionRecordingCut`), riding/ridden links cleaned, pose/action captured only for "all groups", **idle-zero restoration policy** (no re-seeding legacy tick-0 zeros) | `ReplayKeyframes`, `KeyframeChannel`, `keyframes.md` (`5a291ec1b`, `4cf75ed05`, `80b30e8da`, `037210c6c`, `33b19e7a9`, `1aa6387ae`, `306cefc2e`) | absent (`bridgeRecordingFrom`, `restoreVanillaPoseAction` not found) | Largely domain code; testable as pure Java | M |
| F3 | **Ctrl+Z/Y after recording** with the individual groups ("only rotation"…): explicit keyframe snapshots in the undo handler, raw GLFW cursor handling | `UIFilmUndoHandler`, `Window` (`09b95413b`) | ? | Verify | M |
| F4 | Copy/paste of replays **remaps `AttackActionClip` targets** to the duplicated replay | `UIReplayList`, `AttackActionClip#remapTargets` | ? | Small | L |
| F5 | Mob capture while recording (`auto_capture_mobs`, `auto_capture_projectiles`, `auto_capture_mob_actions`, `mob_capture_on_alt`, `mob_capture_conditions_summary`, `RecorderMobCapture`…) | many files, ~15 | absent (a whole feature) | **Out of scope here** unless requested | — |

### G. Non-actor replays (stubs)

| # | Behavior in 2.2 | 2.2 source | 3.0 today | Port notes | Risk |
|---|---|---|---|---|---|
| G1 | **Displacement-based limb swing:** `ProceduralAnimator` derives the swing from the previous position for `StubEntity` and `ActorEntity`, so `vX/vY/vZ` keyframes no longer produce ghost limbs while standing still | `ProceduralAnimator` (`a7b33f17a`) | ? 3.0's animator already reads `getPrevX…` for yaw lerps; the swing source was not compared | Compare `StubEntity#update` limb math | L |
| G2 | Chopped procedural animations while **rendering** a film | `ProceduralAnimator`, `StubEntity` (`23152c7ab`) | ? (3.0 contains `ProceduralAnimator`) | Verify when rendering | L |
| G3 | Sprint particles and step sound for stubs are **settings**: `replay_sprint_particles`, `replay_step_sound` (both default off) | `BBSSettings`, `BaseFilmController#spawnSprintParticles`, `spawnReplayStepSound` | absent | Two booleans + strings | L |

### H. First-person (`fp`) replay playback

Commits `1a8a48224`, `3f63f0a79`, `a658c217f`, `9c5d24a60` add item-use sync for the real player during first-person playback (`syncFirstPersonItemUse`,
`ItemUseRenderState`, release on finish/change in `Films`), eating particles (`spawnReplayItemUseParticles`) and mixin guards. Settings
`replay_fp_bobbing_intensity` / `replay_fp_bobbing_frequency` (default 0.25) scale the view/hand bobbing. 3.0 has `HandBobbingTimeline`
(`film/replays/runtime`) — a **different mechanism** for hand bobbing — so only the item-use part is a candidate. Risk M; defer.

### I. Cross-cutting infrastructure used by the above

| # | Item | 2.2 source | 3.0 today | Note |
|---|---|---|---|---|
| I1 | **Settings robustness:** backups and quarantine of corrupt files when loading/saving (`b85d8c16c`) | `SettingsManager`, `IOUtils`, `Settings` | ? | Independent of actors; cheap and valuable |
| I2 | `Window#centerCursor`, `MouseAccessor`, `MinecraftClientInvoker` mixins | see A10 | absent | Needed by A5/A10 |
| I3 | `ActionState.PUPPET` and `SYNC`; `ActionPlayer#controlledReplay`, `syncPlaybackTick` | see A4, F1 | absent | Protocol; do once for A4/E3/F1 together |
| I4 | NeoForge lighting fixes for actors (`e061aa2de`, `43396cbbb`, `e29c6e177`) | `BaseFilmController`, `ActorEntityRenderer` | N/A (3.0 targets Fabric 1.21.1) | Skip |
| I5 | Iris: `ShadowRendererMixin` skips stub bodies of actor replays | mixin | absent | Part of B7 |

## 4. Settings found in 2.2 and absent in 3.0 (film editor / replays)

All 52 below were searched in 3.0's `BBSSettings`; none is registered. Strings exist in 20 of the 21 language files of 2.2 (`az_az` has none),
so 19 translations can be reused after review; 3.0 requires every supported language in the same change.

**Actor / replay behavior (this study's core):** `actor_pause_animations`, `actor_paused_run_in_place`, `actor_paused_swipe_loop`,
`actor_damage_flash`, `actor_damage_animation`, `sync_death_timeline`, `replay_sprint_particles`, `replay_step_sound`,
`replay_fp_bobbing_intensity`, `replay_fp_bobbing_frequency`, `auto_spectator_in_editors`.

**Film-editor camera / orbit / flight (adjacent, small):** `flight_free_look`, `orbit_without_flight` (3.0 has the inverse
`orbit_movement_requires_flight`), `orbit_restrict_to_viewport`, `orbit_smooth_transition`, `orbit_transition_duration`,
`orbit_smooth_default_migrated`, `camera_preview_player_sync`, `camera_preview_future_count`, `film_overlay_visible`.

**Timeline / keyframes editing:** `realtime_keyframes`, `auto_keyframes`, `time_mode`, `default_camera_keyframe_interpolation`,
`default_keyframe_shape` (3.0 has `keyframe_default_shape`), `keyframe_preview_color`, `keyframe_preview_opacity`,
`embedded_keyframe_side_panel`.

**Replay list / panels / preview:** `replay_marked_bones_only`, `replay_editor_title_limit`, `replay_hud`, `replay_hud_position`,
`replay_hud_display_name`, `anchored_replays_panel`, `anchored_replays_panel_height`, `separate_replay_properties_panel`,
`compacted_options`, `pose_bones_filter_marked`, `preview_equipment`, `model_editor_hover_color/opacity`, `model_editor_alt_hover_*`,
`presets_grid_*`, `block_picker_default_mode`, `auto_morph`.

**Recording / mob capture (a separate feature):** `auto_capture_mobs`, `auto_capture_projectiles`, `auto_capture_mob_actions`,
`mob_capture_on_alt`, `mob_capture_conditions_summary`.

## 5. What this study did not cover (deliberately)

The 2.2 timeline toolbar (`ui/film/toolbar/*`), cross-world film browser, video/image clips, framebuffer/lighting forms, IK/physics UI and the
mob-capture recorder exist only in 2.2 but are separate features from "film editor with actors and non-actors". They are listed in
`cml2-to-cml3-port-roadmap.md` territory and were not analysed here.

## 6. Proposed order (for approval — nothing implemented)

Each phase is one request; verify in game, then commit (project rule: one phase per request).

| Phase | Content | Level |
|---|---|---|
| **P0** ✅ | **Baseline checklist in 3.0** (no code): reproduce on current 3.0 the symptoms behind B2, B3, B4, B6, D6, E3, F3, G1, G2 and A11; mark which 2.2 fixes are already unnecessary. Output: update this document's "3.0 today" column | Low |
| **P1** ✅ | **Relative vs Actor (C1, C2)** — `Replay#isCameraRelative`, render/pick/gizmo paths switched, both replay panels disable Relative while Actor is on (new tooltip key in 22 languages). Pending: in-game verification | Low |
| **P2** ✅ | **Settings skeleton:** new `replays` settings category (`BBSSettings.replay*` fields) with the 8 core keys `actor_pause_animations`, `actor_paused_run_in_place`, `actor_paused_swipe_loop`, `actor_damage_flash`, `actor_damage_animation`, `sync_death_timeline`, `replay_sprint_particles`, `replay_step_sound`; 17 strings × 22 languages. **Nothing reads them yet** (consumers arrive in P5/P7/P9). Not included: `auto_spectator_in_editors`, `replay_fp_bobbing_*` (pending decisions). Translation note: the 2.2 strings were not reused as-is — `zh_tw` contained English fragments and a simplified-Chinese label, several others mistranslated "scrub"/"hit" (e.g. tr, hu, pl, vi), and `az`/`he` had none; all 22 were rewritten and should get a native review (lowest confidence: ur, th, fa, he, az, ar). Pending: in-game check of the new Replays settings page | Low–Medium |
| **P3** ✅ | **Control polish without protocol changes:** A1 (actor replays started from a neutral player; **later unified**: actor and normal replays both `copy` the replay state at that tick, so the control continues running, and only the recorded animation state is dropped), A2 (creative flight saved/cleared on entering control, restored on leaving), A10 (`Window.centerCursor` + `MouseAccessor`, first look frame primed, deferred second grab), A11 (`PlayerUtils#teleport` seeds the previous angles) in `FilmActorControl`. **A8 deferred:** in 3.0 the actor's sprint flag comes from keyframes (`BaseFilmController`), not from the live player, so the 2.2 symptom may not exist — check in game (dust at the replay position while sprinting under control) before adding any hook. The free-look hand-off of A10 is skipped because 3.0 has no `flight_free_look` setting. Pending: in-game verification | Medium |
| **P4** ✅ | **Control input:** A6 (new `FilmControlInteraction`: LMB/RMB while controlling go to vanilla attack/use/block-breaking from the player's eyes, skipping the replay's own `ActorEntity` body; `UIBaseMenu#handleControlCaptureMouse` / `shouldParkMouseWhileControlling` hooks overridden in `UIDashboard`, so the editor under the invisible cursor no longer steals clicks or hover) and A3 (soft stop, `FilmActorControl#dampenDrift`, **removed afterwards**: in 3.0 the control starts from a neutral player, so vanilla friction already stops it smoothly, and the 2.2 damper ended the slide earlier and more abruptly). **A7, A9 and the actor swing mirror were not ported:** in 3.0 the controlled replay is rendered through the real player, so item-use and jump animations should come from the player itself; verify in game (bow pull, eating, emoticon jump) before adding hooks. The spectator part of A5 (`ensurePlayableForControl`) is still undecided. Pending: in-game verification | Medium |
| **P5** ✅ | **Pause animations.** Finding: in 3.0 an actor replay is *drawn through the film's stub entity* (`ActorReplayPresentation` → `BaseFilmController#getActorSample`), not through the live `ActorEntity` body, and the editor stub only advances when the timeline moves. So the 2.2 problem D1–D4 fixes (live body animating in real time while the film is paused) does not exist: pausing already freezes limbs and emoticon/BOBJ animations, i.e. 3.0 behaves as 2.2 with `actor_pause_animations` **on**. **Done:** D5 (`actor_paused_swipe_loop`): `SwipeActionClip` plays once per film tick and re-arms when the cursor leaves the tick, for all client entities (`Replay#applyClientActions` calls `noteClientFilmTick`). **Decision taken (opt-in 2.2 mode):** `FilmEditorController#applyReplay` steps actor-replay stubs once per tick while the film is paused when `actor_pause_animations` is **off** (2.2 default), so emoticon/BOBJ animations keep running and the limbs settle to idle; with `actor_paused_run_in_place` on, the keyframed velocity is fed as displacement so the run/walk keeps looping. Turning `actor_pause_animations` **on** restores the strict freeze. 3.0 defaults `actor_pause_animations` to **on** (unlike 2.2's off), so the previous frozen behavior is kept unless the user turns it off. Pending: in-game verification | Medium |
| **P6** ✅ | **A5 done (steps 1 and 2):** setting `auto_spectator_in_editors` (default on, appearance category, 2 strings × 22 languages), `EditorSpectatorHelper` (the Film panel puts the player in Spectator so the body no longer collides with replays; suspended while an actor is controlled, resumed afterwards, restored on leaving the panel, closing the dashboard or switching screens), the C2S packet `SERVER_SET_GAME_MODE` (needs the panels permission) and `ClientNetwork#sendSetGameMode`. **Step 3 (A4) discarded by the developer after testing:** `PUPPET` / `SYNC` action states and the actor body collision filter, only if the actor body still pushes the controlled player after this. Verified in game | Medium |
| **P7** ✅ | **Damage / death / invulnerability.** **Done (E1):** `actor_damage_flash` and `actor_damage_animation` now gate *live* hits in `ActorReplayPresentation` (keyframed damage always applies): flash through `FilmControllerContext#hurtOverlay`, hurt animation through `IEntity#isLiveHurtAnimationSuppressed` read by `Animator`. The 2.2 limb-swing boost on live hits has no counterpart because the visible body is the film stub. **E5 (`death_time` for non-actors) is already covered** by the existing `player_death_ticks` player-animation channel. **E3/E4 done in P11 (see its row):** `docs/ACTOR_REPLAYS.md` documents that in 3.0 a real death cannot be revived by seeking; `sync_death_timeline` (default on in 2.2) would reverse that documented design and needs server respawn logic — `sync_death_timeline` stays registered with no consumer until that is decided. **E2 done (track only):** `ActorInvulnerabilityTrack` registers the namespaced `bbs:invulnerable` replay track (1 = ignores damage, applied with `Entity#setInvulnerable` on each sample, actions tab, only listed for actor replays) with the title `bbs.ui.film.replay.track.invulnerable` in 22 languages (rewritten; lowest confidence: ur, th, ar, he, az). The 2.2 film-level toggle in the General form panel is not ported, and clearing the keyframes does not reset an already invulnerable actor until it respawns. Pending: in-game verification (add the track to an actor replay, hit it with and without the keyframe) | Medium–High |
| **P8** ✅ | **Recording domain (F2):** `KeyframeChannel#removeFrom`, `ReplayKeyframes#clearFrom` / `bridgeRecordingFrom` / `sealPositionRecordingCut`, adapted to the 3.0 channel set and track registry (pose flags are cleared on every take because 3.0 always records them). `FilmRecordingSession` now prepares the take once (when the countdown ends: freeze the pose at the start tick, clear later keyframes, idle-zero policy kept) and seals the position cut after `simplify()` on stop. The 2.2 mount/ride links, fire, particles and vanilla-pose actions have no 3.0 counterpart. **F4 is N/A**: 3.0's `AttackActionClip` targets by `EntityActionTarget` (type selector), not by replay id, so there is nothing to remap on paste. **F3 stays in the in-game checklist** (Ctrl+Z after a partial-group take). Not covered by an automated check yet. Pending: in-game verification (re-record over an existing take, "only rotation", Ctrl+Z/Y) | Medium |
| **P9** ✅ | **Stub fixes:** D7 (`StubEntity` hand swing: restart window, no progress wipe, `settleFinishedHandSwing` called by `FilmEditorController` while parked), G3 (`replay_sprint_particles` / `replay_step_sound` now read: `BaseFilmController#emitStubMotionFx` for non-actor, non-fp replays, once per film tick, silent while parked/paused, skipped for the controlled entity; visibility uses `replay.enabled` only, simpler than the 2.2 group/visible/render check). G1 and G2 need no code: limb swing already derives from displacement, and 3.0's `ProceduralAnimator` has no `age + transition` swim term. Pending: in-game verification | Low |
| **P10** ✅ (confirmed in scope; **10a ✅**: `replay_fp_bobbing_intensity` / `_frequency` registered in the Replays category with default **1 = vanilla** (2.2 used 0.25 on its own scale), range 0–2 / 0–3, scaling the stride and the walk phase in `HandBobbingTimeline#transform` through `FirstPersonHandBobbing#apply`, so view and hand bobbing both follow; 4 strings × 22 languages; pending in-game check; **10c ✅**: `BaseFilmController#emitItemUseParticles` spawns the vanilla eating/drinking item crumbs every 4 recorded use ticks, once per film tick, for any replay whose recorded state is using food or a drink (stubs, actor presentation and `fp` playback), skipped for the controlled entity; watch for doubled crumbs if the real player also eats during `fp` playback; pending in-game check; **10b ✅**: `ItemUseRenderState#syncLocalPlayer` copies the recorded use (hand, item, use ticks) onto the local player during `fp` playback, so the vanilla hand pass shows the bow pull, crossbow charge, eating and blocking poses; `LivingEntityUpdateMixin` skips the player's own `tickActiveItemStack` and the new `ClientPlayerInteractionManagerMixin` skips `stopUsingItem` while driven; `Films` clears the state when the replay stops using the item and when a film ends; new `LivingEntityItemAccessor` mixin. Mixins are only validated at game start; pending in-game check; **10d ✅**: `GameRendererMixin#onTiltViewWhenHurt` keeps the BBS camera roll and now also applies the vanilla hurt/death tilt of the camera entity (it used to cancel the whole method, dropping the damage shake), and `BaseFilmController#syncFirstPersonHurt` pushes the keyframed damage (plus a live hit when the actor damage settings allow it) onto the bound player during `fp` playback; pending in-game check) | First-person playback (H). 2.2 commits `1a8a48224`, `3f63f0a79`, `a658c217f`, `9c5d24a60`. Sub-steps: **10a** setting `replay_fp_bobbing_intensity` / `_frequency` (2 floats, 22 languages) read by the first-person view/hand bobbing, next to 3.0's `HandBobbingTimeline`; **10b** item-use sync for the real player during `fp` playback (bow pull, eating): `ItemUseRenderState` + `LivingEntityUpdateMixin` + `ClientPlayerInteractionManagerMixin` hooks, release on finish/change in `Films`; **10c** eating particles at the first-person pose (`spawnReplayItemUseParticles`); **10d** vanilla hurt/death tilt merged with the film roll in `GameRendererMixin`. None of these symbols exists in 3.0 (0 files) | Medium |

### 6.2b Phases added after the first round (developer decision)

| Phase | Content | Reasoning | Depends on |
|---|---|---|---|
| **P12** ✅ (pending in-game check; toggle sits in the General panel's stats section; `ActorInvulnerabilityTrack#applyDefault` applies it from `ActorReplayAdapter` when the track is empty) | **Invulnerability toggle** in the General form panel (`filmInvulnerable`, as in 2.2) next to the existing `bbs:invulnerable` track: a form property + `UIGeneralFormPanel` toggle + tooltip, 22 languages, applied to the actor when the track has no keyframes (the track wins when present) | Low | nothing |
| **P13** ✅ | **Control parity A7 / A8 / A9** (item-use animation, sprint dust, emoticon jump under actor control). Step 1: reproduce each in 3.0 (the controlled body is the real player, so some may already work); step 2: port only what fails (`setAnimationVelocityHint`-like velocity hint, sprint-particle gate, item-use sync) | Low–Medium | in-game results |
| **P10a–d** ✅ | First-person playback (see P10 above) | Low → Medium | nothing |
| **P11** ✅ (implemented, pending in-game check; adaptation notes below the row) | **`sync_death_timeline`, default ON (2.2 behavior).** Decision: rewinding the timeline is expected to show the actors that died again, so the setting defaults to on and the 2.2 semantics become the 3.0 default; with the setting off, dead actors stay removed until playback is restarted (Alt+R), which is the current 3.0 behavior. Change `BBSSettings.replaySyncDeathTimeline` (and the registered default) to true, port the 2.2 server logic from `ActionPlayer` (`combatFinishedIds`, `syncPlaybackTick`, `ensureMissingActors`, `isReplayDeathTimelineSyncEnabled`) onto 3.0's `ActionPlayer` / `ActorReplayAdapter` / `ActorPlaybackState`, refresh the client binding, and **rewrite the death paragraph of `docs/ACTOR_REPLAYS.md`** to describe both modes. Remove the "string says default" caveat from the setting comments (the strings already state "default" for the on state) | High | design pass first |

Suggested order: P12, P13 (after the test list below), P10a, P10c, P10b, P10d, P11. **P11 adaptation (done):** 2.2 rebuilt a silent HP simulation from `Attack` / `Damage` clips targeting replay ids (`combatFinishedIds`); 3.0's `AttackActionClip` targets entity selectors, so the dry run cannot work. Instead `ActionPlayer` records the film tick of each actor death (`recordDeaths`, covers clips and live hits) and `goTo` revives the actors whose death tick is after the target tick (`reviveActorsBefore`, a new actor via `spawnActor`, the dead body is removed without dropping items). Same observable behavior as 2.2 (rewind shows the dead actors again, past the death they stay dead, off = dead until restart); the HP of a revived actor is full instead of the simulated HP before the hit.

#### P13 pre-test list (run before starting P13; report ✅/❌ per line)

Use an **actor** replay (Actor on) with a player form, then repeat each line with an **emoticon/BOBJ** form. Enable control (the actor-control key) in each case.

1. **A9 jump:** press Space while controlling. Does the form play its jump/air animation (emoticon) or lift the legs (player form)? Does it land cleanly?
2. **A9 fall:** walk off a ledge. Does the fall animation play and does landing play the land animation?
3. **A7 bow:** hold a bow and keep right mouse pressed. Does the arm pull and the use pose appear on the controlled form, and does releasing shoot?
4. **A7 eating:** hold food and right-click. Does the eating pose play for the whole use time, and does it stop on release or on finishing?
5. **A7 shield:** right-click with a shield. Does the blocking pose appear on the form?
6. **A8 sprint:** hold Ctrl+W (sprint) on solid ground. Do sprint dust particles appear at the **controlled body**, and **not** at the replay's parked keyframe position?
7. **A8 after control:** leave control while the film plays a sprinting keyframe. Do the dust particles follow the replay again?
8. **Swing:** left-click in the air. Does the form swing its arm once per click?
9. Repeat 1, 3 and 6 with `fp` playback if you use it.

**First P13 test round (developer):** jump and fall OK in all cases (a player model not lifting its legs is vanilla behavior); sprint dust under control OK. Failing: swipe, bow pull, shield and eating pose on **non-actor** replays (emoticon and model forms; they work in actor mode), the `eating_arm_animation` setting having no effect on non-actor replays while actor-mode model forms animate eating regardless, and film-playback sprint dust only in actor mode, with a position lag and dust frozen while scrubbing (vanilla body dust). **Fixed already:** actor dust is now drawn from the keyframes and the body's own dust is suppressed (`ActorEntity#setSuppressSprintParticles`); non-actor dust needs `replay_sprint_particles` on. **Root cause found with the `ReplayDiag` log (`BBS_REPLAY_DIAG=1`):** the failing cases were *live control* of a non-actor replay. `FilmActorControl#toggleControl` used `player.copy(replayEntity)` for non-actor replays, and `IEntity#copy` pins the replay's recorded `PlayerAnimationState` on the player, so the real swing, bow, shield and eating state was ignored (actor replays were already cleared in P3). Fixed by clearing the recorded state after the copy and again when leaving control. Not yet covered: the same poses during **film playback** at ticks > 0 (the log only had tick 0).

For every ❌ note: form type (player / emoticon / BOBJ), whether the replay was Actor on or off, and what you saw instead. Lines that pass need no work.

### 6.3 Remaining work and status of the open items

| Item | Status |
|---|---|
| P0–P13 | ✅ Implemented and verified in game |
| P6 spectator helper (A5) | ✅ Done and verified; the `PUPPET` / `SYNC` action states (A4) were discarded |
| `sync_death_timeline` | ✅ P11: on by default, backed by the death ticks kept in `ActionPlayer` |
| A7 / A8 / A9 control parity | ✅ Verified in P13 (fixes: recorded state cleared on control, eating arm gate, dust from keyframes) |
| In-game checklist of §6.2 (B2, B3, B4, B6, F3 and the rest) | ✅ Covered by the developer's testing; no bugs seen |
| Native review of the 22-language strings | ⬜ Pending (least certain: ur, th, fa, he, az, ar) |
| Automated check for the recording domain (`clearFrom`, `bridgeRecordingFrom`, `sealPositionRecordingCut`) | ✅ `tools/checks/RecordingCutCheck.java`, run with `python tools/check_recording_cut.py` (starts the game and closes it); 9 cases pass |
| Mob capture, timeline toolbar, cross-world films (§5) | Out of scope |

### 6.1 Revised effort (reasoning level) per phase

Rationale: the code already exists and is proven in 2.2, so most phases are *transcription + wiring*, not design. The only real
reasoning cost is where 3.0's **server-authoritative actor** differs from the 2.2 dual-sync pipeline: there the 2.2 code cannot be
pasted and a mapping decision is needed. "Effort" is the recommended model reasoning level for that phase (the *Risk* column above
is about regressions, not thinking).

| Phase | Original | Revised effort | Why it can be lowered / why not |
|---|---|---|---|
| P0 | Low | **Low** | Pure checklist; mostly reading and in-game testing by the developer |
| P1 | Low | **Low** | Copy `isCameraRelative()` + panel toggle logic; one string (22 languages) |
| P2 | Low–Medium | **Low** | Mechanical: register keys, UI rows, copy the 19 existing translations and review them. The cost is volume, not reasoning |
| P3 | Medium | **Low–Medium** | A1, A2, A8, A10, A11 are self-contained code in `UIFilmController` that maps 1:1 onto `FilmActorControl`; `MouseAccessor`/`Window.centerCursor` are copy-and-compile. Only A1 (neutral player vs `copy`) needs a short look at `FilmActorControl#toggleControl` |
| P4 | Medium | **Medium → Low-Medium** | A6/A7/A3 are large but copyable; the part that needs thinking is A9 (animation velocity hint) because 3.0 samples limbs on the server. Split A9 out and treat it separately |
| P5 | High | **Medium** (was High) | Settings and logic exist in 2.2 (`pauseNaturalAnimations`, limb phase). Lowered because 3.0 keeps the playhead on the client side in `FilmEditorController` (it already runs a pausing loop) so the hook is smaller. Still needs one design decision: who owns the limb phase, client or server sampler |
| P6 | High | **Medium** (was High) | Adding `PUPPET`/`SYNC` enum values and handlers is mechanical once Decision 3 is approved; reasoning only for reconciling with `ActorPlaybackState` |
| P7 | High | **Medium–High** | Stays highest: death/revival and `sync_death_timeline` interact with 3.0's own death model (`ACTOR_REPLAYS.md`). P0 may delete half of it. Split into E1/E2/E5 (**Low–Medium**, new settings and tracks) and E3/E4 (**High**) |
| P8 | Medium | **Low–Medium** | `ReplayKeyframes` recording logic is domain code, portable with its own checks |
| P9 | Low | **Low** | Small self-contained fixes |
| P10 | Medium | **Medium** | Optional; unchanged |

Net effect: only E3/E4 (death sync) and the P5 ownership decision still need high reasoning; everything else can run at low or
medium. Suggested execution order for cheapest-first value: P0 → P1 → P2 → P3 → P9 → P8 → P4 → P5 → P6 → P7.

## 6.2 P0 baseline results (static code check done; in-game column pending)

Static findings (read from 3.0 `master`, no code changed):

| Item | Static result | Verdict |
|---|---|---|
| A11 prev-angle seeding | `PlayerUtils#teleport` sets yaw/head/body/pitch but **never** the `prev*` values (`PlayerUtils.java:34-37`) | **Port** (P3) — first look delta after teleport can lerp from the old look |
| G1 displacement-based limb swing | `StubEntity#update` derives limb speed from `x - prevX`, `z - prevZ` (`StubEntity.java:454-457`) | **Already present** — drop from P9; only re-test vX/vY/vZ keyframes in game |
| D6 step-sound spam when paused | No replay step-sound code exists in 3.0 at all | **N/A** — becomes part of the optional `replay_step_sound` setting (G3), not a bug fix |
| B4 equipment / enchanted stacks | `ActorInventory` holds stacks server-side (16 `ItemStack` refs); 2.2 bug was in client-side keyframe encode/decode | **Likely N/A**, confirm in game |
| E3 revival on seek | `ACTOR_REPLAYS.md` states seeking/looping/editor sync cannot revive a dead actor | **Different design**; `sync_death_timeline` (E4) would be a *new* option, not a fix |
| B3 undo with Actor on | `UIFilmUndoHandler` tracks `/actor` path changes for action sync (`:85`); no full-film respawn handling | **Test in game** |
| B2 position snap on bind | Server teleports from keyframes each tick | **Probably N/A**, confirm in game |
| B6 gizmo / picking with Actor | `BaseFilmController` already renders the gizmo path for `replay.actor` | **Test in game** |
| F3 Ctrl+Z after recording | Not inspected statically | **Test in game** |
| G2 chopped procedural anim when rendering | Not inspected statically | **Test in game** (render a film) |

### In-game checklist (developer runs; mark each ✅/❌)

1. **B2:** low FPS or first load: create a film with an Actor replay, press play, stop. Does the actor body sit on the replay position, no offset?
2. **B3:** Actor on, move keyframes, Ctrl+Z / Ctrl+Y several times. Does the actor follow, with no stale pose or duplicate?
3. **B4:** give the actor an enchanted item via equipment keyframes at tick 20, toggle Actor on/off at tick 0. Does the item survive?
4. **B6:** Actor on, open gizmo on the replay, scrub. Gizmo on the live actor, hidden or blocked once it dies?
5. **A (control):** enable actor control with an emoticon model. Release WASD: does it slide? Jump: does the jump animation play? Enter control: does the body rotation jump?
6. **D (pause):** Actor walking via keyframes, pause the timeline. Do legs keep moving? Same test with an emoticon model and a non-actor replay.
7. **C:** enable Actor and Relative together. Does the replay render at a wrong/offset position?
8. **E3:** attack an actor to death, scrub back before the death. Stays dead (documented)? Restart revives?
9. **F3:** record only rotation, then Ctrl+Z. Does it restore correctly?
10. **G1/G2:** non-actor replay with vX/vY/vZ keyframes standing still: ghost limbs? Render the film: choppy procedural animation?

Phase outcome: P9 loses G1; D6 moves to P2 (optional setting); every ❌ in the checklist selects what the later phases must actually fix.

## 7. Decisions needed from the developer

1. **Strategy:** adapt each behavior onto 3.0's server-authoritative actors (recommended), or re-introduce 2.2's dual-sync pipeline
   (large, and it would collide with `ActorPlaybackState`/`ActorInventory`).
2. **Spectator:** should the 3.0 film editor auto-spectate the player (A5)? If not, only the "playable while controlling" part is needed.
3. **Protocol changes** (`PUPPET`, `SYNC`, `recorderOnly`): acceptable for 3.0, or must the control work without new server states?
4. **Mob capture and the rest of §5:** confirm they stay out of this port.
5. **Strings:** reuse the 2.2 translations (19 languages) after review, and who supplies the missing ones (`az_az`, plus any 3.0-only language).

## Appendix: 2.2 commits by theme (hash, date, title)

**Actor control:** `09aecc044` 08-08 slide/slip (mixin removal, KeyboardInput) · `b85d8c16c` 08-08 slide/slip + settings backups · `4f08b400e` 08-08 stop smoothly ·
`9130ae45d` 08-08 swipe/shield (spectator helper) · `5dbde6835` 08-08 attack/break/place · `5a9829306` 08-10 procedural walk/stop · `4fa254192` 08-08 sprint particles ·
`38614b828` 08-08 freezes on the same place (PUPPET) · `ddf195f32` 08-14 right-click animation · `8334a54c5` 09-05 jump with emoticons ·
`56cbdec99` 09-16 / `c5deaa1da` 09-17 body rotation jumps (mouse capture) · `09b95413b` 09-16 Ctrl+Z after recording.

**Actor mode:** `8340f8cb5`, `0d3b57ce3` (undo desync) · `a470790b3` (low-end desync) · `2f42dd52d` (enchanted items) · `bc46d989e` (relative off) · `acf0757b6`, `d02041c49`,
`f0ff886c1`, `c606b72c4` (name tag, shadow) · `82243a11a`, `e1e8fec2a`, `60c81caff`…`c0b9bd5dd` (gizmo and picking) · `2474ee3b2` (pose sync).

**Pause animations:** `8bc5f5168`, `eca0c858c`, `a43a35a3b`, `43caa837f`, `2699e97c9`, `6103acf43`, `260ac459f`, `4e8d09b4`-series, `75230ec45`, `c1a75b3d6`, `7b076fa0c`,
`4e2465457`, `540844c62` · swipe: `8f6de9f29`, `ffa2cb15b`, `b0105f958`, `7c0d7381f`, `3f2d72d2b`, `e7c8bf538`.

**Damage / death:** `dcc503649`, `270397508`/`2af11c157`/`c373c13de`, `5d6650a59`, `403cf45e5`, `7ab35313f`, `8d0b37c44`, `c752e43dc`, `51dc7a27c`, `d3ccdbe29`, `989dceb4c`,
`99a7c1736`, `159074740`, `6a28d645c`, `10afc1928`, `b8bb7d311`, `9c5d24a60`.

**Recording:** `f382816c1`, `14313ce8b`, `eaeb0d720`, `75b1086db`, `6614b3fb6`, `0d905a945`, `5a291ec1b`, `4cf75ed05`, `80b30e8da`, `037210c6c`, `33b19e7a9`, `1aa6387ae`, `306cefc2e`.

**Stubs / procedural:** `a7b33f17a` (vX/vY/vZ ghost limbs) · `23152c7ab` (chopped animations) · `69c2c5479` (vanilla pose keyframe generation).

**First person:** `1a8a48224`, `3f63f0a79`, `a658c217f`.

### 6.4 Fixes found while testing P10

- **fp + Actor in the editor** produced no body: `ActionPlayer#updateReplayEntities` skipped every first person replay in a non-`NORMAL` playback, even with Actor on. Now only a `NORMAL` playback binds the replay to the player; the editor spawns an `ActorEntity` when Actor is on.
- **Stopping an fp playback** left the player's last sampled state running (sprint, sneak, item use, fall distance). `ActionPlayer#stop` now clears it, and `Films#stop(id)` releases the driven item use on the client.
- **Arrows** an actor shot are collected into its inventory (`ActorInventory#pickupProjectiles`; stuck arrows are detected by speed because the projectile's stuck flag is not public).
- **Eating / drinking sounds** are played with the recorded use ticks (`BaseFilmController#emitItemUseParticles`, vanilla cadence: from tick 7, every 4 remaining ticks), because the fp player no longer ticks its own item use while driven and stubs never had one.
- **Footsteps** (`replay_step_sound`): `emitStubMotionFx` now plays a step every 1 / 0.6 blocks walked on the ground, from the keyframe positions (2.2 relied on the recorded velocity and a fixed 8-tick beat, which stayed silent for slow walks), for actor and non-actor replays; it only accumulates while the film advances one tick at a time, so a parked playhead or a scrub is silent.
- **Rewinding** now forgets the executed action frames from the new position on (`ActorPlaybackState#forgetFrom`, called from `ActionPlayer#goTo`), so a replay shoots its arrow again when played forward after going back; `docs/ACTOR_REPLAYS.md` describes it.
- **Damage by tick** (`ActionPlayer#damageLog`, `ActorEntity#setDamageListener`): the health lost by each hit is logged by film tick and `goTo` restores the actor's health when the playhead goes back, so rewinding over the same hit no longer adds up to a death (the 2.2 silent HP dry run cannot be ported because `AttackActionClip` targets selectors in 3.0).
- **Hurt overlay** is now only applied to the model body: held items, spyglass, head items, armor, `ItemForm`, `BlockForm` and `StructureForm` use the plain overlay, like vanilla (`ModelFormDrawPipeline`, `ItemFormRenderer`, `BlockFormRenderer`, `StructureFormRenderer`). Armor, skulls and the elytra already used the plain overlay in their own code.
- **Combat dry run** (`ActorCombatPreview`, used by `ActionPlayer#syncCombatState`): the 2.2 silent HP simulation, adapted to selectors: the victim of an `AttackActionClip` is found from the recorded poses (target position + radius, or the ray from the attacker's eyes against the other actor replays), `DamageActionClip` hits its own replay, and the Invulnerable track is honored. It runs on every `goTo` (restart, forward and backward scrubs). The ledger now logs only damage that does not come from clips (live hits), so clip damage is never counted twice.
- **Editor spectator (P6, A5)**: see the P6 row. 2.2 solves the invisible colliding player this way (`EditorSpectatorHelper`) and also makes actor bodies solid only when their form has the hitbox on.
