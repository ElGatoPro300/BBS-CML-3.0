# Step Interpolation modifier — blueprint

> **Status:** **Blueprint written from a design conversation (decisions D-S1 to D-S14). S0 ✅ (read-only research, section 10): the assumptions of section 3 are confirmed or corrected there, and the phases of section 7 were adjusted to what the code showed. S1 ✅ (domain, section 11), S2 ✅ (panel, section 12; in-game verification pending). S3a ✅ (stack order, section 13), S3b ✅ (resample in a film, section 14; in-game verification pending). S4 ✅ (Limb scope, section 15; in-game verification pending). S5 ✅ (clips, section 16; in-game verification pending). S5b ✅ (components of a form property in a film, sections 17 to 19; the clip side was dropped, section 19; in-game verification pending). S6 ✅ (live hold, section 20; in-game verification pending). S7 ✅ (physics, section 21; in-game verification pending). S8 ✅ (mobs, section 22; in-game verification pending). S9 ✅ (form editor, section 23; in-game verification pending). S10 ✅ (closure, section 24). **All phases are implemented; the in-game verification of S2 to S9 is pending (checklist in section 24).**
> **Since 3.0.1** `StepTimeline` and `StepSettings`, named below, are `ModifierTimeline` (the loop) and `StepCoverage` (what a Step covers): phase SC2 of [modifiers-stack-core-blueprint.md](modifiers-stack-core-blueprint.md).
> Related: [how-to-modifier.md](how-to-modifier.md) (authoring contract), [modifier-effects-architecture-blueprint.md](modifier-effects-architecture-blueprint.md) (capabilities), [modifiers-sequential-composition-blueprint.md](modifiers-sequential-composition-blueprint.md) (stack order), [modifiers-shake-phase-blueprint.md](modifiers-shake-phase-blueprint.md) and [modifiers-replay-properties-scope-blueprint.md](modifiers-replay-properties-scope-blueprint.md) (bindings of the Shake), [modifiers-clip-workspace-blueprint.md](modifiers-clip-workspace-blueprint.md) (clip modifiers), [form-modifier-preview-clock-blueprint.md](form-modifier-preview-clock-blueprint.md) (the preview clock of the form editor), [enchant-glint-modifier-blueprint.md](enchant-glint-modifier-blueprint.md) (the most recent modifier, for the keyed scope and the UI conventions).

## 1. Problem

There is no way to make a form move "on twos" (stop-motion, low frame rate, snapped motion) without editing every key of every track by hand. Blender has it as the *Stepped Interpolation* F-Curve modifier, applied per curve. Here the wanted result is applied **to the movement of a form as a whole**: its pose, its properties and also the motion of the entity that carries it (position, `bodyYaw`, `pitch`...), in a film, in a clip, and **in game when a player is transformed into a form that carries the modifier**.

## 2. Idea

A modifier **Step Interpolation** (category Timing) with one parameter set (step size, offset) applied to a **set of targets**. The same value of the step is used for every target (decision D-S10).

Two techniques under one interface, chosen by where a value comes from:

- **Resample (keyed sources: film replay, clips, the preview clock).** The value of a channel is read again at the stepped time: `t' = floor((t - offset) / step) * step + offset`. Deterministic, free of state, scrubbing safe. Costs one extra read per target, and none when `t' == t`.
- **Hold (live sources: a transformed player, mobs, IK, physics).** There is no channel to read again, so the last value is kept and refreshed only when the step index (from the world time) changes. It needs a small state per rendered entity.

## 3. What exists today (assumptions to verify in S0)

| Piece | Where (to confirm) | Why it matters |
|---|---|---|
| Replay channels | `ReplayKeyframes`: `x`, `y`, `z`, `vX..vZ`, `yaw`, `pitch`, `headYaw`, `bodyYaw` (double channels) plus switches and sticks | The movement targets. Read in the code on the day of the design (ids confirmed). |
| Entity overlays of the Shake | `ModifierReplayOverlay#applyEntityChannelOverlays`, `FilmModifierPlayback#overlayEntityChannel(trackId, base, replay, tick, ...)` | A hook that receives the track id, the base value and the replay: a place where a resample can replace the value. |
| Clip overlays | `ModifierClipOverlay#sampleDouble(context, clip, channel, clipRelativeTick)`, `overlayFloat/Double/Boolean/Int` | Receives the channel and the tick: resample is possible. |
| Bindings of the Shake | `ModifierReplayBinding`, `UIModifierReplayBindingsSection`, `ModifierTrackPickInteraction`, `ModifierClipBindingPickSession` | The list and the picker to reuse. Today shown only for scopes where `isChannelOverlay()` is true. |
| Form editor picker | `UIModifierPanel#openFormValuePicker`, `ModifierFormPropertyCandidates`, `ModifierReplayBindingFromFormValue` | Lists **properties of the form**, not entity channels. |
| Limb selection | `UIModifierLimbSelector`, `LimbReach`, scope weights `scope/form` and `scope/limb` | Restrict the Pose group to bones. |
| Stack walk and capabilities | `ModifierStackWalk`, `ModifierEnv`, capability interfaces such as `IGlintModifier` | How a modifier is called in order. |
| Preview clock of the form editor | planned in `form-modifier-preview-clock-blueprint.md` | Source of the stepped time in the editor. |
| Trail in the form editor | `TrailFilmAxes`, `TrailCopies` | How an effect that needs motion gets it without a film (unknown: S0). |

## 4. Decisions

| # | Decision |
|---|---|
| D-S1 | Type `bbs:step_interpolation`, category **Timing**, scopes **Form** and **Limb** in forms and **Clip** in the clip workspace (forced, as the Shake). **No Replay scope.** |
| D-S2 | **Targets are a union** of three things: the active **groups (chips)**, the **bindings** (single channels) and, with scope Limb, the **chosen bones** (they narrow the Pose group only). |
| D-S3 | **Groups, by context.** Film (replay): **Movement** (`x y z yaw pitch headYaw bodyYaw`, and the velocities if S0 says they matter), **Pose**, **Properties**. Form editor: the same three (the setting is stored in the form and acts when a player is transformed). Clip workspace: a single group, **Clip tracks: every numeric track of every clip, whatever the clip is** (signed off: no manual list of clip types, so a future clip with numeric tracks is covered without touching the modifier). The type declares the groups of each context and the UI only draws what it gets. |
| D-S4 | **Groups are on by default** (adding the modifier already does something useful); a button *None* turns them all off, so "only `bodyYaw`" is: add, *None*, add the binding. A group can be keyed as a boolean, like the other keyed parameters. |
| D-S5 | **Bindings are not tied to a scope.** The section is always shown (a per-type option of the shared panel, S2), in every context. There is no scope Replay in the cycle of this type. Binding weights are keyed as in the Shake. |
| D-S6 | **Entity channels in the form editor.** The picker of the form editor gets a second section **Entity** with a fixed catalog of the smooth movement channels of `ReplayKeyframes` (no switches or sticks). The binding uses **the same id as the replay channel**, so one binding means the same thing in a film (resample) and live (hold). The list of form properties stays. |
| D-S7 | **Stack order (Blender-like).** Modifiers are applied in the order of the stack: those **after** the Step in the stack see the stepped time of the channels it covers; those before see the real time. |
| D-S8 | **Keyed parameters** (the project convention): step size, offset and the group switches go through the keyed parameter machinery, the exposed variables (`ExposedVariable`, 22-language descriptions) and the dope track. |
| D-S9 | **Step size** in ticks (float, at least 1) with presets *on 2s, 3s, 4s* (with 20 ticks per second, 2 ticks are 10 steps per second). **Offset** in ticks. |
| D-S10 | **One step for every target** (as the other modifiers). A step per channel is out of scope; it can be added later without changing anything else. |
| D-S11 | **First person is excluded.** The hold of the position and angles is never seen in first person: the modifier changes only the **drawn form**, not the camera, the hitbox or the real entity. |
| D-S12 | **Live hold is render-only and per rendered entity.** No mutable global state: the held values live in an object tied to the rendered entity or form instance, created and dropped with it. |
| D-S13 | **Preview of Movement in the form editor** is out of the first versions. The preview shows Pose and Properties through the preview clock; the Movement group is configurable and is shown with a short note ("no movement in the preview"). A **preview motion with presets** (spin, walk in a circle, turn the head) is an optional last phase. |
| D-S14 | IK, physics and mobs go with **hold** (they are live and stateful) in their own phases after the keyed base. |

## 5. Parameters

| Id | Type | Default | Note |
|---|---|---|---|
| `enabled` | bool, keyed | true | Package row. |
| `step` | float, keyed | 2 | Ticks per step. Presets 2, 3, 4. |
| `offset` | float, keyed | 0 | Ticks. |
| `group_movement`, `group_pose`, `group_properties`, `group_clip` | bool, keyed | true | Chips (`group_clip` is the one of the clip workspace). |
| bindings | list of `ModifierReplayBinding` | empty | With keyed weights. |
| bones | `targetFilter.targets` | none | Scope Limb. |

Description strings in the 22 languages, like every parameter.

## 6. Resample and hold, in detail

**Resample.** Where a hook already receives the channel (clip overlays) or the replay and the track id (entity overlays), the stepped value is `channel.interpolate(t')`. For the **Pose** and **Properties** groups the replay keyframes of the form are sampled at `t'`; with scope Limb the pose is read at both ticks and mixed **per bone** (only then). Several Step modifiers in a stack compose in order: the second one steps the already stepped time.

**Hold.** The held record is `(stepIndex, values)`; the step index is `floor((worldTime - offset) / step)`; when it changes, the values are read from the entity and stored; every draw in between uses the stored ones. Position is applied as an offset of the drawn form; angles replace the ones the renderer reads. Needs, in S0, the single point in the entity form renderers where these values are read.

## 7. Phases

| Phase | Level | Content | Done when |
|---|---|---|---|
| **S0** ✅ | **Low** | Read-only. Confirm every assumption of section 3: where replay channels, entity channels and clip channels are read for a draw; whether one hook can resample for film, clips and the editor clock; the shape of a binding for an entity channel and of a form-property binding; how the Trail gets motion in the form editor; the clip groups; where the renderers of entity forms read position and angles; how the panel gates the bindings section. Results written here. | A table of confirmed points and a decision per open one (section 10). |
| **S1** ✅ | **Medium** | Domain: `StepInterpolationModifier`, its type (registered, serializable), `StepClock` (the pure time formula, with the offset and the step), the exposed variables, the descriptor, strings of type and variables (22 languages), pure check. | The check covers the formula (edges, offset, step 1, fractional step), a round trip and the registration. |
| **S2** ✅ | **High** | Panel (the bindings section is gated by `scope.isChannelOverlay()` in several places, section 10 F6): step and offset, group chips (by context), *None*, the always-visible bindings section (the per-type option of the shared panel), the Entity section of the picker in the form editor, the limb tree for scope Limb, the description tooltip, the keyed switches. | The target set can be edited in the form editor, the film and the clip workspace. |
| **S3a** ✅ | **High** | The time-remap helper and the stack order: a capability for the type and one shared running tick for the walks that loop over a stack (`ModifierStackWalk`, `ModifierReplayOverlay`, `ModifierPosePlayback`, `ModifierClipOverlay`; section 10 F3). | A Shake after the Step is evaluated at the stepped time in each of those walks (pure check). |
| **S3b** ✅ | **High** | Keyed resample in a film: Pose and Properties (`applyProperties` at `t'` in the three branches of `startRenderFrame` and the editor controller), Movement (`replay.keyframes.apply` at `t'` with the previous values pinned to the current ones, only for the tracks the Step covers and only when the replay drives the entity), bindings. | A film with the Step steps the groups and the bindings; "only `bodyYaw`" works; walking animations are checked (section 10 F2). |
| **S4** ✅ | **Low-Medium** | Scope Limb: per-bone mix of the pose read at two ticks. | Only the chosen bones step. |
| **S5** ✅ | **Low-Medium** | Clip workspace: resample of clip channels, the clip groups. | A clip keyframe value (any numeric one) steps. |
| **S5b** ✅ | **Medium-High** | **Components of a form property in a film** (sections 17 to 19): a binding of the Step that lists the shape keys (or any components the factory offers) of a form property steps only those. The clip side of the plan (bindings on components of a clip track, the Shake delta per component) was **dropped**: no clip has such a track (section 19). | A Step binding on one shape key of a form property steps that key only. |
| **S6** ✅ | **High** | Live hold for a transformed player and for entity forms: a held-values `IEntity` decorator and an offset of the matrix in `MorphRenderer` (section 10 F7), state on the form renderer (the `trailLive` precedent), not in first person, no global state. Also the animation states of a live morph (`StatePlayer`, resample). | A player transformed into a form with the Step and Movement on sees a stepped position and `bodyYaw`; first person stays smooth. |
| **S7** ✅ | **Medium** | Physics with hold (feed `ModelPhysicsRuntime.apply` a held transition and entity; IK needs nothing, it is solved from the stepped pose, section 10 F11). | An IK or physics form steps; scrubbing limits written down. |
| **S8** ✅ | **Low** | Mob forms: held age and partial tick for the animations that do not come from movement (`MobFormRenderer` copies the getters of the `IEntity`, so the decorator of S6 already covers most). | A mob form steps. |
| **S9** ✅ | **Low** | Form editor: the preview clock (`ModifierPreviewClock`) stepped for the modifiers after the Step and for the animation states editor; the note on Movement. | Pausing the preview shows one step; playing shows the steps. |
| **S10** ✅ | **Low** | Closure: README row, the how-to note, checklist verified. Optional afterwards: preview motion with presets (D-S13). | Checklist verified. |

## 8. Verification (every phase adds its own to this list)

- The formula at the edges: `t` exactly on a step boundary, negative `t`, `step` of 1, fractional `step`, an offset larger than the step.
- Film: Movement, Pose and Properties together; each group alone; a single binding (`bodyYaw`) with the groups off; the same in a clip workspace.
- Stack order: Step then Shake, Shake then Step.
- Keyed groups and weights: the Step active only for a segment.
- Form editor: the picker lists form properties **and** the entity channels; the same binding steps in a film and live.
- A transformed player: Movement on (position held, first person smooth) and off.
- Undo and redo of the target set; the panel keeps its scroll and focus rules of the other modifiers.

## 9. Risks and open points

- **The single hook for the keyed technique is an assumption.** If replay pose and entity channels are read in more than one place, S3 grows (one hook per place).
- **Hold needs a point in the renderers** where position and angles are read; if there are several, S6 grows and the first-person exclusion must be repeated.
- **Hold is not reproducible when scrubbing backwards** (like physics today). Accepted and documented.
- **The clip groups are not defined** until S0 lists the clip types and their numeric channels.
- **The shared panel assumes scope and bindings go together.** The per-type "always show bindings" option can touch the weights logic; S0 checks it before S2.
- **Translations** of the new strings are written by the assistant and need review by native speakers.

## 10. S0 results ✅ (read-only, October 2026)

Read in the code; each item says what was confirmed and what it changes.

**F1. Pose and Properties of a film.** `BaseFilmController#startRenderFrame` computes `propertyTick = tick + delta` (fractional) and calls `replay.properties.applyProperties(form, propertyTick)` followed by `FilmModifierPlayback.apply(form, replay, propertyTick)`, in **three branches** (the entity form, the actor form, the player morph). `FilmEditorController` (lines 240 and 276), `FilmAnchorSampler`, `TrailFilmRenderer` and `FilmGizmoDrag` call it too. The stepped tick `t'` is a float, so resampling is `applyProperties(form, t')`. The three branches of `startRenderFrame` are the places to change; the others (gizmos, anchors, Trail) must use the same `t'` or their result disagrees with what is drawn. Confirmed.

**F2. Entity channels of a film.** `BaseFilmController#applyReplay` (line 741) runs `replay.keyframes.apply(ticks, entity)` at an **integer** tick, which sets the current values and the previous ones (the values at `tick - 1`, with `getPrev` pinning previous to current when the key is `CONST` or `STEP`), and the renderer lerps with the partial tick. A stepped value therefore needs `apply` at `t'` **and previous pinned to current** (a snap, as the constant keys already do), or the render lerp smooths the step. Then `FilmModifierPlayback.applyEntityChannels` (Shake overlays) runs. Other readers of the channels bypass `apply`: the walking animation reads `x` at `localTick` and `localTick - 1` (`BaseFilmController` 455, 458, 623, 637, 694). **Risk:** with Movement stepped, the walking animation derived from those reads steps too (legs freeze between steps). It is consistent with the intent, but it must be decided in S3b. The Shake restricts the transform tracks it writes to the ones it is bound to (`entityTransformTracks`, only `x y z yaw pitch headYaw bodyYaw`) because writing every entity froze walking animations and overwrote the actor the player controls; **the Step must do the same** (`entityTransformTracks` only looks at `ShakeModifier` today).

**F3. Stack order.** `ModifierStackWalk#walkStack` visits the modifiers in order and gives each one `ticks.getOrDefault(modifier, baseTick)`: a per-modifier tick map already exists (`ModifierPlaybackFrame#modifierTicks`, set by the Trail copies; "the stack position and any Trail timing are applied by the caller"). A Step can keep a **running tick** in that loop and give the next modifiers the stepped one. But four loops read stacks, not one: `ModifierStackWalk`, `ModifierReplayOverlay` (the property and entity walks, around line 488), `ModifierPosePlayback` (231) and `ModifierClipOverlay#resolveDelta` (its own loop over `film.clipModifiers` at `filmTick`). S3a adds a shared helper so the four agree. The order also has a head / form / tail split (`ModifierEvaluationOrder`): the rule "after the Step in the stack" must follow that merged order.

**F4. Clips.** 29 call sites in 9 files use `ModifierClipOverlay`. Two shapes: (a) `sampleDouble/sampleFloat/sampleBoolean(context, clip, channel, tick)` (`KeyframeClip`, `CurveClip`, `RemapperClip`): the channel and the tick are at hand, so a resample is one change in the helper; (b) `overlayDouble/Float/Int/Boolean(context, clip, trackId, base)` with a value already read (`EffectsClip`, `HudProperty`, `HudLayout`, `ImageClip`, `VideoClip`): the tick is read by the caller before the call, so each of these sites needs a stepped tick before it reads (a helper `trackTick(context, clip, trackId, tick)` and one call per site). `DollyClip`, `PathClip` and `IdleClip` have no channels (they interpolate points) and cannot be covered. **Clip group (signed off): one, *Clip tracks*, for every numeric track of every clip** (not a list by clip family). S5 must find the tracks generically (the channel-based reads of the clips already go through the helper or a few call sites), so a new clip type is covered by the same group. The Shake clip works with deltas (`resolveDelta`); the Step does not fit that pipeline and needs its own hook.

**F5. Binding shape.** `ModifierReplayBinding` has `kind`, `targetPath`, `clipId`, `timelineFamily`, `channels` and `bones`. A replay entity channel is `kind = NUMERIC_TRACK` with `targetPath` equal to the channel id (the transform set above); `CLIP_NUMERIC_TRACK` carries a `clipId`; the form-editor picker (`ModifierReplayBindingFromFormValue`) makes `FORM_VALUE` or `POSE_TRACK` bindings only. So the **Entity section of the picker** (D-S6) builds a `NUMERIC_TRACK` binding with the channel id, the same shape a film track pick makes. Not read: the exact `timelineFamily` the track pick writes for position and rotation (S2 reads it before writing the factory).

**F6. The panel gates the bindings by scope.** `scope.isChannelOverlay()` decides whether the bindings section is mounted in `UIModifierPanel` (`resyncTimelineChrome`, `refreshScopeChrome`), in `UIModifierReplayBindingsSection` (lines 93 and 107) and in the timeline (`UIModifiersTimelineView` 550), and the scope has its own keyed weight `scope/replay`. A per-type option "bindings always shown" has to touch all of them, plus the sheet builder of the companion tracks. Feasible, a handful of places; the weights of the scope for a type with no Replay scope need a check (the `scope/replay` channel must simply not exist for it).

**F7. Live entities.** The player is drawn by `MorphRenderer#renderPlayer` (called from a mixin of `PlayerEntityRenderer`) and entity forms by `MorphRenderer#renderLivingEntity`. Vanilla has already moved the matrix to the **interpolated position** when they run; they then rotate by the lerped `bodyYaw` and render the form with `FormRenderingContext.set(ENTITY, morph.entity, ...)`. So: (a) a held **position** is a translation by `held - current` right there; (b) a held **angle** can replace the value read there; (c) everything else reads the `IEntity` (`MobFormRenderer` copies `getHeadYaw`, `getPitch`, `getX/Y/Z`, `getAge` into a vanilla mob), so a **decorator `IEntity`** that returns the held values covers mobs, the Molang and the procedural animators with one object. The live per-entity state has a precedent: `renderer.trailLive` (`TrailLiveState`, reset when there is no Trail), with the clock `living.age + partial`. The held record goes in the same place. **First person:** the body is drawn by the vanilla player renderer, which does not draw the own body in first person; whether the form is drawn in some first-person path (the hands, `BBSModClient` line 374) is to check in S6 before claiming the exclusion is free.

**F8. Form editor.** `UIFormEditor` has a `ModifierPreviewClock` (advance, reset, `armPreviewTree(form, previewClock.getTime())`): the stepped time source for the preview exists. A form in the editor has **no keyed pose or properties** (those exist in the animation states editor, `state.properties`, and in films): the Step in the preview steps only the modifiers after it in the stack, and in the states editor `applyStateForSampling` resamples the state properties.

**F9. Live morphs with animation states.** `StatePlayer#assignValues` applies `state.properties.applyProperties(form, tick + transition, blend)`: keyed, so a resample applies to a transformed player with states, with no hold.

**F10. Trail precedents.** In the form editor the Trail draws "the same form with its modifiers evaluated further back on the preview clock" (`TrailPreviewRenderer`): a time remap, no baked motion. Live it records a history per entity (`TrailLiveState#record`) with the clock `age + partial`. The Step needs neither a baked pose nor a history: resample (keyed) or hold (live).

**F11. IK and physics.** `ModelIKRuntime#apply` solves from the posed model with the controller targets of the form: **deterministic**, so a stepped pose or stepped targets give a stepped IK with no work. `ModelPhysicsRuntime#apply(entity, model, form, transition, matrix)` is stateful (it has `checkpoint`, `rewindToCheckpoint`, per-instance chain state). Both are called from two places (`ModelFormWorldDraw` 130-131, `ModelFormUiPreview` 99-100). Hold for physics = pass it the held entity and a held transition so it advances at step boundaries.

**F12. Naming.** `Interpolations.STEP` and `CONST` already exist as the interpolation of one key (`BaseInterp("step")`). The modifier name "Step Interpolation" can be confused with it; the UI string should say what it does and the id stays `bbs:step_interpolation`.

**Decisions of S0.**
- D-S3 gets the clip groups of F4 as the proposal to sign off.
- D-S5 stays, with the cost of F6 recorded (several places and the companion tracks).
- D-S12 is refined: the held record lives on the form renderer, as `trailLive` does.
- D-S11 is refined: the exclusion of first person is checked in S6 (F7), not assumed.
- New open point: whether the walking animation of a film follows the stepped movement (F2). Proposal: yes, it follows the movement that is drawn.

## 11. S1 implementation notes ✅ (domain only)

**Files.** `modifiers/step/`: `StepClock` (the pure grid), `StepGroups` (ids of the four groups and the movement channels), `StepSettings` (the record the modifier says at a tick), `StepModifier`, `StepModifierType`, `StepVariables`. Client: `StepModifierClientDescriptor` (name, the `INTERP_STEP` icon, no inspector yet: `createEditorPanel` returns `null` until S2). Registered in `BuiltInModifierTypes` and `ModifierClientDescriptors`.

**Type.** Id `bbs:step_interpolation`, category Timing, scopes Form and Limb, `supportsClipModifiers()` true, `supportsKeyedScopeWeights()` true (nothing reads the weights until S4). Keyed parameters: `step` (first, a float curve for the compact package track), `offset`, the four groups and `enabled` (package row; the rest are child rows). Every one is a declared variable.

**Clock.** `stepped(t, step, offset) = floor((t - offset) / step) * step + offset`, with the step clamped to 1..1000, and a step or an offset that is not a number falling back to 2 and 0; a tick that is not a number is returned as it is. `index(...)` is the number of the step (what the live hold of S6 refreshes on). Checked: edges, offset, negative ticks, step 1, out-of-range steps, monotonic and idempotent over a range, and that the index changes exactly where the stepped tick does.

**Settings.** `StepModifier#settings(keyContext, maps, tick)` reads the keyed values with the Variables rules in force (`ModifierParamResolver`), as the Glint does; `isActive` is `!muted && keyed enabled`.

**Strings.** The type name, its description (the hover tip of section 36 of the Glint blueprint) and the six variables (names and descriptions), 14 strings in the 22 languages. Written by the assistant; not reviewed by native speakers (the ones to look at first: Thai, Urdu, Persian, Hebrew, Azerbaijani, Hungarian, Vietnamese).

**Checks.** `tools/check_step.py` (`StepCheck`) and `check_modifier_type_contract.py` pass; the project compiles.

**The existing `step` interpolation (asked in S1).** `Interpolations.STEP` is the interpolation of **one key** (a `BaseInterp` with three arguments: the number of steps, an easing amount and a rounding function). Between key A and key B it quantizes the progress of the segment into that many jumps. So: (a) it works only on keyed channels and key by key (every key has to be edited, and each segment has its own steps, not a common grid in time), (b) it cannot reach a value that is not a channel (live entity values, physics, a transformed player), (c) it does not align different tracks: a segment of 7 ticks with 3 steps and one of 10 ticks with 3 steps do not step on the same ticks, and (d) it changes the data of the keys instead of being a switch you can keep, stack or key. The modifier needs the opposite: one grid of time shared by every target, applied without touching the keys. **Decision: the modifier does not use it.** It stays useful as a per-key tool and `ReplayKeyframes#getPrev` already treats it as a snap (previous equals current); S3b reuses that idea (pin previous to current) for stepped movement. The UI name should not suggest that it replaces the interpolation (F12 of section 10).

## 12. S2 implementation notes ✅ (panel and targets; in-game verification pending)

**Shared panel (the cost of F6, smaller than feared).** A new option of the type, `IModifierType#alwaysShowsBindings()` (default false; true for the Step), and one gate, `ModifierBindingChrome.shown(modifier)` (= the scope is a channel overlay, or the type asks for it). The places that decided by `scope.isChannelOverlay()` now ask the gate: the mounting of the chrome (`remountFilterChrome`), the resync (`resyncTimelineChrome`, with `showBindings` instead of `channelOverlay` for the bindings and the mask kept for non-overlay scopes), the *add binding* action, the bindings section (`UIModifierReplayBindingsSection#resyncFromSink` and `rebuild`) and the sync token of the timeline view. For the other types nothing changes (the mask is still shown outside overlay scopes and the bindings still only inside them). The weights of the scope (`scope/replay`) and the companion fold policy were left as they are: the Step has no Replay scope, and its bindings companions start collapsed.

**Entity channels in the form editor picker.** `IModifierType#getEntityChannelCandidates()` (default none; the Step returns `StepGroups.MOVEMENT_CHANNELS`) adds `entity/x`, `entity/y`, `entity/z`, `entity/yaw`, `entity/pitch`, `entity/headYaw`, `entity/bodyYaw` to the list of `openFormValuePicker`, after the properties of the form. A pick builds the binding with `ModifierReplayBindingFromFormValue#createEntityChannel(id)`: kind `NUMERIC_TRACK`, `targetPath` = the channel id, family `player`, channels `*`, the shape of a pick of the same track in a film (F5). The picker raises the empty-list error only when there is nothing at all to offer.

**Panel.** `UIStepModifierPanel`: the step (1 to 1000) with presets 2, 3 and 4 (buttons with the number), the offset, the targets section with the four group toggles (the clip workspace shows only *Clip tracks*; a form or a film shows Movement, Pose and Properties) and the **None** button (all groups off in one undo step). In a film or a state the values are keyed through the sink (`writeFloat` / `writeBoolean`); in the form editor they are stored. Bindings and, in the Limb scope, the bone tree come from the shared panel. Tooltips are the descriptions of the variables. Strings: *Targets* and *None* in the 22 languages (the rest was added in S1).

**Not read by anything yet.** The groups, the bindings and the bones are data until S3: the modifier can be added, edited and saved, and it changes nothing visible.

**Verify in game.** Add the modifier in the picker (Timing); the panel in the form editor, in a film (keys on the step and on the toggles) and in the clip workspace (only *Clip tracks*); *None* then a binding of `entity/bodyYaw` from the *Pick a value* button of the form editor (and the list also shows the properties of the form); a binding added in a film with the track pick (any scope); Limb scope shows the bone tree and the bindings; the other modifiers keep their panels (Shake bindings in Properties, masks in Form, Color Mask).

## 13. S3a implementation notes ✅ (the time in the order of the stack)

**The helper.** `StepTimeline` (pure, in `modifiers/step`) answers three questions in the order of a stack, composing every active Step it passes: `formTime` (the pose and the properties of the form: Steps outside the clip workspace with Pose or Properties on), `channelTime` (a numeric channel of the entity: Steps with Movement on and the channel in the movement set, or a binding of the Step on that channel) and `clipTime` (a clip track: Steps of the clip workspace with the clip group on, or a binding on that clip and track). `until` is the modifier that asks (the Steps before it apply); `null` asks for the time of the value itself (every Step applies; S3b uses it to read the pose, the properties and the channels). A Step's own keyed settings are read at the running tick, a muted or switched-off Step is skipped, and `hasStep` lets a walk skip the whole thing when the stack has none.

**The four loops.** The modifier tick that each walk already took from the Trail copy map (`ticks.getOrDefault(modifier, tick)`) now goes through the helper afterwards, so a Trail copy and a Step compose:
- `ModifierStackWalk` and `ModifierPosePlayback` (the Form and Limb effects: pose, color, outline, glint, trail...): `formTime`, over the stacks in the order the walk visits them (head, ancestors, the form, tail; `ModifierStackWalk#stepOrder` builds that list only when a Step is present).
- `ModifierReplayOverlay`: `formTime` for the property overlays and `channelTime` for the numeric channel deltas (Shake bindings on `bodyYaw`, `x`...).
- `ModifierClipOverlay#resolveDelta`: `clipTime` for the Shake clip bindings.
Nothing changes for a stack with no Step (no allocation, same ticks).

**Rule recorded.** The Limb scope of a Step (its bones) is not applied to the time of other modifiers yet (S4 narrows the Pose group); the form time uses the groups only.

**Checks.** `StepCheck` now covers the order (before and after, the value itself), no Pose and no Properties, muted, two Steps composing (4 then 3 on 11.5 gives 8 and then 6), Movement and its channels, Movement off, a binding on a channel, the clip group, a Step of the clip workspace not touching a form, clip bindings by clip and track. The contract, glint, outline, color, rules, replay order and target override checks pass; the project compiles.

**Verify in game (nothing visible yet, only the effect on a modifier after a Step).** A Shake or a keyed Glint placed after a Step with Pose or Properties on animates on the steps; placed before it, smoothly; a Shake with a `bodyYaw` binding after a Step with Movement on shakes on the steps; a Step in the clip workspace steps a clip Shake binding.

## 14. S3b implementation notes ✅ (resample in a film)

**Pose and Properties.** `FormProperties#applyProperties(form, tick, blend, ChannelTick)` reads each channel at the tick a callback gives (the old overloads pass none). `FilmModifierPlayback#applyProperties(replay, form, tick)` is the film's entry: with no Step in the stack of the replay it is the plain call; with one, each channel is read at `StepTimeline#propertyTime`: the **Pose** group for a bone track or a whole pose, the **Properties** group for the rest, or a binding of the Step on that property (`FORM_VALUE`, by stable path) or on that bone of that pose (`POSE_TRACK`, empty bones = all). The three branches of `BaseFilmController#startRenderFrame` (the entity form, the actor form, the player morph) use it. The stack is the one of the form the replay plays plus the context stack of the replay (`ModifierEvaluationOrder.merge`), the same order the walks use.

**Movement.** `ReplayKeyframes.ChannelTime` (`of(channel, tick)` and `steps(channel, tick)`; `NONE` by default) is the new fourth argument of `ReplayKeyframes#apply`: each of `x y z yaw pitch headYaw bodyYaw` (and the velocities, with the time of their axis) is read at its own time, and a stepped channel gets **previous = current** so the render does not lerp it (a snap, as `getPrev` already does for constant keys). `FilmModifierPlayback#movementTime(replay, form)` builds it from `StepTimeline#channelTime` and `#channelCovered` (Movement group on and the channel in the movement set, or a binding on the channel). `BaseFilmController#applyReplay` uses it only when `replayDrivesEntity(entity)`, and the film editor controller only for entities the player does not control (not for the controlled actor, which the player moves). The overlays of the Shake run after, as before.

**Where it does not reach (decided here, for S6).** Real entities that the film moves in the world (actors, the player's own body: `syncActorAngles`, `syncPlayerAngles`, the `player.move` of the motion code, the walking sounds and dust that read `x` and `x - 1` straight from the channels) keep the real movement: only the **drawn** replay entities (the stubs of the film and of the editor) step. A form drawn on a live entity steps with the hold of S6. The onion skins, the gizmos, the anchors and the Trail copies keep the real keys (they show the keys, not the result).

**Checks.** `StepCheck` covers the time of properties and poses separately, the bindings by property and by bone, and `channelCovered`. `ReplayKeyframes` could not be built in the pure check (it needs the Minecraft registries), so its stepped read and the snap are **in-game checks**. The contract, glint, replay order and action checks pass; the project compiles.

**Verify in game.** A film with a Step (defaults): the pose, the properties and the position and angles of the replay entity step every 2 ticks; each group off in turn; *None* + a `bodyYaw` binding steps only that angle; a binding on a form property (from the form editor picker) steps only it; a pose binding with a bone steps only that bone; the entity does not slide between steps (no lerp) and the walking animation of the stub (which uses the recorded velocity, stepped with its axis) still plays; a Shake placed after the Step shakes on the steps (S3a); the controlled actor in the editor is not stepped; gizmos and onion skins show the real keys.

## 15. S4 implementation notes ✅ (the Limb scope narrows the Pose group)

**Rule.** The scope of the Step only decides which bones the **Pose** group reaches (`StepTimeline#propertyTime`, new `prefix` argument and `reachesPose`): with the **Form** weight on (the stored scope or the keyed `scope/form`) every bone steps; with only the **Limb** weight on, the bones the user chose (`limb/<bone>` targets, with their keyed weights, through `LimbReach`) step, and choosing the form itself (`self`) reaches every bone. The weights are read the way the Glint reads them (a weight above the epsilon counts: stepping is a time, it is not blended). The **Properties** group, the bindings and the Movement group do not depend on the scope.

**Why per channel is enough.** `FormProperties` applies each bone track as its own channel and adds its transform to the pose, so reading a chosen bone at the stepped time and the others at the real time needs no mix of two poses (the plan of section 7 expected one): each channel is already independent.

**Nested body parts (added after the first S4).** The pose of a nested body part is placed by the chain of persistent ids of its property path (`FormPropertyPaths#toStable`, `a/b/pose`), turned into the prefix the limbs are written with (`StepTimeline#limbPrefix`, `bp/a/bp/b/`), so the Limb scope reaches the bones of a body part that is chosen (`bp/a/limb/arm`) and, choosing the body part itself (`bp/a/self`), all its bones; the same bone name in the form or in another body part is not reached. A pose whose path cannot be placed (`null` prefix) is read in real time in the Limb scope and steps as before in the Form scope. The bones of a form that has no pose track in the replay have nothing to step.

**Checks.** `StepCheck`: a chosen bone steps, another one does not, `self` reaches every bone, the Form scope reaches every bone, an unplaced nested pose is not stepped in the Limb scope, and the Properties group is the same in both scopes.

**Verify in game.** In a film with a posed model: a Step in the Limb scope with one bone chosen steps only that bone while the rest moves smoothly; check and uncheck bones; `self`; the Form scope steps every bone; keying the scope between Form and Limb.

## 16. S5 implementation notes ✅ (clips)

**One helper.** `ModifierClipOverlay#trackTick(context, clip, trackId, clipRelativeTick)` returns the clip-relative tick a numeric track is read at. It asks `StepTimeline#clipTime` (section 13) for the film time of that clip and track (every Step of the clip workspace with the *Clip tracks* group on, or a binding on that clip and track, in the order of the stack), and moves the clip-relative tick by the same amount (`relative - (filmTick - steppedFilmTick)`), so the clip keeps its own start and the grid is the film's, shared by every clip. Nothing is changed when the film has no Step, the clip does not contain the film tick (the same gate as the Shake deltas) or the track has no id. The rules in force are prepared first (as the Shake clip deltas do), so a rule can drive the step.

**The sites.** The channel-based helpers `sampleDouble`, `sampleFloat` and `sampleBoolean` apply it themselves, which covers `KeyframeClip`, `CurveClip` and `RemapperClip` with one change. The sites that read the channel before calling `overlayX(context, clip, trackId, base)` call it before reading: `ImageClip` and `VideoClip` (`valueDouble`, `valueBoolean`), `EffectsClip` (animated mode), `HudProperty#sample` (the HUD, hotbar and boss bar properties, discrete or not) and `HudLayout#value`. No list of clip types: any track that goes through these paths is covered by the group, and a new clip type that reads its numeric tracks through `sampleX` or calls `trackTick` before its read is covered without touching the modifier. A clip whose channel is read in a way that does not pass through one of them (a texture or color track, a path or a dolly, which interpolate points) is not covered.

**Checks.** The clip classes need the Minecraft registries, so the helper cannot be built in the pure check: the film-time part (`clipTime`) is in `StepCheck` since S3a, and the rest is an **in-game check**. The project compiles; the contract, glint and replay-order checks pass.

**Verify in game.** In the clip workspace add a Step (the group *Clip tracks* is on): a keyframe clip (camera x, y, z, yaw, pitch, roll, fov), an effects clip, an image and a video clip, a HUD, a hotbar and a boss bar step every 2 ticks of the film while the clip keeps its start; two clips at once step on the same grid; the group off and only a clip binding steps only that track of that clip; a Shake bound to the same track after the Step shakes on the steps (S3a); a clip that is not under the playhead is not affected.

## 17. S5b plan: clip bindings on factories with several numeric values (new phase)

**Why.** In the replay scopes a binding can point at **one component** of a factory that holds several numbers (a transform has T, R and S; a pose has its bones and components): the binding keeps the ids in `channels` and the provider of the factory (`IOverlayChannelProvider`, `KeyframeOverlayChannels`) says which components exist. In the clip workspace a binding is a `CLIP_NUMERIC_TRACK` on a **scalar** channel only: `ModifierClipBindingEligibility` accepts `double`, `float`, `int`, `long` and `bool` and leaves out pose, shape keys, color, string and link. A clip track with several numbers cannot be bound by a component, so neither the Shake nor the Step can be aimed at one of its values. This is a limit of the **Clip scope of every modifier**, so the fix is not specific to the Step: the Step is the first user that asks for it, and the Shake benefits from the same change.

**Scope of the phase.**
1. **Research (read-only, first).** List the clip tracks in the code and their factories (`KeyframeClip`, `EffectsClip` and its color channels, `HudProperty` generics, `ImageClip`, `VideoClip`, `CurveClip`, `RemapperClip`, and any `ValueChannels` or generic track): which are scalar, which have a provider with several components, which have none. Decide with the list which factories become eligible (the ones that already have an overlay provider) and which stay out (strings and links).
2. **Eligibility and data.** Extend `ModifierClipBindingEligibility` to the factories with a provider; `CLIP_NUMERIC_TRACK` uses `channels` as the replay kinds do (empty or `*` = every component, as today for a scalar). Saved bindings keep working: a scalar track has the single default component, so existing data does not change.
3. **Picker.** The clip pick (`ModifierClipBindingFromSheet`, the wizard and `UIModifierReplayBindingRow` for the Clip kind) shows the components of the track as the replay one does, with the defaults the provider gives.
4. **Shake clip deltas.** `ModifierClipOverlay#shakeClipDelta` (and the delta that is added to a base value) works per component: today `selected.contains(SCALAR) || selected.contains(trackId)` decides a scalar; for a multi-value factory it adds the delta to the components that are selected, through the provider that already exists for the replay.
5. **Step on a component.** A channel is read at one time, so a track cannot step a single component by changing its time. For a binding on a **component** the Step reads the track at both times (the real and the stepped one) and takes the stepped value only for the selected components, through the same provider (the way S4 mixes bones). A binding on the whole track, or the group, still reads the whole track at the stepped time. `StepTimeline#clipTime` gets the component set as one more argument; the read sites change from `trackTick` to a mix helper where they hold a multi-value track.
6. **Where the track is read.** The sites of S5 that read a scalar are unchanged; the ones that read a multi-value track (to be listed by the research) call the mix helper.

**Shape keys (asked).** The shape keys track (`ShapeKeys`, the factory `shape_keys`, a map from the name of a shape key to a number) is a factory with numeric components, with an overlay provider, and the replay scopes already bind it (`FORM_VALUE` on `shape_keys/<name>`). No clip of today has a shape keys track (the clip classes do not use it), so in the clip workspace it enters through the rule of the phase: **any factory that has a provider is eligible**, shape keys among them, and a future clip that holds one is covered with no more work. The research confirms it with the list. The component of a shape keys track is the **name of a shape key** (the ids come from the model), as the replay bindings already do.

**The same mix for form properties in a film (found while planning).** In S3b a binding of the Step on a form property steps the **whole** property (the channel is read at one time): a binding on one shape key, or on the translation of a transform, steps the whole shape keys or the whole transform. The mix of S5b item 5 (read at both times, take the stepped value only for the selected components, through the provider) applies the same way to `FORM_VALUE` bindings of a film, so the phase also changes `FormProperties` (the callback gets the components) and `StepTimeline#propertyTime`, and the film site of S3b.

**Out of scope.** Pose-like clip tracks if the research finds none; a clip type that does not exist yet (it will use the same path); strings and links.

**Checks.** The pure parts (eligibility by factory, the selection of components, the mix of two reads by components) in a check; the rest in game.

**Risks.** The Shake clip pipeline works with scalar deltas (`resolveDelta` returns a float per track id): a per-component delta needs a result per component, so `clipTrackDelta` may need a richer return type. Decide it in the research before changing the interface of `IChannelModifier`.

**Order (decided).** It is done **right after S5 and before S6**.

## 18. S5b implementation notes ✅ (components of a track, in clips and in films)

**Research (read-only, first part of the phase).**
- The overlay providers (`IOverlayChannelProvider`) are the scalars (boolean, double, float, integer, long: the single component `*`), **pose** and **shape keys**. Transform, color, string and link have none.
- No clip of today holds a pose or a shape keys track: the tracks are found by scanning the value tree of the clip for `KeyframeChannel`s (`ModifierClipBindingEligibility`), filtered by an explicit allowlist, so a new clip type is picked up as soon as its channel has an allowed factory. The clip colors (the color tracks of the effects, image and video) are not overlayable (no provider) and are not part of this phase: a Color provider would be a new feature.
- The clip binding already stores `channels` and its factory already used `provider.defaultOverlayChannels(sample)`; what was missing was the allowlist, the picker rows and the use of the components in the Shake and in the Step.

**Done.**
1. `ModifierClipBindingEligibility`: shape keys join the allowlist (pose stays out until a clip holds one); `findTrack(clip, id)` is public.
2. `UIModifierReplayBindingRow#numericChannelOptions`: for a clip binding the components come from the factory and the first key of the track (as for a form value), so the row lists the shape keys, not only the ones saved with the binding.
3. Shake in clips: `IChannelModifier#clipComponentDelta`, `ShakeModifier` implements it through `ModifierClipOverlay#shakeClipDelta(shake, clipUid, trackId, componentId, env)` (the scalar one is the same with the id of the track as the component), `resolveDelta(film, clip, trackId, componentId, filmTick)`, and the helper `overlayComponents(context, clip, trackId, value, provider, factory)` that adds the delta to every component and copies the value when something changes.
4. Step in clips: `StepTimeline#clipTime(..., componentId, tick)` (the group and a binding on the whole track step the whole track; a binding that lists components steps only them; a binding with `*`, the id of the track or no components is the whole track, as before), `ModifierClipOverlay#trackTick(..., componentId, tick)` and `interpolateStepped(context, clip, channel, t, fallback)`, which reads the track at its stepped time and each component at its own (copying the value before mixing, because some factories return a shared instance).
5. Step in films: `StepTimeline#propertyComponentTime` and `bindsProperty(..., componentId)`; `FormProperties.ChannelTick` gets `ofComponent` and `perComponent`, and `FormProperties#mixComponents` reads the other components of a property (shape keys) at their own time. A `FORM_VALUE` binding that lists shape keys now steps those only (before, S3b stepped the whole property).

**Not wired.** No clip of today reads a shape keys track, so nothing calls `overlayComponents` or `interpolateStepped` yet: they are the path a clip with such a track uses (one call to read it, one to add the Shake). The pure check covers the selection of components and the times; the read and the mix of a real shape keys value need the Minecraft registries and are in-game checks.

**Checks.** `StepCheck`: a binding listing a component steps that component and not the others nor the whole track; `*`, the id of the track and no components mean the whole track; the group steps every component; a form property binding on one shape key steps it only, the whole property is not stepped, and the Properties group steps every shape key. The contract, glint and replay-order checks pass; the project compiles.

**Verify in game.** In a film, a Step with the Properties group off and a form value binding on one shape key of a model: only that key steps (the rest of the face moves smoothly); the binding row in the film lists the shape keys of the model and unchecking one stops stepping it; a Shake in the Properties scope on a shape key is as before. In the clip workspace nothing changes today (no clip has such a track); a clip with a shape keys track would be listed in the clip pick with its components.

## 19. S5b revised: the clip side is dropped

**Decision.** The clip tracks that hold several numbers (pose, shape keys) do not exist in any clip and are not expected to (the shape keys and the poses are form properties, which a film binds through the replay scopes). The clip half of S5b was code with no caller, so it was removed instead of kept for a clip that may never come: the shape keys entry of the clip allowlist, `findTrack`, the components of the clip rows in the binding row, `IChannelModifier#clipComponentDelta` and its Shake implementation, the component overloads of `ModifierClipOverlay` (`resolveDelta`, `shakeClipDelta`, `trackTick`), `overlayComponents` and `interpolateStepped`, and the component argument of `StepTimeline#clipTime` and `bindsClipTrack` (a clip binding steps the whole track, as in S5). The scalar clip path of S5 and the Shake clip deltas are exactly as before.

**Kept (it is for the replay).** The components of a **form property in a film** stay: `FormProperties.ChannelTick#ofComponent` and `#perComponent`, `FormProperties#mixComponents`, `StepTimeline#propertyComponentTime` and `bindsProperty(..., componentId)`, `selectsComponent` and the film callback of `FilmModifierPlayback`. A `FORM_VALUE` binding that lists shape keys steps those keys only (and a binding with `*` or no components steps the whole property, as in S3b).

**If a clip with a multi-value track appears.** The way back is the list of section 17 items 2 to 5 and the notes of section 18 (they describe what was written and removed); the form property mix already in place is the model to follow.

**Checks.** `StepCheck` keeps the component cases of a form property (a bound shape key steps, another does not, the whole property does not, the Properties group steps every key) and drops the clip ones. The contract, glint and replay-order checks pass; the project compiles.

## 20. S6 implementation notes ✅ (live hold)

**Where.** `MorphRenderer#renderPlayer` and `#renderLivingEntity` (a transformed player, an entity with a form of the selector owners and the actors that go through the same dispatcher) call `StepLiveHold.apply(form, living, partial)` right after the Trail copies are drawn and before the form itself.

**What it holds.** For each of the movement channels (`x y z yaw pitch headYaw bodyYaw`) that a Step of the **form's own stack** covers (Movement group, or a binding on that channel: `StepTimeline#channelCovered`), it keeps the drawn value (the lerp of the previous and the current one, with the angle wrap) and refreshes it only when the stepped time of that channel (`channelTime`, composing the Steps in stack order, on the clock `age + partial` of the Trail) changes. A channel that is not covered, or that stops being covered, drops its held value (`State#reset`), so the next time it is covered it starts from what is drawn then.

**How it is drawn (decided in F7).** Position: an offset `held - drawn` of the matrix, inside the push that already rotates by the body yaw. Angles: the fields of the living entity (`yaw`, `pitch`, `headYaw`, `bodyYaw` and their previous values) are set to the held value for the duration of the draw and **put back in a `finally`** (`Frame#restore`), so the form, the Molang, the animators and the mob forms (which copy their getters from the `IEntity`) see the held angles with no wrapper. No decorator of `IEntity` was written: the code has many `instanceof MCEntity` checks in render paths (elytra, item use arms, head slot, Iris armor) that a wrapper would have broken. The camera, the hitbox and the real entity are never touched; the position seen by the form code (`getX`) is the real one.

**State.** `FormRenderer#stepLive` (`StepLiveHold.State`), next to `trailLive`: one object per form renderer, no mutable global state. Nothing is allocated when the form has no Step (`hasStep` on its own modifiers is the first test).

**First person.** The local player is never held in the first-person perspective (`client.options.getPerspective().isFirstPerson()`); the first-person hands do not go through `renderPlayer` and are not touched. The form of another player, and the local player in third person, are held.

**Properties and poses of a live morph.** `StatePlayer#assignValues` (the animation states of a transformed player) now applies the keyed properties through `StepProperties#apply` with the stack of the live form plus the context stack of the state, so the Pose and Properties groups, the bindings, the bones of the Limb scope and the components work in a state as in a film. The film's own helper became a call to the same code (`StepProperties` in `modifiers/step`, moved from `FilmModifierPlayback`).

**Where it also reaches (S3b gap).** The actors and the player's body that the film moves in the world, which S3b left in real time, go through the same renderers when they wear a form, so a Step in the stack of that form now steps their drawn position and angles. The stack read is the one of the form itself, not the replay's context stack.

**Not covered.** The stack of the replay (context modifiers) for a live entity; the entity position seen by code other than the render (sounds, dust, the walking sounds of the film); a form drawn by a path other than these two renderers (a form held in the hand of another form, a body part's own entity is part of its parent's draw and follows it).

**Checks.** The hold needs a living entity and the client, so it has no pure check; the contract, glint, replay-order and the Step checks pass and the project compiles.

**Verify in game.** Transform into a form with a Step (defaults, third person): the body stops and jumps every 2 ticks and the angles with it, while the camera and the real movement stay smooth; only `bodyYaw` bound (groups off); Movement group off (nothing held); first person: the camera and the hands stay smooth; a second player seeing you; an animation state with keyed properties steps; removing the Step or muting it returns to smooth with no stuck angles (angles restored after every draw); the entity keeps its real rotation after the draw (look around, shoot, mount).

## 21. S7 implementation notes ✅ (physics)

**IK.** Nothing to do, as planned in F11: `ModelIKRuntime#apply` solves from the posed model every draw, so a stepped pose (S3b, the pose and properties of a state in S6) gives a stepped IK.

**Physics.** `ModelPhysicsRuntime#apply` is called with the age of the entity and the partial tick, and `ChainSolver#step` advances the chain by the ticks that passed since its last age (`delta == 0` only updates the render alpha; a jump of several ticks is caught up, up to `MAX_TICK_CATCHUP`). So the hold needs no new state: each chain reads a **stepped clock**. In `applyChain`, when the stack of the form has a Step (`hasStep` is the only cost without one), the clock `age + transition` is replaced by the stepped time of the **Pose group for the bone the chain starts at** (`StepTimeline#propertyTime`, pose, the stack of the form in order, Limb scope respected through that bone), and `age` and `transition` are rebuilt from it. Between two steps the age does not change and the render alpha is the one of the step, so the chain holds; at a step it simulates the ticks that passed in one go and jumps. The call sites (`ModelFormWorldDraw`, `ModelFormUiPreview`) did not change.

**In the form editor.** The preview entity has its own age, so the physics of a form with a Step steps in the preview too.

**Not covered / to watch.** The stack read is the one of the form that holds the physics (a Step on a parent form does not step the chains of a nested model form, and neither does the context stack of a replay, as in S6). The catch-up of a long step (above `MAX_TICK_CATCHUP` ticks) settles the chain instead of simulating it, which is what the solver already does after a long pause. Scrubbing backwards is not reproducible, as before for the physics.

**Checks.** No pure check (it needs the model and the solver state): the Step, contract, glint and replay-order checks pass and the project compiles.

**Verify in game.** A model with a physics chain (hair, a tail) with a Step in the Form scope: the chain moves on steps while the rest also steps; with the Pose group off it moves smoothly; in the Limb scope the chain steps only when its root bone is chosen; a Step with a large step does not explode the chain; the form editor preview.

## 22. S8 implementation notes ✅ (mobs and what animates with the movement)

**What the mob form reads.** `MobFormRenderer#update` copies from the `IEntity` into the vanilla mob: the angles and the position (held since S6, because the real entity's fields are swapped for the draw), but also the **age** (`entity.getAge()`), the **limb swing** (`LimbAnimator`: position, speed, previous speed) and the **partial tick** the form is drawn with (the context transition). Those animate with the movement (walk cycle, idle breathing, the vanilla animations) and were still smooth under the hold of S6.

**Hold.** In `StepLiveHold`, when at least one position channel is held (`x`, `z` or `y`, in that order of preference), the same stepped time of that channel (the *lead*) also holds: the age of the entity (the integer part of the time), the limb animator (its three fields captured when the stepped time changes) and the partial tick (the fraction of the time), which `Frame#partial` gives to `MorphRenderer` for the form's rendering context. The age and the limb fields are swapped for the draw and **put back in `Frame#restore`**, like the angles. Any form on that entity (a model form, a mob form) draws its movement-driven animation on steps; a mob form's walk cycle pulses at each step instead of sliding.

**Rule recorded.** The animation that follows the movement is tied to the position group (or a binding on a position channel), not to the Pose group: a Step with only Pose steps the pose of the form and leaves the mob's walk cycle smooth; a Step with Movement steps the walk cycle with the position. A Step with only `bodyYaw` bound holds the angle only.

**Not covered.** The hand swing and the hurt animation (they come from events, not from a clock); the mob state of Trail copies. The walking sounds are not held.

**Checks.** It needs a living entity and the client: no pure check; the Step, contract and glint checks pass and the project compiles.

**Verify in game.** A mob form (and a model form with a walk animation) on a transformed player walking in third person with the default Step: the body jumps every 2 ticks and the legs pulse with it, not slide; standing still: the idle animation steps; a Step with only the Pose group leaves the walk cycle smooth; removing the Step restores smooth walking (age and limb fields are restored after every draw; the real mob animation continues after).

## 23. S9 implementation notes ✅ (form editor)

**The offline preview needed nothing new.** The preview clock (`ModifierPreviewClock`) arms every form of the tree with `FORM_DEFAULTS` and the preview time, and the walks read each modifier at the time the stack gives (S3a): a Shake, a keyed Glint or a Trail after a Step in the stack of the form steps in the preview, pausing it shows one step and playing it shows the steps. A form in the editor has no keyed pose or properties of its own, so the groups have nothing to step there beyond the modifiers that come after the Step.

**The animation states editor.** The two places where the editor applied the keyed properties of a state (`UIFormEditor`, while the state plays and in `applyStateForSampling`) use `StepProperties#apply` with the stack of the form plus the context stack of the state, as `StatePlayer` does since S6, so the Pose and Properties groups, the bindings and the bones of the Limb scope step in the states editor.

**The note on the Movement group.** The preview has no movement. In the form editor (no sink; not the clip workspace) the targets section shows a label, *The preview has no movement: the Movement group steps when a player wears this form* (22 languages; new key `bbs.ui.forms.editors.modifiers.step.preview_note`), and hides it in a film or a state. The group stays configurable, as decided (D-S13).

**Checks.** The Step, contract and parity checks pass and the project compiles; the editor behaviour is an in-game check.

**Verify in game.** In the form editor: a Shake after a Step shakes on the steps in the preview and a Shake before it smoothly; the note shows in the form editor and not in a film; the animation states editor with keyed properties and a Step steps them (play and scrub).

## 24. S10 closure ✅ (documents and checklist)

**Documents.** The README row says where the phases stand; `how-to-modifier.md` has a section for a modifier that changes the time of others (stack order, resample or hold, targets without a scope per kind) and a changelog line.

**Checks run in the closure.** `check_step.py` (grid, order, groups, bindings, bones, components of a form property), `check_modifier_type_contract.py`, `check_glint.py`, `check_replay_order.py`, `check_action_track.py`, `check_outline.py`, `check_color_modifiers.py`, `organize_lang.py --parity` for the new keys, and `compileJava` / `compileClientJava`: see the last line of the conversation for the result of each.

**What no pure check can cover (all in-game).** The read of `ReplayKeyframes` with a stepped channel and its snap (S3b), the clip sites of S5, the live hold (S6, S8), the physics clock (S7), the editor behaviour (S2, S9).

**In-game checklist (the verification of the user).**
1. *Panel (S2).* Add the modifier (Timing); step, presets 2, 3, 4, offset, the group toggles, *None*; keys on the step and the toggles in a film; in the clip workspace only *Clip tracks*; a binding added in the form editor from *Entity* (`entity/bodyYaw`) and one with the track pick in a film; the bone tree in the Limb scope; other modifiers keep their panels.
2. *Order (S3a).* A Shake or a keyed Glint after a Step reads on steps, before it smoothly; a Shake on `bodyYaw` after a Step with Movement; a Shake clip binding after a Step in the clip workspace.
3. *Film (S3b, S4).* Pose, properties and the movement of the replay entity step every 2 ticks; each group off in turn; *None* + `bodyYaw` binding; a binding on one property, on one shape key and on one bone; no lerp between steps; the Limb scope with a bone, with `self`, with a nested body part; gizmos and onion skins show real keys; the controlled actor is not stepped.
4. *Clips (S5).* A keyframe clip, effects, image, video, HUD, hotbar and boss bar step on the film grid; two clips together on one grid; a clip binding steps its track only.
5. *Live (S6, S8).* A transformed player in third person: body and angles on steps, camera smooth, first person smooth, hands unaffected; `bodyYaw` only; Movement off; animation states with keyed properties; a mob form: the walk cycle pulses; Pose only leaves it smooth; angles, age and limb swing restored after every draw.
6. *Physics (S7).* A model with a chain steps its simulation; Pose off, smooth; Limb scope by root bone.
7. *Editor (S9).* A Shake after a Step in the preview; the note on Movement in the form editor and not in a film; the states editor steps.
8. *Languages.* The strings (type, description, six variables, targets, none, preview note) in the 22 languages; Thai, Urdu, Persian, Hebrew, Azerbaijani, Hungarian and Vietnamese need a native look.

**Open points left on purpose.** The `Step` per channel (D-S10, out of the first version); the preview motion with presets (D-S13, optional); a Color provider so the color tracks of clips can be bound by component; the context stack of a replay for a live entity (S6); a pose of a nested form whose path cannot be placed (S4).

## 25. The Trail follows the stepped movement (fix after the closure, third attempt)

**Problem (reported three times).** With a Step in the stack, the copies of a Trail were drawn ahead of the stepped body, in any order of the two modifiers. Two attempts that fixed one place each did not change what was seen; this one was written after reading every path that places a copy.

**Where the copies get their position (read in the code).**
- **Film.** `TrailFilmRenderer#drawCopy` calls `FilmModifierPlayback#applyEntityTransformOverlays(entity, replay, time)` with no track filter, which **moves the entity to the keyed position and angles at the time of the copy** (`replay.keyframes.x.interpolate(tick)` and so on) and draws the copy there. Since S3b the body is drawn at the stepped keys, but the copies read the keys at the real time: a copy one tick behind is at a real keyed position that is ahead of a body held at the last step. This was the main cause for films, and S3b / the first two attempts never touched this read.
- **Live.** `TrailLiveRenderer` places the copies at the absolute positions of a history of real positions; the body is drawn at the position held at the last step, so a copy one tick behind the real position is ahead of it.

**What the copies must show.** A copy at a lag shows what the body showed at that time, and the body shows a value at the stepped time. And the copies must be **generated at the stepped time** (the idea of the report): the instant the plan of the Trail works from (`now`) is the stepped time of the body (`StepTimeline#leadTime`, every active Step that covers anything), so the instants of all the copies, their opacity and their fade only change when the body steps, all at once; between steps nothing about the copies moves. Each copy then reads its past at the stepped time of its own lag, which is constant between steps because the instant it starts from is.

**Film.** `TrailFilmRenderer` builds the plan with the stepped `now`; the properties of a copy and the restore after the copies use `FilmModifierPlayback#applyProperties` (before, the restore re-applied the properties of the original unstepped, so with a Trail the original itself could be drawn smooth); the baked poses and mob states are read at the stepped time; and `applyEntityTransformOverlays` reads the keys of the copy at the stepped time of each movement channel (`movementTime`), so the position and angles of a copy are those of the body at that time.

**Live.** `StepLiveHold#plan` (the held values, nothing changed) is separate from `Plan#begin` (the swap for the draw); `MorphRenderer` makes the plan, gives it to `TrailLiveRenderer#renderCopies`, and begins the frame after the copies. The plan of the Trail is built at the stepped `now` (`Plan#time`), each copy samples the history at the stepped time of its lag, the baked poses and mob states are read at the stepped time (`Plan#clockTime`), and the copies that travel with the form (frozen, not world-anchored) go to the held position and body angle. The positions of the history stay absolute and real: only the time they are read at changes, because the stack is at the real position of the entity.

**Why the first attempts did nothing.** The first one moved the reference position of the copies to the held one: the copies are drawn relative to the real position, so every copy was shifted back by `real - held`. The second one fixed the live time but left the film as it was.

**Not covered.** The path-length axis of the Trail (`TrailFilmAxes`, the distance mode and the break distance) still measures the real path; a Step that is only in the context stack of a replay is not seen by the live Trail; copies of a nested form.

**Checks.** `StepCheck` covers `leadTime`: a copy is read at or before the stepped time of the body, which is not after the real one; the copies do not change while the body is held; no Step, or a Step that covers nothing, leaves the time. The Step, contract, replay-order and the four trail checks pass and the project compiles. The drawing itself is an in-game check.

**Verify in game.** A Step and a Trail in either order: in a film and with a transformed player walking in third person, the copies appear and move only when the body steps, all together, each at or behind the body and never ahead of it; the fade of the copies changes in jumps; the original is not smooth when a Trail is present; the Trail without a Step is as before; the distance mode.

## 26. Three bugs after the Trail fix (animations in films, vanishing copies, the Pose and Movement toggles)

**1. The procedural animations were lost in films, and the idle arms did not step.**
- *Walk.* `StubEntity#update` measures the walk from `x - prevX`. S3b pinned the previous value to the current one for every stepped channel (to stop the render from lerping it), so the delta was always zero and the walk animation never ran. Now `ReplayKeyframes#apply` gives a stepped channel the value of the **previous step** as its previous value (`time.of(channel, tick - 1)`): the walk sees the jump at each step and pulses, and does not move between steps. The no-lerp is done **only for the draw**: `StepFilmHold` (new, `BaseFilmController#renderEntity`) pins the previous values of the stepped channels to the current ones before drawing and puts them back in a `finally`, so what the update reads next tick is untouched.
- *Idle arms.* They are time-based (the age of the entity and the animation time), and in a film nothing held them. `StepFilmHold` holds them at the stepped time of the **Pose group** (`FilmModifierPlayback#poseTime`): the age of the entity (restored after the draw) and the animation tick and transition of the form context (`FilmControllerContext#heldAnimationTick` and `#heldTransition`, used only by the entity draw, not by the copies).

**2. Copies vanished under a Step above a Trail.** The previous fix also stepped the time each copy reads: two copies whose lags fell in the same step read the same time and were drawn on top of each other. The copies are generated at the **stepped now** (all at once) and keep their own lag, so the number of copies is the same and each one is held at its lag until the body steps: the live sampler (`TrailLiveRenderer`) and the copies of a film (properties, keys of the entity, baked poses) read the **plain time** of the copy again. They are never ahead of the body because the time they start from is the stepped one and a lag only moves it back.

**3. Movement off moved everything smooth; Pose did nothing.** In a live form the pose is not keyed: it is the procedural animation (the age, the limb swing and the partial tick the animators read). S8 had tied that hold to the position (the Movement group), so with Movement off nothing was held, and the Pose group had no effect at all. Now they are separate, as the groups say: **Movement** holds the position and the angles (and the Trail follows them); **Pose** holds the procedural animation, with the stepped time of the Pose group (`StepTimeline#poseCovered`, `#propertyTime`), whatever the position does. With Movement off and Pose on the form moves smooth in the world and its pose steps; with Pose off and Movement on it steps in the world and animates smooth. In films the same split holds (item 1). The Trail takes the stepped time of the movement when a channel is held and the one of the pose otherwise.

**Behaviour changed on purpose.** S8 stepped the walk cycle together with the position; now the walk cycle belongs to the Pose group (with Movement only, the body jumps and the legs animate smooth).

**Not covered.** The limb swing of a film stub still comes from the position delta (it pulses with Movement even with Pose off); the distance mode of the Trail.

**Checks.** Step, contract, replay-order and the four trail checks pass and the project compiles; all three are in-game checks.

**Verify in game.** A film with a walking replay entity and a Step (defaults): the legs pulse with the steps, the idle arms step, nothing slides; Pose off: the arms animate smooth; Movement off: the entity moves smooth and the pose steps; a Step above a Trail: the same number of copies, each held at its lag and all changing together when the body steps; live: Movement off keeps the position smooth and the animation stepped, Pose off the opposite.

## 27. The procedural animation of the actors of a film

**Problem.** Only the replays of type **actor** kept their idle and their swing smooth under a Step; the other replays of a film (and live forms) stepped.

**Cause (found by reading the path of an actor).** The world entity of an actor is drawn by `ActorEntityRenderer`, which hands the draw to `ActorReplayPresentation#render`, and that calls `BaseFilmController#renderEntity` with the **stub entity of the film** (the same one the other replays use) but **without an animation tick**: the context keeps `NaN`. `StepFilmHold#begin` returned at once when the animation tick was `NaN`, so for an actor nothing was pinned or held (the movement was stepped, since the stub is moved by `applyReplay`, but its procedural animation was not). The earlier attempt of this section looked at the live renderer (`MorphRenderer`), which an actor never goes through.

**Fix.**
- `FilmControllerContext#stepTick`: the film tick of the replay for a draw that has no animation tick. `ActorReplayPresentation.Sample` carries it (`replay.getTick(getTick())`, as the other replays use for their animation tick) and the presentation sets it. The animation tick of an actor stays `NaN`: the particle and video forms read it, and giving it to actors would change them.
- `StepFilmHold#begin` takes the tick from the animation tick or, if there is none, from the step tick; and it does not turn a `NaN` animation tick into a number when it holds the animation (it holds the age and the transition).
- The limb swing is held too (`StepFilmHold`): the stub updates its limb animator every real tick, so with the age held the swing kept running. The held values are kept per entity in a weak map, with the time of the step they belong to, and the real ones are put back after the draw.

**Not covered.** The Trail copies of an actor: `TrailFilmRenderer` returns when the animation tick is `NaN`, so an actor has no copies (as before; not changed here).

**Checks.** The Step, contract, replay-order, glint and trail checks pass and the project compiles; it is an in-game check.

**Verify in game.** A film with an actor replay and a Step (defaults) in the form or in the film: the idle arms and the swing of the legs step with the position, like the other replays; Pose off: smooth; a replay that is not an actor is as before; videos and particle forms of an actor are as before.

## 28. Step above a Trail: the history has to reach the stepped time

**Report.** With a Step above a Trail the procedural movement (swing of legs and arms, other animations) seemed to take longer to complete, instead of showing the snapshot the form had at each step.

**What was verified.** The snapshot semantics are right in the code: the original is drawn with the age, the limb swing and the partial tick held at the step, `TrailPoseBake` records the pose it ends up with once per frame (so the history is constant between steps), and a copy reads that history at its time. Nothing in the bake smooths a step (it blends between consecutive frames, a few milliseconds).

**The defect found.** The copies start from the **stepped** time, which is behind the real one by up to a step, but the history of the baked poses, the history of the positions (live) and the window the bake is armed with were sized for the longest lag counted from the **real** time. A copy whose time fell before the oldest recorded sample read nothing (`bakedAt` returned `null`, the live sampler returned hidden) and was **solved the ordinary way**: its model form ran the animators, the IK and the physics again with the time of the copy (`ModelFormWorldDraw#render3D`, the branch without a baked pose), which advances state shared with the original (animator, physics chain). That is what makes the movement of the original run late, and it also made copies vanish when the step was longer than the margin of the history (two ticks).

**Fix.** `StepTimeline#leadLag` is an upper bound of how far the stepped time can be behind (the sum of the steps and offsets of the Steps that cover something). The window of the bake (`TrailFilmRenderer`) and of the baked poses and the position history of a live Trail (`TrailLiveRenderer`, `StepLiveHold.Plan#lag`) is extended by it, so every copy finds its sample.

**Not verified.** I could not run the game: this explains why the original's movement can slow down and why copies disappear with a long step, but if a late movement remains with a short step there is another cause, and the first thing to look at is whether a copy still goes through the unbaked branch (a form that is not a model form, or a body part drawn without a bake).

**Checks.** `StepCheck` covers the bound (the lag never exceeds it, none without a Step); the Step, contract, replay-order and trail checks pass and the project compiles.

**Verify in game.** A Step above a Trail with a long step (8 or more ticks): the swing and the arms complete at the same speed as without the Trail, every copy is there, the copies show the snapshot of the pose at their moment.

## 29. Pausing a film kept the Trail copies from keeping their poses

**Report.** Pausing the film while a form with a Trail moves made every copy take the pose of the base form instead of keeping the one it had.

**Cause.** The copies read their poses from `TrailPoseBake`, a `TimedHistory` filled once per frame by the time of the draw. While the film plays that time is the tick plus the partial tick; when it is paused the controller returns a transition of `0` (`BaseFilmController#getTransition`), so the time of the next draw is **behind** the last recorded one by the partial tick (up to one tick). `TimedHistory#record` treated any step back as a rewind and **cleared** the whole history; the copies then found no baked pose and were solved the ordinary way, with the pose of the base form. It was independent of the Step (a Trail alone does it) and the same happens in a Mob state bake and in the positions of a live Trail that use the same class.

**Fix.** `TimedHistory#record` separates a **small rewind** (up to one tick: the partial part dropped by a pause) from a real one: for a small one it keeps the past and drops only the samples that are now in the future, then records the present; a larger rewind or a gap still restarts the history, as before (a seek can change what was shown).

**Checks.** `StepCheck` covers it: a step back within a tick keeps the past and drops only the future samples, a longer rewind restarts. The Step, contract, trail and replay-order checks pass and the project compiles.

**Verify in game.** A form with a Trail moving: pause the film at any moment: the copies keep the pose each one had; resume; seek backwards by a lot (the copies restart, as before); also with a Step above the Trail.

## 30. Does the order of a Step and a Trail matter? (read-only investigation)

**Answer.** Between the two of them, **no**: the same stack gives the same body and the same copies with the Step above or below the Trail. The order matters only for **a third modifier** and in one small case of the Trail itself.

**Why it does not matter for the body and the copies.** Everything the two do to each other reads the Steps of the **whole** stack, not those before the Trail: the body (the keys of a film in `FilmModifierPlayback`, the hold of `StepLiveHold`, the pose and the properties of a state in `StepProperties`) is stepped by every active Step; the copies are generated at `StepTimeline#leadTime` / `StepLiveHold.Plan#time` and the history and bake windows are extended by `leadLag`, all of them over the whole stack. This was decided with the user ("the copies follow the same movement as the base form"), so it is not the Blender rule (in Blender a Step below would not affect what is above it) and it is on purpose.

**Where the order does matter.**
1. **A third modifier (a Shake, a keyed Glint, a Color...).** It reads the stepped time only if it is **after the Step** (S3a), and the Trail shifts it back by the age of the copy only if it is **before the Trail** (`TrailTiming#modifierTicks`, unless `laterUseCopyTime`). So `[Step, M, Trail]`: each copy shows M at the stepped time of its own past (a snapshot); `[M, Step, Trail]` or `[M, Trail, Step]`: M is smooth in the body and shifted in the copies; `[Step, Trail, M]` and `[Trail, Step, M]`: M is stepped and every copy shows it at the present time (the same in all copies). In particular the order of the Step and the Trail among themselves does not change M, only the position of M with respect to each of them.
2. **The keyed parameters of the Trail itself** (its enabled fade, envelope, density, opacity curve keys): `TrailCopies#active` and `TrailFactors#master` read them at the real tick in **both** orders; the Trail is not walked as a modifier after the Step, so the S3a rule ("what comes after a Step reads the stepped time") does not apply to it. The copies are generated at the stepped time, so their positions and their fade steps with the body; but a keyed parameter of the Trail between two steps still changes smoothly (for example a fade-out by a key curve). This is a limitation, not an order effect: it is the same above or below.

**About the earlier procedural-animation bugs.** From the code the order was not a cause: both orders went through the same paths. The causes found were the ones fixed (the actor draw without a step tick, the short history window with a long step, the history cleared by a pause).

**Possible follow-up (not done).** Make the keyed parameters of the Trail read the stepped time when a Step is above it, so the fade of the copies also holds between steps.

## 31. The Trail's own keyed parameters read the stepped time (the follow-up of section 30)

**Question answered first.** If the Blender rule were followed (what is below a Step does not affect what is above it), the case `[Step, Trail]` (Step above) would **not** have to be reverted: the Trail is below the Step, so it reads the stepped time and its copies are held, which is what the code does. What the rule would change is `[Trail, Step]`: the Trail above would read the real time, its copies would slide smoothly while the body steps, and the copies would be ahead of the held body again (the bug of section 25), so the copies would need another rule to be placed. That is why the Trail follows the Steps of the whole stack (decided with the user) and the Blender rule is applied only to the third modifiers.

**Change.** The keyed parameters of the Trail itself (the enabled fade, the envelope, the density, the opacity curve, the number of copies) now read the stepped time of the **Steps above it** in the stack (`StepTimeline#leadTime(stack, until, ...)`, new overload with the modifier that asks; `TrailCopies#active` and `#levels`). With a Step above, the fade of the copies holds between steps instead of changing smooth; with the Step below the Trail it is as before (the real time), which follows the rule for the Trail's own parameters.

**Checks.** `StepCheck`: a modifier between two Steps reads only the first, one above every Step reads the real time, and no modifier asked is every Step. The Step, contract, trail and replay-order checks pass and the project compiles.

**Verify in game.** `[Step, Trail]` with a keyed fade (a key curve on the opacity or the enabled): the fade changes only at the steps; `[Trail, Step]`: the fade is smooth as before; the copies are held in both.

## 32. Blender parity for `[Trail, Step]` (the Trail above a Step)

**Decision (with the user).** The Trail follows the Steps **above it** in the stack, as Blender does, and ignores the ones below it. `[Step, Trail]` is unchanged (the Trail reads the stepped time, its copies are held). In `[Trail, Step]` the Trail reads the real time: its copies are generated at the real time and slide smoothly, while the body, which is the final value, is stepped.

**Change.** What section 25 made depend on the Steps of the whole stack now depends on the Steps before the Trail: the instant the copies are generated from (`TrailFilmRenderer`: `StepTimeline#leadTime(stack, trail, ...)`; live: `StepLiveHold.Plan#time(trailTime, trail)`) and the extension of the history and bake windows (`leadLag(stack, trail, ...)`, `Plan#lag(clock, trail)`). The keyed parameters of the Trail already followed that rule (section 31), so **the fade did not need to change**. The body is stepped by every Step of the stack in both orders, as before.

**What the user will see in `[Trail, Step]`.** The copies are not held: they follow the real movement, so they can be **ahead of the stepped body** (the situation of section 25, now chosen). A stack with the Step first is the way to get held copies.

**Checks.** `StepCheck`: the lag counts only the Steps above the modifier that asks. The Step, contract, trail and replay-order checks pass and the project compiles.

**Verify in game.** `[Step, Trail]` as before (held copies, fade holding); `[Trail, Step]`: the body steps, the copies and their fade move smoothly.

## 33. The limb swing of a stepped entity came from the stepped movement

**Report.** With a Step above a Trail the limbs of the form (and of the copies, which bake the pose of the original) did not follow the movement of the same replay without the Step: lower amplitude, late or slow.

**Cause.** The swing of the limbs of a stub entity is measured by `StubEntity#update` from the distance it moved since the last tick. With a Step on the movement the position the film applies is stepped, so that distance is a jump on the tick of each step and zero on the others: the speed spikes (clamped to 1) and decays, and the position of the swing integrates something else than the real walk. `StepFilmHold` held that swing at the step, so the snapshot was a snapshot of the wrong swing, and `TrailPoseBake` recorded it.

**Fix.** `BaseFilmController#feedRealMotion` runs just before the update of an entity that the film drives, only when the Step steps its x or z at that tick: it gives the entity the real (unstepped) positions of the two previous ticks, so the update measures the real distance; the stepped position is applied right after, as before. Without a Step on the movement nothing changes.

**Not covered.** The limbs of an actor (a real entity animated by the server) and of the live forms (`StepLiveHold`, which reads the limbs of the living entity that really moves): they are not driven by this update.

**Verify in game.** A replay with a walk and a Trail: with the Step first the limbs of the original and of the copies show the amplitude and rhythm of the same walk without the Step, held at each step.

## 34. Live Trail copies held the position with Movement off

**Report.** In a live form with `[Step, Trail]` and the Movement chip off, the copies still held the position instead of following the movement smoothly.

**Cause (a gap, not intended).** With Movement off and Pose on the copies are generated at the stepped time of the pose (their baked poses are read at it), and `TrailLiveRenderer` used that same time to read their positions from the history of positions, so the positions stepped too.

**Fix.** `StepLiveHold.Plan#positionShift` is the difference between the real and the stepped time when no movement channel is held (zero otherwise); the positions are sampled at `instance.time() + shift`. The pose keeps the stepped time. Not changed: the film path, and the mirror case (Movement on, Pose off), which keeps its stepped pose time.

**Verify in game.** Live form, `[Step, Trail]`, Movement off, Pose on: copies move smoothly with the real movement, their poses step.

## 35. Film Trail copies held the position with Movement off

Same gap as section 34, in the film path. The copies are generated at the stepped lead time and `drawCopy` read the entity position and angles of the replay at that time, so they stepped even when no movement channel is held. `TrailFilmRenderer` now computes `shift = now - lead` when `FilmModifierPlayback.movementTime(...)` steps none of x, y, z, yaw, pitch, headYaw, bodyYaw, and reads `applyEntityTransformOverlays` at `time + shift`; properties, modifiers and baked poses keep the stepped time. With Movement held the shift is zero (as before).

**Verify in game.** Film replay, `[Step, Trail]`, Movement off, Pose on: copies follow the movement smoothly, their poses step.

## 36. Copies read each group at its own time (Pose and Properties)

Sections 34 and 35 separated the position. The same gap existed for the other chips: the copies are generated at the lead time (stepped if any chip is on) and everything was read at it. Now each group has a shift from the lead time to its own time (`group time now - lead time now`), and the copy reads that group at `copy time + shift`:

- **Pose** (live and film): the baked poses and the mob states are read at `+ poseShift` (`StepLiveHold.Plan#poseShift`; `FilmModifierPlayback.poseTime(...) - lead`). Pose off gives the real time, so the copies no longer step their pose.
- **Properties** (film): `replay.properties.applyProperties` reads at `+ propertiesShift` (`FilmModifierPlayback#propertiesTime`). Bindings on a single property are not part of this shift.
- **Movement**: as in 34/35.

With a single Step that covers the group the shift is zero (as before). Modifier ticks keep the generation time. Not verified in game.

## 37. Decimal step and no preset buttons

The step is a decimal number: `StepClock.MIN_STEP` goes from 1 to 0.1 tick (a step of 1.5 or 0.5 is valid), and the panel loses the 2/3/4 preset buttons (the field was already a `UITrackpad`). The time is continuous (partial ticks), so a step below one tick is a real grid; the age that the procedural animation reads stays whole ticks and the fraction goes to the held transition. The history window keeps the bound of at least one tick (`leadLag`). For a frame rate: step = 20 / fps (12 fps = 1.667, 24 fps = 0.833).

The step field still drew as a slider: `UITrackpad#isSlider` is true for any bounded range of at most 1000, and the step range (0.1 to 1000) fell inside it. The field now only has the lower limit (the maximum is still enforced by the value and by `StepClock`), so it is a classic trackpad. The offset (range 2000) already was one.

## 38. Procedural group

The Pose group did two things: stepping the keyed pose (bone tracks) and the procedural animation (the age the animators read, the swing of the limbs, the physics). They are now separate chips.

- **Pose** (`group_pose`): only the keyed pose, read with `StepTimeline.propertyTime(pose = true, ...)`.
- **Procedural** (`group_procedural`, new, on by default): the age and animation time, the limb swing and the held partial tick (`StepFilmHold`, `StepLiveHold`), and the physics clock of a bone (`ModelPhysicsRuntime`). Read with `StepTimeline.proceduralTime` / `proceduralCovered`; the Limb/Form scope reaches it as before.
- `StepSettings` gets `procedural`; `StepModifier#groupProcedural`; keyed parameter and Variables entry; dope-sheet track; the chip with its strings in the 22 languages; `FilmModifierPlayback#poseTime` now returns the procedural time.
- A Step that covers only the Procedural group counts for the lead time and the history lag.
- Saved Steps have no such value and read it as on: a Step saved with Pose off now also steps the procedural animation until its new chip is turned off.
- The baked poses of the Trail copies (which contain both) are read at the procedural time; with Pose on and Procedural off, the keyed pose of a copy follows the real time.

**Verify in game.** Pose off + Procedural on: the idle and the swing step, a keyed pose is smooth; Procedural off + Pose on: the reverse; both off: neither steps.

## 39. Textures group (animated textures, .mcmeta)

**Finding.** The frame of an animated texture (`AnimatedTexture#getTexture(tick)`) came from one global counter of `TextureManager`, advanced every client tick, so a Step never reached it. Texture tracks of a form (the link property) were already stepped by the Properties group.

**Chip.** `group_textures` (on by default): `StepSettings#textures`, `StepModifier#groupTextures`, keyed parameter, Variables entry, dope-sheet track, the chip and its strings in the 22 languages; a Step that covers only it counts for the lead time and the lag.

**How.** `StepTimeline#textureTime` / `texturesCovered`. The textures are asked for by link from many places, so the draw does not change them: `TextureManager#setTickOffset` shifts the counter by `floor(stepped) - floor(time)` while a held form is drawn, and the draw puts the previous offset back (`StepFilmHold.Pin` in films, `StepLiveHold.Frame` in live forms, which covers mob forms that use BBS textures). `FilmModifierPlayback#textureShift` gives the shift of a replay.

**Limits.** The frame is the same for the copies of a Trail (they use the offset of the original's draw). Vanilla entity textures animated by Minecraft's own atlas are not reachable. While the film is paused the textures keep running with the real clock, as before.

**Verify in game.** A form with a `.mcmeta` texture and a Step (defaults): the frames change at each step; Textures off: smooth as before; also in a film replay and a mob form.

The chip is labelled "Animated textures" (not "Textures") in the 22 languages, so it is not mistaken for the keyed texture tracks of a form (those follow the Properties chip).

## 40. Physics group

The physics of the bone chains (`ModelPhysicsRuntime`) are no longer part of the Procedural group: `group_physics` (on by default) has its own chip, parameter, Variables entry, dope-sheet track and strings in the 22 languages (the description of Procedural lost its mention of the physics). `StepTimeline#physicsTime` gives the clock of the chain (the Limb scope reaches it by the first bone of the chain); a Step that covers only Physics counts for the lead time and the lag. The IK has no chip: it follows the pose it is solved on. A Step saved before this change reads Physics as on.

## 41. Transform group

Yes: the transform that the Properties group stepped is the `transform` track of the forms (and its overlays and the one of a body part). It is now `group_transform` (on by default) with its own chip, parameter, Variables entry, dope-sheet track and strings in the 22 languages (the Properties description no longer mentions it). `StepTimeline#isTransformChannel` (a transform-factory track that is not a bone of a pose) and `StepTimeline#transformTime` pick the group per channel in `StepProperties`; a binding on the property or on one of its components still steps it. The Trail copies of films read the transform at its own shift (`FilmModifierPlayback#transformTime`) and the other properties at theirs. Live forms have no keyed properties, so the chip acts in films and animation states. A Step saved before reads Transform as on.

## 42. Physics: the real clock and the stack of the film

Two gaps of the Physics chip (section 40):

- **Procedural dragged the physics.** The physics read the age and the partial tick the draw shows, which the Procedural group holds. `StepAgeShift` (set by `StepFilmHold` and `StepLiveHold.Plan#begin`, cleared when the draw ends) says how far behind the real clock that is, and `ModelPhysicsRuntime` adds it back before applying its own group. Procedural on + Physics off now leaves the physics in real time; the reverse still works.
- **The film was not seen.** The physics only read `form.modifiers` with the form defaults. They now take the stack of the form plus the context modifiers of the replay or state, the context and the keys armed on the form (`form.modifierPlayback`), so a Step in the replay and a keyed Physics chip reach them. The keys are read at the film tick; the simulation moves by the lag of that tick, so the age of the entity does not have to match the film tick. Only built when a Step exists.

Cost: one identity-map lookup and, with a Step, a merge of the two stacks per physics draw; no extra simulation.

## 43. Glint on the copies of a Trail

The wall-clock glint of a copy is delayed to the moment of the copy (see the section at the end of the Glint blueprint). Both live and film copies; deterministic glints unchanged.

## 44. Add link in films did nothing

**Cause.** In a film, "Add link" opens the wizard and then the track pick (`ModifierTrackPickInteraction#tryPick`), which only made a binding for a Clip or a Replay scope modifier and, for any other scope, cancelled the pick and consumed the click. The Step works in the Form and Limb scopes (it has no Replay scope), so the pick always ended with nothing added. The form editor does not go through this pick (it opens the value picker), which is why it worked there.

**Fix.** The pick makes the binding from the sheet for a type that keeps its bindings outside the Replay scope (`ModifierBindingChrome.shown`, which is the case of the Step), the same as for a Replay one.

**Verify in game.** A film with a Step in the Form scope: Add link, pick a category and a track (an entity channel such as x, a form property, a pose bone): the link appears in the list of the modifier and the target steps with it.

## 45. Trail copies of an actor in every category

**Report.** In the film editor the copies of a Trail were seen only in the Player category, and vanished in Pose, Model and Actions.

**Cause.** An actor replay is drawn by the world entity (`ActorEntityRenderer` → `ActorReplayPresentation`), whose draw has no animation tick, and `TrailFilmRenderer` returned when it was `NaN` (section 27 left this as "not covered"). The only draw that gave the copies was the extra gizmo pass of the editor (`FilmEditorController#renderEntity`), which runs only when the replay gizmo is active, that is in the Player category. The category was not what hid them: it was which pass drew them.

**Fix.** `TrailFilmRenderer` reads the tick from the animation tick or, if there is none, from the step tick the actor presentation already carries, so the draw of the actor has its copies in every category (and outside the editor). The gizmo pass of an actor no longer draws copies, so they are not drawn twice.

**Verify in game.** An actor replay with a Trail: the copies are seen in the Player, Model, Pose and Actions categories, once (not doubled), and also when the film plays.

## 46. Mob forms in a live entity and the Trail copies of live forms

**Mob forms.** A mob form draws a vanilla entity of its own that copied the angles, the age and the limb swing of the entity of the form once per tick, so the Step that holds them for the draw never reached it. `MobFormRenderer#syncHeldMotion` puts the walk cycle, the age, the head (head minus body, the mob is at yaw 0) and the pitch of the entity of the form on the mob right before the draw and puts the tick values back after it (not for the baked copies of a Trail).

**Trail copies in live forms.** `Plan#time` steps by the Steps that come *before* the Trail only (what it reads); a Step after the Trail was ignored by the copies: their positions were sampled at the generated time and their poses read with the shift of the Steps before it. As the film does (`movementTime` and `poseTime` over the whole stack), `Plan#copyTime` steps the time each copy reads its position at with all the Steps, and `poseShift` takes the Pose group over the whole stack. Not verified in game. The reason the Movement chip seemed ignored by a mob form besides the angles (the position is a translation of the matrix, the same for every form) was not found by reading the code.

**Fade of the live copies (second attempt).** The plan of the copies (times, fade by distance, entry ramp, transition) is made at the time stepped by the whole stack (`Plan#time(now, null)`), so a Step after the Trail steps the fade too. The first attempt also moved the base of the pose shift to that time, which made the baked pose of a copy be read at the real clock (the walk cycle kept playing in held copies): the pose is read at `clock - delay + (poseTime - now)`, so `poseShift` is now `poseShift(now, null) + (lead - now)`. Not verified in game.

**Copies on the same place (live).** With a Step the time each copy reads its place at snaps to the grid, so with a step larger than the spacing of the copies (or a body that barely moves) several copies, and the original, can land on the same place and angle: they overlapped and added their opacity. `TrailLiveRenderer` keeps, of the copies of a same place (with the same offset, scale and rotation), the newest one and draws none under the original. Frozen copies are left alone. The film has the same snapping and is not changed. Not verified in game.

**Live copies, as the film (replaces the per-copy snapping and the removal of the copies on the same place above).** The film places each copy at `lead - delay` (the plain times of the plan, the keys are not stepped again per copy), so all the copies hold together and keep their own place. The live path stepped the time of each copy again (`Plan#copyTime`), which made several copies fall on the same grid time and, with the removal of duplicates, left one. Both were taken out: the live copies are at `lead - delay` too, with the lead stepped by the whole stack (see the fade of the live copies). Not verified in game.

## Since the stack core (3.0.1, 2026-12-23)

The code of this document was rewritten in SC1 to SC3 of [modifiers-stack-core-blueprint.md](modifiers-stack-core-blueprint.md). `StepTimeline` and `StepSettings` are gone: `ModifierTimeline` has the loop, `StepCoverage` what a Step covers and `ProceduralSplit` the bones of a mob. What changed for the user:

- A Step on a form holds everything in its body parts: pose, properties, particles and physics. **Include body parts** (Form scope) leaves them out; it did nothing before.
- A Step also holds an Action Overlay below it, and an Array with keyed parameters.
- A Step placed in a replay or in an animation state also holds the particle forms.
- A rule on the `time` of a Step works.
