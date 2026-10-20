# Modifiers — effects architecture (let each modifier decide how it takes part)'
'
> **Status:** **Blueprint, signed off in conversation (2026-10-21), nothing implemented.** Phases **X0–X4**: **X0 ✅**, **X1 ✅**, **X2 ✅**, **X0–X4 all ✅**. Scope is the refactor only: **no new modifier** (color grade, outline and the rest of the pending modifiers come afterwards, on top of this).'
> Related: [modifiers-instances-variables-trail-blueprint.md](modifiers-instances-variables-trail-blueprint.md) (instances, Variables, Trail), [how-to-modifier.md](how-to-modifier.md), [code-organization.md](code-organization.md).'
'
## 1. Problem'
'
A modifier type declares its parameters, its animatable channels, its exposed variables and a pipeline category, but it **cannot say what to do** at the point where something is applied. That logic is written by hand, once per consumer, and it knows the concrete types:'
'
- **Pose, transform and bone effects** go through `ModifierPosePlayback`, whose walk keeps only `ShakeModifier` (`instanceof ShakeModifier`). The same type test is repeated in `ModifierReplayOverlay` (twice: property overlays and numeric track deltas) and in `ModifierClipOverlay`. A new modifier that moves a pose or a channel is ignored until it is added to each of those four places.'
- **Drawing copies of a Trail** is done by three adapters (`TrailFilmRenderer`, `TrailLiveRenderer`, `TrailPreviewRenderer`) that each assemble the copy by hand: opacity, whole-copy transform and pivot, bone deltas, baked poses, body-part switch, shadows. Each new per-copy effect means editing all three and `FormRenderingContext`.'
- The older generic hook (`Modifier#evaluate(ModifierContext)`, `ModifierEvaluator`, `RenderModifierState`) is not called by anything and the three types implement `evaluate` as a no-op.'
'
The result is the opposite of how a node-based tool works: instead of each modifier handling its own case and composing with the ones before it, the **consumers** know every modifier. Adding the color grade, the outline or any later modifier would mean teaching the adapters about it.'
'
## 2. Goal'
'
A modifier **implements the capabilities it has** and the consumers only run them in stack order, without knowing the type:'
'
- A modifier that moves poses, transforms or bones implements a pose capability.'
- A modifier that writes replay or clip channels implements a channel capability.'
- A modifier that changes how a **copy of a generator** is drawn implements a per-copy capability and edits a shared, composable *draw state* of that copy.'
'
The consumers (the pose walk, the overlays, the shared copy renderer) iterate the stack, ask each modifier "do you take part?", and call it with the context it needs (its own tick, the instance, the overrides). Two modifiers that touch the same thing do not know each other: the **state** they write to defines how contributions combine (multiply, add, compose), the way a Blender stack composes through the data it passes along.'
'
## 3. Decisions'
'
| # | Decision |'
|---|---|'
| X-D1 | **Capabilities, not a god interface.** Small interfaces a modifier may implement: `IPoseModifier` (form transform, body-part transform, bone pose), `IChannelModifier` (replay and clip channel deltas) and `ICopyModifier` (draw state of one copy). A type implements any subset. The walks test the capability (`instanceof IPoseModifier`), never a concrete class. |'
| X-D2 | **Own time, own overrides.** Each call receives what the modifier needs resolved for itself: its own tick (the per-modifier tick that Trail timing already computes), the instance context of the copy, and the rule overrides in force. Modifiers do not read the planner or the adapters. |'
| X-D3 | **One draw state per copy** (`InstanceDrawState`, zero-UI, no Minecraft types): opacity, tint, whole-copy translation / rotation / scale / pivot, per-bone deltas, shadow flag, body-part switch. It is created from the Trail's plan, then each `ICopyModifier` after the generator edits it in stack order. Composition rules live in the state (opacity and tint multiply, translations add, rotations and scales compose), so a modifier writes "my contribution" and never inspects the others. |'
| X-D4 | **One shared copy renderer** (client). The film, live and preview adapters stop assembling copies: they supply what differs (entity position and yaw, the time of the copy, the light, the anchor) and a shared `CopyRenderer` turns an `InstanceDrawState` into the render context and the matrix stack. Every per-copy effect is then written once. |'
| X-D5 | **Behaviour first, then new things.** Each phase keeps the output identical (checked against the code it replaces) before anything new is added. The first consumer of the new contract is the existing Shake, then what the adapters do by hand today. No migrations or compatibility layers: the old code is replaced, since nobody has used this version yet. |'
| X-D6 | **Order stays the stack order,** with the same before / after rule as now: modifiers before a generator shape what is copied, the ones after run per copy; per-modifier ticks keep working. |'
| X-D7 | **Out of scope:** the color grade, the outline, a per-copy `color` variable and any other new modifier or variable; shader-based effects get their extension point defined (X3) but no concrete effect. |'
'
## 4. Design'
'
### 4.1 Capabilities (domain)'
'
- `IPoseModifier#applyPose(PoseTarget target, ModifierEnv env)` where the target is the form transform, a body-part transform or a pose of bones (the three targets `ModifierPosePlayback` already handles) and `ModifierEnv` carries the modifier's tick, host context, keyframe maps, instance context and overrides.'
- `IChannelModifier#channelDelta(String channelId, ModifierEnv env)` for the numeric replay and clip tracks (what `ModifierReplayOverlay` and `ModifierClipOverlay` compute now).'
- `ICopyModifier#applyToCopy(InstanceDrawState state, ModifierEnv env)`.'
- `IModifierType` keeps its role for registration and metadata; the capabilities live on the `Modifier` instances (the ones that hold the values), with the type exposing which capabilities it offers so the UI can disable pickers where a capability does not apply.'
'
### 4.2 Draw state and renderer'
'
- `InstanceDrawState` is built from `TrailInstance` (the planner stays the authority on time, opacity curve, threshold and transitions) and then passed through the modifiers after the generator.'
- `CopyRenderer` (client) is the only place that knows `FormRenderingContext`: it maps the state to colour, transform, bone deltas, baked poses, body-part switch and shadow. The three adapters call it.'
- A shader or draw-parameter hook is defined as an optional list on the state (a draw effect the renderer runs), so a later effect can ask for a pass without touching the adapters; no effect is written in this blueprint.'
'
### 4.3 Migration of what exists'
'
Shake becomes the first implementer of `IPoseModifier` and `IChannelModifier` (its logic moves out of `ModifierPosePlayback`, `ModifierReplayOverlay` and `ModifierClipOverlay` into its own class). The per-copy features that the adapters apply by hand (whole-copy transform, bone deltas, body-part switch) move into the draw state and the Trail's own contribution, so the adapters lose that code.'
'
## 5. Phases'
'
One phase per request; each compiles and keeps the output identical until the end.'
'
| Phase | Level | Content | Done when |'
|---|---|---|---|'
| **X0** ✅ | **Medium** | Contracts only, no behaviour change: the three capability interfaces, `ModifierEnv`, `PoseTarget`, `InstanceDrawState` with its composition rules, unit tests of the rules, how-to draft. Nothing is wired. | The contracts compile and the draw state composes as specified. |'
| **X1** ✅ | **High** | Pose and channel capabilities: Shake implements them; `ModifierPosePlayback`, `ModifierReplayOverlay` and `ModifierClipOverlay` iterate capabilities instead of `instanceof ShakeModifier` (the four sites). Golden tests: the same Shake produces the same pose, overlay and clip deltas as before. | No `instanceof ShakeModifier` is left in the runtime walks; output unchanged. |'
| **X2** ✅ | **High** | Draw state and shared renderer: `TrailInstance` to `InstanceDrawState`; `CopyRenderer` in the client; the three adapters are rewritten onto it (film first, then live and preview) and the hand-written assembly is deleted, with no compatibility layer or migration (nobody has used this version yet). The same plan is checked to draw the same copy (position, alpha, transform, bone deltas, baked poses, shadows, body parts). | The three adapters only supply position, time and light; the copy is assembled in one place. |'
| **X3** ✅ | **Medium** | Copy capability in the stack: after the generator, every `ICopyModifier` edits the state of each copy in stack order with its own tick and the copy's instance and overrides; composition rules enforced by the state; the optional draw-effect hook on the state. A test modifier (test code only) proves a new effect works without touching an adapter. | A new modifier can change how copies draw by implementing `ICopyModifier` alone. |'
| **X4** ✅ | **Medium** | Cleanup and docs: remove the unused generic hook (`ModifierEvaluator`, `ModifierContext` and `RenderModifierState` if still unused), update `how-to-modifier.md` (the capabilities, what a new modifier implements, what it must not touch) and its checklist, mark the phases. | One documented way to add a modifier; no dead code from the old hook. |'
'
## 6. Risks and edge cases'
'
- **Behaviour drift in X1 and X2.** The Shake walk is long and has many cases (scopes, limbs, replay bindings, masks, envelopes, per-target params); moving it must not change a number. Mitigation: golden tests before each move, one consumer at a time, and the old path kept until the new one matches.'
- **State too small or too big.** If `InstanceDrawState` misses something a later modifier needs, adding a field is cheap; if it grows a field per effect it becomes the god object this blueprint avoids. Rule: a field exists only if two consumers need it or it composes by a rule everyone shares; anything else goes through the draw-effect hook.'
- **Order of non-commutative effects.** Two modifiers that touch the same thing give an order-dependent result (a scale before a rotation). Stack order is the contract, as in Blender; documented, not hidden.'
- **Cost per copy.** Capabilities are called per copy per frame: no allocation in the hot path (the state is reused per adapter call), and modifiers that do not implement the capability are skipped without a call.'
- **Addon types.** Third parties implement the capability interfaces and register their type as today; nothing in the adapters changes for them.'
- **Preview and live paths.** They have no keyframe maps and no path; capabilities receive `null` maps exactly as the current code does.'
'
## 7. Verification'
'
Isolated tests for the contracts and the composition rules (X0), golden comparisons for the Shake outputs (X1) and for the assembled copy (X2: the same plan through the old and the new path gives the same colour, matrices, deltas and flags), a test modifier for X3, and in-game checks of each adapter after X2 and of a Shake-driven Trail before and after X1.'
'
## 8. Open questions'
'
None at sign-off. Decisions recorded: capabilities over one interface, one draw state composed by rules, one shared copy renderer, refactor before any new modifier.'

## 9. X0 implementation notes ✅

- **Package `modifiers/effects`** (domain, no Minecraft types): `IPoseModifier#applyPose(PoseTarget, ModifierEnv)`, `IChannelModifier#channelDelta(channelId, base, env)` (shape to be refined in X1 if the Shake needs it), `ICopyModifier#applyToCopy(InstanceDrawState, ModifierEnv)`, the marker `ICopyDrawEffect`, and the records `ModifierEnv` and `PoseTarget`. Nothing is wired yet: no walk calls them and no modifier implements them.
- **`ModifierEnv(tick, keyContext, maps, instance)`** is what a modifier is given, already resolved for it (its own tick, where its keys live, the instance of the generator, and the rule overrides through `overrides()`); `withTick` and `withInstance` derive the env for the next modifier or copy.
- **`PoseTarget`** carries the three things the pose walk writes to today (form transform, bone pose, body-part transform) plus the form, the body-part chain and the position path, with `isForm` / `isPose` / `isBodyPart`.
- **`InstanceDrawState`** composes contributions by fixed rules: opacity and tint multiply, translations add, rotations add (degrees, X then Y then Z) and scales multiply around the pivot (the last pivot set wins), bone deltas compose per bone (`TrailLimbDeltas#compose`), shadow is on if anyone asks, body parts are left out if anyone asks, and a list of draw-effect requests. `of(TrailInstance)` / `load(...)` build it from a Trail plan and `reset()` reuses it (no allocation per copy). The bone deltas still use the Trail-package type; X2 may rename or move it.
- Isolated run (`Check41`): the state from a plan, every composition rule, `reset` and reuse, nested contributions in order, `ModifierEnv` derivation and `overrides()`, and the effect list.

## 10. X1 implementation notes ✅

- **`IChannelModifier` refined (as announced in X0):** the three overlays are three methods with a default that contributes nothing: `overlayFormProperties(Form, ModifierEnv)`, `replayTrackDelta(trackId, env)` and `clipTrackDelta(clipUid, trackId, env)`. A modifier implements the ones it takes part in.
- **Pose walk:** `ModifierPosePlayback#walkStack` no longer knows the Shake: it builds one `PoseTarget` and, for every modifier that is an `IPoseModifier`, calls `applyPose` with a `ModifierEnv` carrying that modifier's own tick (the Trail timing map still applies) and the host's instance. Everything Shake-specific that lived in that class (about 350 lines: the replay pose bindings, the scope and limb logic, the per-limb passes, the samples) moved unchanged into `types/shake/ShakePoseApplier`.
- **Channel overlays:** `ModifierReplayOverlay` (form properties and numeric tracks) and `ModifierClipOverlay` iterate `IChannelModifier`; the former loop bodies became `ModifierReplayOverlay#applyShakeProperties`, `#shakeTrackDelta` and `ModifierClipOverlay#shakeClipDelta`, which the Shake calls from its own methods (the helpers they share stay where they were).
- **`ShakeModifier` implements `IPoseModifier` and `IChannelModifier`.** There is no `instanceof ShakeModifier` left in the runtime walks (only the Shake's own panel and descriptor still test their own type). Behaviour was not touched: the muted / enabled switches, envelopes, scopes, bindings and the per-modifier tick all work through the same code.
- **Verified against the previous code:** a harness ran the same scenarios on the build at the X0 commit and on the new one and compared the numbers line by line: form-scope transform over several ticks, limb-scope pose, a muted and a disabled Shake (no effect), two Shakes adding, the numeric replay track delta (and a track that is not bound), and a form-property overlay from a form-value binding. The 18 lines are identical. Not covered by it (compile-verified, same code moved): pose-track bindings, body-part transforms and ancestors' stacks, the context stack with anchors, and the clip delta (it needs a film). Check these in game: a Shake on a body part and one driven from the film.
- **Limit:** the replay-overlay and clip helpers that the Shake calls still sit in their original classes; moving them into the Shake package is optional and not needed for the goal (a new modifier implements the capability and needs no edit in the walks).

## 11. X2 implementation notes ✅

- **`CopyRenderer` (client, `modifiers/trail`)** is now the one place that turns the draw state of a copy into what the renderer reads: `stateOf(trail, instance)` (the Trail's plan as an `InstanceDrawState`, with the body-part switch of the Trail), `configure(copy context, base colour, form, state, baked poses)` (colour from opacity and tint, baked poses, per-bone changes keyed by the form, body-part switch) and `applyLocalTransform(stack, state)` (pivot, rotation X then Y then Z, scale, back from the pivot).
- **Adapters rewritten onto it, old code deleted:** `TrailFilmRenderer`, `TrailLiveRenderer` and `TrailPreviewRenderer` build the state once per copy and read the translation, the shadow flag, the opacity and the local transform from it; the hand-written assembly (`TrailCopies#applyLocalTransform`, `TrailCopies#limbDeltasOf` and the three copies of the colour / baked / deltas / body-parts block) is gone, with no compatibility layer. They keep what is genuinely theirs: where the copy goes (entity position and yaw, the anchored matrix, the preview origin), which time it shows (the replay re-evaluation, the history, the shifted frames), the light and overlay, the limb filter, and, in the film, the shadow draw. Visibility, time and anchor still come from the `TrailInstance`.
- **Tint is already honoured** by `configure` (the state's tint multiplies the colour), although no modifier writes it yet; X3 gives modifiers a way to.
- **Verified:** an isolated run (`Check42`, needs the Minecraft client jar for `MatrixStack`) compares `CopyRenderer#applyLocalTransform` with the previous formula on six plans (none, a scale, rotations, rotation with scale and two pivot components, a pivot alone, all of them together) and the resulting position matrices are identical element by element; the colour with no tint equals the previous `mulA`, the tint multiplies the channels and keeps the alpha, per-bone changes are keyed by the form, `propagate` off hides the body parts, baked poses pass through, and the state carries the plan's translation, shadow and opacity. The adapters themselves cannot run outside the game: they are compile-verified. Check in game that copies look the same in the film, on a morphed player and in the editor preview (position, opacity, rotation / scale / pivot, bone changes, shadows in the film, body parts with propagate off).

## 12. X3 implementation notes ✅

- **Copy capability in the stack:** `CopyRenderer#stateOf(trail, instance, ordered, trails, keyContext, maps, now)` first builds the state from the Trail's plan, then runs, in stack order, every `ICopyModifier` placed **after the outermost Trail** with a `ModifierEnv` made for it: the instance of that copy, the keys of the host, and **its own tick** (the Trail timing: the current tick by default, the copy's time when the Trail has "Later modifiers use the copy time"). The Variables rules are evaluated once per copy (`ModifierRuleHost#prepare` with the copy's instance) before the first modifier runs, so a rule such as "strength = index x 0.25" reaches each copy with its own value. A copy with no copy-capable modifier after the Trail is built exactly as before.
- **The three adapters call it** (film with the replay keys, live and preview without keys); nothing else in them changed, and none of them knows any concrete modifier.
- **Draw-effect hook:** the effects a modifier asks for on the state go to `FormRenderingContext#drawEffects` (copied with the context, `null` when none). No renderer runs them yet; that is for the first effect that needs a pass (the extension point exists, as decided in X-D7).
- **Composition** is the state's: two modifiers that both tint multiply, both fade multiply, and neither looks at the other; the original (instance 0) is not passed through the copy modifiers, since it is drawn by the normal path.
- **Limit:** a modifier **between** two nested Trails runs for each final copy like the ones after the last Trail (it takes part with the delay of the Trails after it); the original form is not an `ICopyModifier` target.
- **Verified with a modifier that exists only in the test** (`Check43`, it tints and fades a copy by a strength parameter): only the modifiers after the Trail run, in stack order, with the instance of the copy; the one before the Trail does not; two contributions multiply; the alpha composes with the plan's; no modifier after means no change; a Variables rule gives each copy its own strength; the copy time applies only when the Trail asks for it; and the tint, opacity and requested effects reach the render context and survive the copy of the context. That modifier needed no change in any adapter. The earlier suites, the Shake harness and `Check42` still pass.

## 13. X4 implementation notes ✅

- **Removed (nothing called them):** `ModifierEvaluator`, `ModifierContext`, `RenderModifierState`, and the `ModifierPipelineCategory` enum with `IModifierType#getPipelineCategory()` and its three implementations (the capabilities replace what the category tried to say). `Modifier#evaluate(ModifierContext)`, which every type implemented as a no-op or a stub, is gone, and so are the Shake's stub delta constants.
- **Docs:** `how-to-modifier.md` now describes the capabilities (a table, what `ModifierEnv` gives a modifier, the composition rules of `InstanceDrawState`, who checks enabled / muted / envelope, the order contract), the checklist and the anti-patterns were updated, and the old design document has a note that its generic hook is superseded.
- **Result of the whole blueprint:** a new modifier implements `IPoseModifier`, `IChannelModifier` and / or `ICopyModifier` and needs no edit in a walk or in an adapter; the three Trail adapters only decide position, time and light and share one `CopyRenderer`; no `instanceof ShakeModifier` is left in the runtime walks.
- **Not done on purpose:** the color grade, the outline and any new modifier (the next step, on top of this); a renderer that runs `drawEffects` (written with the first effect that needs a pass).
