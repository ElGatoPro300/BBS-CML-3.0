# Step Interpolation modifier — blueprint

> **Status:** **Blueprint written from a design conversation (decisions D-S1 to D-S14). Nothing is implemented. S0 (read-only research) is the first phase.** Every statement about the code in section 3 is an **assumption to verify in S0**, not a finding.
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
| D-S3 | **Groups, by context.** Film (replay): **Movement** (`x y z yaw pitch headYaw bodyYaw`, and the velocities if S0 says they matter), **Pose**, **Properties**. Form editor: the same three (the setting is stored in the form and acts when a player is transformed). Clip workspace: clip groups, to be defined in S0 from the clip types and their numeric channels (a first proposal: *All clip tracks* plus one per family). The type declares the groups of each context and the UI only draws what it gets. |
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
| `group_movement`, `group_pose`, `group_properties` | bool, keyed | true | Chips. In clip context: the groups of D-S3. |
| bindings | list of `ModifierReplayBinding` | empty | With keyed weights. |
| bones | `targetFilter.targets` | none | Scope Limb. |

Description strings in the 22 languages, like every parameter.

## 6. Resample and hold, in detail

**Resample.** Where a hook already receives the channel (clip overlays) or the replay and the track id (entity overlays), the stepped value is `channel.interpolate(t')`. For the **Pose** and **Properties** groups the replay keyframes of the form are sampled at `t'`; with scope Limb the pose is read at both ticks and mixed **per bone** (only then). Several Step modifiers in a stack compose in order: the second one steps the already stepped time.

**Hold.** The held record is `(stepIndex, values)`; the step index is `floor((worldTime - offset) / step)`; when it changes, the values are read from the entity and stored; every draw in between uses the stored ones. Position is applied as an offset of the drawn form; angles replace the ones the renderer reads. Needs, in S0, the single point in the entity form renderers where these values are read.

## 7. Phases

| Phase | Level | Content | Done when |
|---|---|---|---|
| **S0** | **Low** | Read-only. Confirm every assumption of section 3: where replay channels, entity channels and clip channels are read for a draw; whether one hook can resample for film, clips and the editor clock; the shape of a binding for an entity channel and of a form-property binding; how the Trail gets motion in the form editor; the clip groups; where the renderers of entity forms read position and angles; how the panel gates the bindings section. Results written here. | A table of confirmed points and a decision per open one. |
| **S1** | **Medium** | Domain: `StepInterpolationModifier`, its type (registered, serializable), `StepClock` (the pure time formula, with the offset and the step), the exposed variables, the descriptor, strings of type and variables (22 languages), pure check. | The check covers the formula (edges, offset, step 1, fractional step), a round trip and the registration. |
| **S2** | **High** | Panel: step and offset, group chips (by context), *None*, the always-visible bindings section (the per-type option of the shared panel), the Entity section of the picker in the form editor, the limb tree for scope Limb, the description tooltip, the keyed switches. | The target set can be edited in the form editor, the film and the clip workspace. |
| **S3** | **High** | Keyed resample in a film: Movement (entity overlays), Pose and Properties (replay keyframes at `t'`), bindings; stack order. | A film with the Step steps the groups and the bindings; "only `bodyYaw`" works; a Shake after the Step shakes on the steps. |
| **S4** | **Medium** | Scope Limb: per-bone mix of the pose read at two ticks. | Only the chosen bones step. |
| **S5** | **Medium** | Clip workspace: resample of clip channels, the clip groups. | A clip keyframe value (any numeric one) steps. |
| **S6** | **High** | Live hold for a transformed player: held position and angles of the drawn form, not in first person, no global state. | A player transformed into a form with the Step and Movement on sees a stepped position and `bodyYaw`; first person stays smooth. |
| **S7** | **High** | IK and physics with hold (the simulation advances at step boundaries or its output is held). | An IK or physics form steps; scrubbing limits written down. |
| **S8** | **Medium** | Mob forms: held age and partial tick for the animations that do not come from movement. | A mob form steps. |
| **S9** | **Low** | Form editor: the preview clock stepped for Pose and Properties; the note on Movement. | Pausing the preview shows one step; playing shows the steps. |
| **S10** | **Low** | Closure: README row, the how-to note, checklist verified. Optional afterwards: preview motion with presets (D-S13). | Checklist verified. |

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
