# Modifiers: one core for the stack (SC0)

> **Status:** **series closed**, SC0 to SC8 done (2026-12-23). Only the check in the game is left (section 11), by the author. What the Smear Frames need is ready. For **3.0.1**, on the branch `master-for-smart`, before the
> [Smear Frames series](smear-frames-and-motion-lines-blueprint.md). The decisions are closed (section 8).
> Follows [modifier-effects-architecture-blueprint.md](modifier-effects-architecture-blueprint.md) (X0 to X4, the capabilities) and
> [modifiers-audit.md](modifiers-audit.md) (R0 to R7). Those two stay as they are: this finishes what they left.

## 1. The question

Does the stack work as the one of Blender? There, a modifier takes the result of the ones above it, changes it and hands it on. It does not know which ones they are, and the order is the only thing that joins them.

**Answer: mostly yes, and it does not need a rewrite.** Two things do not follow the order, and one subject (time) still makes some modifiers and some renderers know about others.

What was checked: the code as it is at `1001be11d`, the two documents above, and two throwaway tests outside the game. Nothing was seen in the game. The manual of Blender was only read through search extracts, as its site refuses automated
readers, and its source code (GPL) was not opened.

## 2. What is right already

| Point | State |
|---|---|
| Order | One list, from the top row to the bottom row. Form and film modifiers mix through anchors (`ModifierEvaluationOrder`) |
| A modifier does not know its neighbours | It implements capabilities (`modifiers/effects`) and the walks call whatever has them |
| Two modifiers on the same thing | The state or the table they write to decides how they add up |
| Cost | A form with 10 modifiers and no keys: 1.9 µs for the pose walk and 1.0 µs for the tables, outside the game. In the heavy scene of the audit the modifiers were about 3 ms of a frame of 40, and the draws of the copies the rest |
| Domain without the game | Only two migrations import a logger |

**One difference is kept on purpose.** Blender hands a mesh from one modifier to the next. Here each kind of data has a table of its own (pose, colour, glint, outline...), as a form is not one mesh: it is a pose, textures and several passes, many of them drawn by the game.
The order holds inside each table, and against a Trail, an Array and a Step. Modifiers of different tables do not affect each other, so their order between them says nothing. The modifiers that change the geometry are the first that need a real chain, and they have one
(`GeometryChain`, section 7 of the Smear blueprint).

## 3. What is not

| Id | Finding | How it was confirmed |
|---|---|---|
| **K1** ✅ SC5 | **The order of the colours is ignored.** The plan always runs every Tint, then every Paint, then every Grade. A Grade above a Tint gives the same as below. It is decision D-C12 of the colour series, taken from 2.2, and nothing in the editor says it | Test: both orders give `TINT GRADE` and the same colour |
| **K2** ✅ SC1 | **The Action Overlay ignores the time.** A Step above it does not hold it and a rule on `time` does nothing, though the catalog offers that rule | Test at tick 40: with a rule of 10 a Transform Overlay reads 10 and the Action Overlay 40; with a Step of 16 they read 32 and 40 |
| **K3** ✅ SC1 | **The time of a modifier is worked out in six places**, with the same recipe written again: the tick of the generator, then the rule on `time`, then the Step. K2 is a seventh walk that never got it, and the one of the copies (`CopyRenderer`) lacks the Step | Reading |
| **K4** ✅ SC2 | **The Step is a special case.** `StepTimeline` looks for `StepModifier` in 16 loops, most of them the same but for one condition. Another modifier that changes the time would need the same places again | Reading |
| **K5** ✅ SC3 | **Each type decides by itself whether it is on.** About 19 places ask for `muted` and the keyed `enabled` | Reading |
| **K6** ✅ SC6 | **Only the overlays follow the fade of an animation state.** A Shake, a Math or a Replace in a state start and end at full strength | Test: with a fade of 0.5 a Transform Overlay moves half; a Shake and a Math move the same as with 1 |
| **K7** ✅ SC6 | **The scope of a pose modifier is read by hand in four appliers** (Shake, Formula, Transform Overlay, Pose Overlay), three of them with a copy of the same private method | Reading |
| **K8** ✅ SC3 | **There are two walks over the same tree of stacks**, `ModifierPosePlayback` and `ModifierStackWalk`. The first one does not fill `framebufferBoundary`. Nothing reads it there today | Reading |
| **K9** ✅ SC4 | **A new table is three edits in the core** (a bit, a branch, a field of a record with seven), and an addon cannot add one | Reading |
| **K10** ✅ SC7 | **A Trail and an Array are joined by a special case**, only when there are exactly those two (`CopyNesting#planFollowing`) | Reading |
| **K11** ✅ SC8 | **Texts that are out of date.** The tip of the list says that dragging a track changes its owner (it has not since O3), and two sections of the design document say that the lowest track runs first | Reading |
| **K12** ✅ SC3 | **A Step does not hold everything in a nested form** (found in SC1). The walk on the properties only looks at the stack of each form. A modifier of a body part, below a Step of the parent form or of the replay, has its pose held and its property bindings not. The particles of a body part are not held either by a Step of the parent form (reading, SC2) | Test at tick 40 with a Step of 16: the pose walk gives 32 and the property walk 40 |
| **K13** ✅ SC2 | **A rule on the `time` of a Step does nothing** (found in SC1), though the catalog offers it. The Step reads its keys at the time it is asked for | Test: a keyed step read with a rule of 0 gives the same as without the rule |
| **K14** ✅ SC2 | **A Step in a replay or in a state does not hold a particle form** (found in SC2). `ParticleStepClock` gave up when the form itself had no Step, though it then reads the stack of the host too | Test: the Step in the form gives 32 at tick 40, in the replay nothing |
| **K15** ✅ SC2 | **An Array does not follow the Step above it** (found in SC2). Its keyed parameters read the real time, and the ones of a Trail the stepped one | Test: with a Step of 16 at tick 40, a keyed delay is read at 40 by the Array and at 32 by the Trail |
| **K16** ✅ SC3 | **"Include body parts" does nothing in a Step** (found in SC3), though its panel shows the option | Test: with the option off, a Step of 16 on the parent form holds a modifier of the body part all the same (32 at tick 40) |
| **K17** ✅ SC7 | **Frozen copies slide** when their Trail (Distance, Freeze) follows the copies of an Array, once the film is longer than its look-back (200 ticks) | Test: the same copy is at 288.5, 289.5 and 290.5 in three ticks in a row; the ones behind the form stay at 280 |
| **K18** ✅ SC7 | **A Trail that comes on in the middle of a film shows copies from before**, behind the copies of an Array | Test: on at 100, at 101 it has copies of 66, 86 and 95; behind the form it has none |

## 4. Goal and limits

**Goal.** What a modifier needs to know about the others (when it runs, whether it runs, how strong) is answered in **one place** of the core. A modifier only says what it does.

**Rules of the series:**

- Behaviour stays **identical**, apart from K1, K2, K6, K10 and K12 to K18, which are faults and are named in the notes of the version.
- **The renderers are touched as little as possible.** The 3.0 lives in eight more branches, one per game version. In all of them the domain of the modifiers differs from `master` in **one** file. Of the nine client files this series touches, up to five differ.
- **Java 17.** The branches 1.20.1 and 1.20.4 compile with it, so no `switch` over patterns nor record patterns.
- No change of saved data (section 8 says when the colours would need a mark).

**Not done, and why:**

| Left out | Why |
|---|---|
| Keeping the merged list of a stack between frames | Merging costs 0.17 µs and 552 bytes for 10 modifiers. Not worth a cache that can be out of date |
| One mesh or one state that goes through every modifier | Section 2 |
| Parameters by instance instead of by type (F3 of the audit) | It belongs to the first phase of the shader modifiers (L3), which is what asks for it |
| Moving the classes of each type to other packages | It would touch hundreds of imports in nine branches and change nothing that runs. New types follow the rule of SC4 |

## 5. Design

### 5.1 Time (K2, K3, K4)

**What changes the time is a capability**, and the Step is its first type:

```java
/** A modifier that changes the time that what comes after it is read at. The tick of the env is the one it reads its own keys at. */
public interface ITimeModifier   // modifiers/effects
{
    /** Whether it changes the time of a target. */
    boolean coversTime(TimeTarget target, ModifierEnv env);

    /** The time after it, from the one the modifiers before it left. */
    float applyTime(float time, ModifierEnv env);

    /** The most that time can be behind the real one, in ticks: how much more history a copy has to keep. */
    float timeLag(ModifierEnv env);

    /** Whether it may cover one property apart from the rest: only then are the paths of the properties worked out. */
    default boolean coversSingleProperties();
}
```

**`TimeTarget`** (`modifiers/effects`, next to the other targets) says **what** is read. It is a record with a kind and what that kind needs, made by factories. It takes the place of the methods of `StepTimeline`:

| Kind | Takes the place of |
|---|---|
| `MODIFIER` (the keys of a modifier of the Form or Limb scope) | `formTime` |
| `PROPERTY` (path, component), `POSE` (path, prefix, bone), `TRANSFORM` (path, component) | `propertyTime`, `propertyComponentTime`, `transformTime` |
| `PROCEDURAL`, `PHYSICS` (prefix, bone), `TEXTURES` | `proceduralTime`, `physicsTime`, `textureTime` |
| `CHANNEL` (id), `CLIP` (clip, track) | `channelTime`, `clipTime` |
| `ANY` (anything it steps) | `leadTime`, `leadLag` |

**`ModifierTimeline`** (`modifiers/runtime`) has the only loop: it folds the time through the modifiers with the capability, down to a modifier or to the end. `covers`, `lag` and `has` ask the same list. The groups of a Step, its bindings and its scope stay in the
`step` package, inside one `coversTime`.

**`ModifierClock`** is the recipe of K3 for one walk: the tick of the generator, the rule on `time`, the timeline. It gives the `ModifierEnv` of each modifier. Every walk uses it:

| Walk | Target it asks for |
|---|---|
| Pose, tables | `MODIFIER` |
| Properties of the form | `MODIFIER` |
| Channels of the entity, clips | `CHANNEL`, `CLIP` |
| Copies of a generator | `MODIFIER` |
| Actions of a model | `MODIFIER`, without the ticks of a generator: a copy replays the pose of the original, so its overlays are read at the time of the original (decision of the Action Overlay series) |

**For the Smear Frames:** SF2 needs the time of each group (movement, pose, transform) at a past moment. It asks `ModifierTimeline` and does not learn what a Step is.

### 5.2 One walk (K8)

`ModifierPosePlayback` keeps its entry points and leaves the loop: it becomes a visitor of `ModifierStackWalk`, which also gives the path of the properties of each stack. There is one order of ancestors, form and film, in one method.

**Care:** the pose walk prepares the Variables rules even when it has nothing to do, and other code reads what it left on the maps (the planner of the copies, `FilmObjectOffsets`, `ParticleAgeRamp`). That has to stay: the rules are prepared as today, whoever takes part.

### 5.3 Whether it runs (K5)

The walk asks before it calls: a modifier that is muted, or whose `enabled` is off at its tick, is not visited. The capability methods lose that code.

- `ModifierGate.open(modifier, env)` is that question. What reads a modifier at **other** ticks (the ropes and the particles, which make past ticks again) asks it too.
- The ones that still act when they are off keep their own answer: a Trail that was just switched off fades out. No walk visits them, so the hook that was planned for this (`Modifier#gatesItself()`) was not needed (section 10).
- A Step is asked by the timeline, at the time it receives.

### 5.4 How strong, and where (K6, K7)

- `Modifier#strengthAt(env)`: the envelope between 0 and 1, times the fade of the animation state. The fade travels in `ModifierEnv`, so nobody asks the frame for it.
- `PoseReach` (`modifiers/runtime`, next to `LimbReach`): from a target and an env, how strong the modifier is on the form, on its base transform, on a body part or on a bone. The four appliers use it and keep only their maths.

### 5.5 Tables that can grow (K9)

A capability with a table is described by an object and registered, instead of written in the collector:

```java
/** A capability whose modifiers fill a table for each form. */
public final class ModifierCapability<T>
{
    /**
     * @param marker     what a modifier implements to take part
     * @param table      makes an empty table
     * @param contribute writes one modifier on the table
     * @param finish     the table the draws read, or null when it says nothing
     */
    /* As written in SC4: in ModifierCapabilities, and with where the form is and the pass (section 10) */
    public static <M, T, R> ModifierCapability<R> register(String id, Class<M> marker, Supplier<T> table, Contributor<M, T> contribute, Finisher<T, R> finish)
}
```

- `ModifierCapabilityTables#get(capability)` gives the table. The seven that exist keep their methods (`color()`, `glint()`...), which read from it, so **no renderer changes**.
- What is special of one type leaves the collector: the clock of the Glint goes to the contributor of the Glint.
- **Rule from here on:** a new type keeps its interface, its target and its table in **its own package** and registers them. `modifiers/effects` keeps only what is common. The seven old ones stay where they are.
- It is internal, as the geometry contract, until one more type has used it. Then it is documented for addons.

### 5.6 Colours in the order of the stack (K1)

`ColorTable#plan` writes the effects of the shader (Tint, Paint, Grade) in the order they were contributed. The shader already runs them in the order it is given, on models and on particles. What was found while writing it is in section 10.

| Stays as it is | Why |
|---|---|
| Glows and luminous paints after the effects of the shader | They are draws of their own, over the form |
| The alphas | They only multiply or set the opacity |
| The pass over the whole texture, used where the shader cannot run | It takes one grade and one paint, and nothing else. **Those two do follow the order since SC5** |

What goes past the limit of effects of the shader is now the **last ones of the stack**, and `ColorLimitOverflow` says the same. Saved films are section 8.

### 5.7 Trail and Array (K10)

The case that exists: a Trail spaced by distance follows the path of **each copy** of the Array after it, instead of the path of the form. With one more generator it stops doing it. The general form is that any generator spaced by distance follows the copies of the one after it, at any place of the
nesting. Written in SC7 (section 10).

## 6. Phases

Each phase compiles, is one commit or more, and keeps the behaviour except where it says so. One phase per request.

| Phase | Content | Closes | Difficulty and reasoning |
|---|---|---|---|
| **SC0** ✅ | This blueprint | | |
| **SC1** ✅ | `ModifierClock`: the six walks and the Action Overlay use it. **Fixes the Action Overlay** | K2, K3 | **Medium** · reasoning high |
| **SC2** ✅ | `ITimeModifier`, `TimeTarget`, `ModifierTimeline`. The Step implements it and `StepTimeline` goes away. The rule on the `time` of a Step is read in the one loop | K4, K13 to K15 | **High** · reasoning high. 56 calls in film, live, physics, particles and the walks |
| **SC3** ✅ | One walk, and the gate in the core. The walk on the properties takes the same order as the others | K5, K8, K12, K16 | **High** · reasoning high. Every modifier goes through it |
| **SC4** ✅ | Tables that can grow. The seven that exist move to it | K9 | **Medium** · reasoning medium |
| **SC5** ✅ | Colours in the order of the stack. **Tell the author before it starts** and when it ends, to decide when it goes to `master` (section 8) | K1 | **Medium** · reasoning medium. Little code |
| **SC6** ✅ | `strengthAt` and `PoseReach`, with the fade of the states in every modifier with an envelope | K6, K7 | **Medium** · reasoning medium |
| **SC7** ✅ | *Optional:* the general form of the Trail that follows an Array | K10, K17, K18 | **Medium** · reasoning high |
| **SC8** ✅ | The tip of the list in the 22 languages, the design document, `how-to-modifier.md` (time, gate, strength, a new table), review of the limits, in-game checklist | K11 | **Low** · reasoning low |

**Order against the Smear Frames.** SC1 to SC4 go **before** SF1a: SF1a registers its table with SC4, `SmearModifier` leaves the gate to the core and SF2 asks the timeline. SC5 to SC8 do not depend on Smear and can go before, between or after its phases. SC5 does not depend on SC1 to SC4 either.

**Cut line.** After any phase the code is complete. If time runs short, SC1 is worth having by itself, as it fixes a fault.

## 7. Verification

**The net.** The checks that covered this part were pruned on 2026-12-16 (`307e3f296`), and what is left covers little of it (`check_rule_time.py`, `check_modifier_capability.py`, `check_color_modifiers.py`, `check_modifier_type_contract.py`). SC1 to SC3 and SC6 bring back **into the scratch folder**,
from the commit before that one:

| Phase | Checks brought back |
|---|---|
| SC1, SC2 | `StepCheck`, `ModifierOwnTimeCheck`, `RuleTimeTrailCheck`, `RuleTimeStateCheck`, `ReplayOrderCheck` |
| SC3 | `TrailPhasesCheck`, `ResultPoseDeltasCheck`, `MathPoseCheck`, `ReplacePoseCheck`, `OverlayTransformCheck`, `OverlayTextureCheck`, `TrailFactorsCheck` |
| SC6 | The ones of SC3 |

They run on the code **before** the change first, so a failure that was already there is not blamed on the phase. They are kept out of the commits, by the rule of `AGENTS.md`.

- **Comparison.** SC2 and SC3 also compare the old and the new code over the same stacks made at random (types, scopes, keys, two Steps, a Trail, a rule on `time`), number by number.
- **One check is worth keeping:** that **every** walk gives a modifier the same time. It is what failed in K2 without anybody noticing. It goes into `check_rule_time.py`, which already compares two walks.
- **The other versions.** After the merge, the conflicts expected are in `StepLiveHold`, `CopyFilmRenderer`, `CopyLiveRenderer` and `CopyRenderer` (1.21.11 and 26.x).

**In the game (the author):** the list of the whole series is section 11.

## 8. Decisions (closed by the author, 2026-12-23)

| Id | Decision |
|---|---|
| **D-SC1** | **The colours are fixed on this branch (SC5) and only that is brought to `master` with a cherry-pick**, for a second release candidate of 3.0 |
| **D-SC2** | **Every modifier with an envelope follows the fade of the animation state** (SC6): Shake, Math, Replace, Material and ropes, as the overlays do (a Trail and an Array draw no copies from a state: section 10, SC6). A state with a Shake comes in little by little and not at once. The ones with no envelope (colours, glint, outlines, particles) stay as they are |

**What D-SC1 asks of SC5:**

- **It has to apply on `master` by itself.** It is one commit, or a few in a row, with nothing of SC1 to SC4 in it. If those are done by then, SC5 leaves out what depends on them. It is tried on `master` in a separate worktree, where it has to compile and pass `check_color_modifiers.py`, before it is given as finished.
- **The author is told when SC5 is reached**, to choose between bringing it to `master` as soon as it ends or with all the phases. The cherry-pick itself is done only when the author says so.
- **No mark in the saved data.** The change arrives before 3.0 is published. A film made with a beta or with the first candidate that has a Grade or a Paint above a Tint, or a Grade above a Paint, changes its look: it goes in the notes of the candidate, with the way back (put them in the order Tint, Paint, Grade).
- **If 3.0 is published without it**, this has to be decided again: there would be films made with a published version. The way out is a mark on each colour modifier saved from then on. Without it, the effects that meet on a form run in the old order, and the panel offers to change to the new one.

## 9. Risks

- **K2 changes films.** An Action Overlay below a Step will start to be held. It is what the Step promises, but a film may have been made around the fault. It goes in the notes of the version.
- **Two Steps with keys.** Today "is it covered" reads the settings at the real tick and "what time is it" at the time the Step before left. The fold reads both at the second one. They only differ with two Steps whose groups are keyed. The comparison of SC2 has to count that case apart.
- **Rules left on the maps.** What the Variables rules give is kept in a place shared by the whole replay, and some code trusts that another walk left it there (section 5.2). SC3 keeps that as it is. Making it travel with the draw would be cleaner, but it is not needed by anything here.
- **Merges.** While this branch is apart, `master` goes on with fixes for 3.0. `StepTimeline` disappeared in SC2: a fix in it on `master` has to be moved by hand to `ModifierTimeline` (the loop) or `StepCoverage` (what a Step covers).

## 10. Implementation notes

### SC5 ✅ Colours in the order of the stack (2026-12-23)

The detail is at the end of [color-modifiers-blueprint.md](color-modifiers-blueprint.md), which is also on `master`. Besides `ColorTable#plan` and `ColorLimitOverflow`, three places relied on the old order:

| Place | What was done |
|---|---|
| The migration of the old `color_effects` made the Grade first and the Paint after | The Paint goes above the Grade. **Without this, old films would have changed their look** |
| The pass over the whole texture painted and then graded | Two passes when the grade is above the paint (`ColorTexturePasses`) |
| Particles over a shader pack added the light of a grade as if nothing ran after it | The tints and paints below the grade change that light |

- **Tried on `master`** (`af9925d07`, in a separate worktree): it applies with no conflict, compiles and passes `check_color_modifiers.py`, `check_color_migration.py`, `check_modifier_capability.py`, `check_modifier_type_contract.py` and `check_render_layers.py`.
- **Nothing changes in the old order:** 1092 random draws of the particle shader in the order Tint, Paint, Grade give the same as before (scratch test).
- **Left as a limit:** particles under a shader pack with a mask read inside each particle (the reason is in the colour document).
- **Two GPU checks already failed before this**, on `master` without the change: `GlowShaderCheck` ("Halo center") and the negative paint of `ColorLayersShaderCheck`. Not looked into here.

**To see in the game:** a Grade above and below a Tint on a model, with and without a pack; the same on particles; an old 2.2 form with a paint and a grade.

**For the notes of the release candidate:** *The Tint, Paint and Grade modifiers now run in the order of the list. Projects saved with a previous beta or candidate of 3.0 look different where a Grade or a Paint is above a Tint, or a Grade is above a Paint. To get the previous look back, put them in the order Tint, Paint, Grade.*

### SC1 ✅ One clock for every walk (2026-12-23)

`ModifierClock` (`modifiers/runtime`) has the recipe: the tick of the generator, the rule on `time`, the Steps before. It is made once per walk (`form`, `channel` or `clip`, for what the walk reads) and gives each modifier its `ModifierEnv`. The pose, the tables, the properties, the channels, the clips,
the copies and the Action Overlay ask it, and nothing else calls `ModifierOwnTime#resolveHost`. `StepTimeline` stays behind it until SC2.

- **The Action Overlay** is held by a Step and follows the rule on its `time`. It takes the order of the whole tree, as the pose does, so a Step of a parent form counts for a state on a nested one. The ticks of a generator are left out, as section 5.1 says. `OverlayActionsApplier#apply` takes the form instead of its stack.
- **The copies** (`CopyRenderer#stateOf`) now count the Steps too. Nothing changes on screen: no type implements `ICopyModifier` yet.
- **Compared with the code before:** 33 437 readings over 3000 random sets of stacks (nested forms, anchors, two or more Steps, keys, rules, ticks of a copy). The pose, the tables, the properties, the channels and the clips are identical. Only the Action Overlay and the copies change, and only with a Step or a rule.
- **Checks:** `check_rule_time.py` asks every walk for the time of one modifier (all but the clips, which need a film, and the copies, which are in the client; the comparison covers both). It fails with the old Action Overlay. The five checks of section 7 pass before and after.
- **Cost** with 10 modifiers, outside the game: the same time or a little less, and up to 1 KB less memory per pose walk with a Step.
- **Found on the way:** K12 and K13. They are left for SC3 and SC2, which rewrite those two places.

**To see in the game:** an Action Overlay with several keys, below a Step of 8; the same with a rule on its `time`; and inside a Trail.

**For the notes of 3.0.1:** *The Action Overlay now follows the Step above it and the rules on its time. A film that has one below a Step will show its actions change on the steps.*

### SC2 ✅ What changes the time is a capability (2026-12-23)

`StepTimeline` (16 loops, 600 lines) and `StepSettings` are gone. In their place:

| Class | What it has |
|---|---|
| `ITimeModifier` (`modifiers/effects`) | What a modifier that changes the time says: what it covers, the time it gives, how far behind it can be |
| `TimeTarget` (`modifiers/effects`) | What is read: a modifier, a property, a transform, a pose, a channel, a clip track... |
| `ModifierTimeline` (`modifiers/runtime`) | The only loop. `timeOf`, `covers` and `lagOf` ask it. A stack where nothing changes the time is `NONE`, which costs nothing |
| `ProceduralSplit` (`modifiers/runtime`) | The bones of a mob that show another time, which was inside `StepTimeline` |
| `StepCoverage` (`modifiers/step`) | What a Step covers: its groups, its bindings and its scope. Only the Step uses it |

Nothing outside the `step` package and its panel asks for a `StepModifier` now. A second type that changes the time (a time offset, a loop) only has to implement the capability.

- **Two changes from section 5.1.** `applyTime` also takes the time that comes in: with a rule on the `time` of the Step, the tick its keys are read at and the time it steps are not the same. `TimeTarget` is in `effects`, where the targets of the other capabilities are.
- **Faults closed:** K13, K14 and K15. The last two came out while moving the code, and are the same kind as K2: something below a Step that did not follow it.
- **Compared with the code before:** 416 000 answers over 4000 random stacks (groups, scopes, limbs, bindings of every kind, keys, rules), with what the film and the properties ask among them. All are the same but 354: how much past the copies keep, with several Steps that have keys. The old one fell short in 104 of 20 000 tries
  with two keyed Steps, which left a copy with no pose to read. The new one in none. The 33 437 lines of SC1 are the same.
- **Checks:** `check_rule_time.py` also covers a rule on the time of a Step and an Array below one. The five checks of section 7 pass (`StepCheck` through a stand-in with the old names).
- **Cost** outside the game: walks with a Step take between 10 and 40 % less; without one, the same. A walk with Steps makes up to 0.7 KB more of short-lived objects.
- **Not covered outside the game:** the live Step on a player (`StepLiveHold`) and the physics, which need the game. Their questions are in the comparison, but not the classes themselves.

**To see in the game:** a Step with each of its groups on its own, in a film and on a morphed player, with a mob, a model with physics and a particle form; the particle form also with the Step in the replay; a Trail and an Array with keys, below a Step.

**For the notes of 3.0.1:** *A Step placed in the replay (or in an animation state) now also holds the particle forms. An Array with keyed parameters below a Step changes on the steps, as a Trail does. A rule on the time of a Step works.*

### SC3 ✅ One walk, and the switch in the core (2026-12-23)

| Class (`modifiers/runtime`) | What it has |
|---|---|
| `ModifierHostStacks` | The stacks that reach a form and their order: ancestors, the form, the context stack. The only place that knows it. The walk, the mask and the timeline ask it |
| `ModifierStackPlace` | Where the form is, seen from the owner of a stack: the chain of limbs, the path of the properties, whether a framebuffer form is in between |
| `ModifierStackWalk` | The walk. The pose is a visitor of it, as the tables were. It gives the timeline of a form at any depth too |
| `ModifierGate` | Whether a modifier runs: its eye, the one of its folder, and `enabled` with its keys and rules |

- **The switch.** The walks, the timeline and the Action Overlay ask `ModifierGate` before they call a modifier. The types lost their own question (14 places). The ropes and the particles ask it for the past ticks they make again.
- **What still answers by itself, and why:** the Trail (it fades out after it is switched off), the Variables (they are read without the rules they are about to give), `ColorLimitOverflow` (it judges the stored values for the editor) and `entityTransformTracks` (it only looks at the eye, as it has no tick).
- **Kept as it was:** the pose walk prepares the Variables rules even when nothing moves the pose, as section 5.2 asks.
- **Nested forms (K12).** The timeline knows the chain from the owner of each modifier to the form, so a target is found from the point of view of that owner (`TimeTarget#from`). With that:
  - the property bindings of a body part follow a Step of the parent form;
  - the particles and the physics of a body part do too (the physics by reading: they need the game);
  - a Step that chose the limb `arm` of the form no longer reaches a bone named `arm` of a body part.
- **K16.** As a Step now holds everything in the body parts, the option that leaves them out had to work. A binding on a property of a body part still counts with it off.
- **Order, as before:** a Step in the replay comes after the modifiers of the forms unless it is anchored before one, so it does not hold the modifiers of a body part. It holds its keys, its particles and its physics.
- **Compared with the code before:** 100 010 results over 5000 random scenes with **every type** of modifier (values, scopes, limbs, bindings, keys, rules, copies; on, muted, disabled, keyed off), with what the pose, the seven tables, the properties, the channels, the clips and the actions leave. All are the same but 4, the four with a Step that leaves out the body parts (K16).
- **Checks:** `check_rule_time.py` also covers that no walk calls a modifier that is off, whatever switches it off, and what a Step does to a body part. `check_glint.py`, `check_outline.py`, `check_outline_geometry.py`, `check_color_modifiers.py` and `check_overlay_pose.py` ask the gate where they called a muted modifier by hand. The seven checks of
  section 7 pass (three of them with the same change).
- **Cost** outside the game, 10 modifiers: the pose walk takes a little less, and about a third less when they are off. The walk on the properties takes 0.05 to 0.2 µs more, as it now looks at the stacks above.
- **For addons:** a capability method is no longer called on a modifier that is off. One that still asks works the same.

**To see in the game:** a modifier switched off with its eye, with the one of its folder, with a key and with a rule; a Trail switched off with its fade; a form with a body part (a particle form, a model with physics) and a Step on the parent, with "Include body parts" on and off.

**For the notes of 3.0.1:** *A Step on a form now holds everything in its body parts: particles, physics and the properties their modifiers change. The option "Include body parts" of the Step works.*

### SC4 ✅ Tables that can grow (2026-12-23)

| Class (`modifiers/runtime`) | What it has |
|---|---|
| `ModifierCapability` | One capability with a table: what a modifier implements, how the table is made, written and closed. It is also the key its table is read with |
| `ModifierCapabilities` | The list, `register`, and the seven that existed. The clock of the Glint is in the contributor of the Glint |
| `ModifierCapabilityTables` | `get(capability)`. The old methods (`color()`, `glint()`...) read from it, so **no renderer changed** |

- **Adding a table** is one constant in the package of the type: `ModifierCapabilities.register("smear", ISmearModifier.class, SmearTable::new, contributor, finisher)`. The class of the type has to name that constant, so it exists before the first form with the modifier is drawn. If it is late, the table starts on the next draw.
- **The contributor** gets the modifier, the table, where the form is from its stack (`ModifierStackPlace`), the evaluation and the pass (the form, the limits of the colour shader, the real tick).
- **No bits.** A table is made by the first modifier that writes on it, so the mask of the walk went away and with it a limit of 32 capabilities.
- **Compared with the code before:** the 100 010 results of SC3 are the same, with no exception.
- **Checks:** `check_modifier_capability.py` registers a table of its own, from outside of the core, on a modifier that also gives colour.
- **Cost** outside the game: 10 modifiers with tables, 1.78 to 1.54 µs; 10 without, the same; a form with none, 0.02 µs more.
- **Internal** until the geometry has used it. Then it is documented for addons.

**To see in the game:** nothing new. A form with colours, glint, outlines, a rope and particles looks as before.

### SC6 ✅ How strong, and where (2026-12-23)

| What | Where |
|---|---|
| `Modifier#envelopeAt(context, maps, tick)` | The envelope, 0 to 1, with its keys and rules. Twelve places read it by hand |
| `Modifier#strengthAt(env)` | The envelope times the fade. The overlays, Shake, Math, Replace, Material and the ropes read it |
| `ModifierEnv#fade` | The fade of the state, for the modifiers **of that state**. The walks put it there (`ModifierPlaybackFrame#fadeOf`) |
| `PoseReach` (`modifiers/runtime`) | How strong a modifier is on the form, its base transform, a body part and each bone. The four pose appliers keep their maths: 452 lines less, 182 in the new class |

- **Only what belongs to the state fades.** The fade was kept for the whole form, so taking it as it was would also weaken a Shake of the form each time a state starts or ends.
- **Kept as it was:** the keys a state has for a modifier *of the form* apply at once, with no fade. Mixing them is mixing each value with the stored one, which is another feature.
- **A Trail or an Array in a state draws no copies**, before this phase too: nothing that draws copies looks at the stack of a state. There is nothing to fade, so the part of D-SC2 about them waits for that.
- **Material:** its values fade; the culling is a step, on while the strength is above 0.
- **A fade that is not a number is none.** A state killed with no fade out could give one (0/0).
- **Compared with the code before**, over 5000 random scenes (100 010 results): with no fade all are the same. With a fade of 0.6, 335 change, all in a state that owns a modifier with an envelope.
- **Checks:** `check_modifier_type_contract.py` also covers, for Shake, Math, Replace, Material and Leash, that half of the fade is half of the envelope and that a modifier of the form does not notice the state. The seven checks of section 7 pass before and after.
- **Cost** outside the game, 10 Shakes: on 40 bones 34.9 to 35.5 µs, on a form 5.6 to 6.4 µs.

**To see in the game** (not in the state editor, whose preview draws a state with no fade): a state with fade in and fade out and a Shake, a Math, a Material and a Leash in it; the same Shake in the form, which must not change when the state starts or ends.

**For the notes of 3.0.1:** *The modifiers of an animation state now come in and go out with its fade: Shake, Math, Replace, Material, Leash and Fishing line, as the Overlays did.*

### SC7 ✅ A Trail follows what comes after it (2026-12-23)

- **The rule.** A Trail spaced by distance follows each copy the generators **after** it move around the form: the form plus the places of that copy. It holds for any number of generators and at any place of the nesting (`CopyNesting#plan`), and the special case for two is gone.
- **How.** The plan is made once for each combination of copies of the generators that move (a *branch*). What comes before the first Trail that follows is shared. With nothing to follow there is one branch, which is the plain plan.
- **What counts as moving:** an Array with an offset object. An Array with a fixed step moves nothing, so it adds no branch. What comes **before** the Trail does not count either: the Trail copies that copy as it is now.
- **The path** (`TrailCopyPath`) takes several places, and it does not grow while the Trail is off (K18).
- **Kept paths** (`CopyEnvironment.FormPath#kept`, `TrailFilmAxes`). A film keeps the path of each copy until something of its replays is edited. Copies that follow the form use stretches as long as the look-back; frozen ones need the path from the first tick, or they move with its start (K17).
- **When a path cannot be kept:** the Array has keys, an expression or a rule on what places its copies, or its object is a limb. Then the path is made in every frame, as before, and frozen copies still slide: the past of the copy does change from one frame to the next.
- **As before:** only in films, and the delay of an Array or of a Trail in between does not shift the path.
- **Compared with the code before:** 4000 random nestings of one to four generators. With nothing to follow, or with the pair that already worked, all are the same; only the general case changes (318). In a film of 390 ticks the kept paths give the same copies as the ones made in each frame.
- **Checks:** `check_array_modifier.py` covers the general form, K17 and K18. The seven checks of the Trail brought back from the history pass before and after, and so does the random comparison of SC3 (100 010 results).
- **Cost** outside the game, for one plan: a Trail and an Array of two, 0.70 to 0.03 ms; a Trail and two Arrays of five that turn, 26 to 0.8 ms (kept against made in each frame). After an edit the frozen ones are measured again from the first tick, once.

**To see in the game:** a Trail (Distance) and two Arrays, one with an offset object that turns around the form and one with a fixed step, in both orders; the same with Freeze on, after tick 200; a Trail that comes on in the middle of the film; moving the keys of the object while the film is paused.

**For the notes of 3.0.1:** *A Trail spaced by distance follows the copies of the Arrays after it with any number of them. Its frozen copies no longer slide after 200 ticks, and a Trail that comes on in the middle of a film no longer shows copies from before.*

### SC8 ✅ Texts, documents and limits (2026-12-23)

- **The tip of the list** (`reorder_hint`, 22 languages) says that dragging only changes the order, how to change the owner, and that the order matters for the colours too. Each language names the options of the menu with its own labels. Not reviewed by a native speaker: Arabic, Azerbaijani, Persian, Hebrew, Hungarian, Thai and Urdu are
  the ones to look at first.
- **The design document** (`bbs-3.0-modifiers-and-variables.md`) said that the bottom track runs first, that each modifier sees the ones below, and that the order between the form and the film is not saved. The three are corrected.
- **`how-to-modifier.md`** has a table of what the core answers and who does (order, time, switch, strength, reach, tables), and the names of classes that changed.
- **The guides** of the Trail and of the Step, and the Smear blueprint, say what this series changed for them.
- **Checks:** the 35 of the repository pass. `check_shared_library.py` did not compile here, for a reason that is not of this series: it took the first Gson of the Gradle cache, an old one. It now takes the one of the game, as the other checks do.

## 11. To see in the game

Outside of the game everything is compared with the code before, number by number. What is left is what only the game shows.

**The same as before**

- [ ] A film with several kinds of modifiers (pose, colours, glint, outlines, a rope, particles) looks the same.
- [ ] A modifier switched off with its eye, with the one of its folder, with a key and with a rule. A Trail switched off with its fade.

**The time (SC1, SC2, SC3)**

- [ ] An Action Overlay with several keys below a Step of 8; the same with a rule on its `time`; and inside a Trail.
- [ ] A Step with each of its groups on its own, in a film and on a morphed player, with a mob, a model with physics and a particle form. The particle form also with the Step in the replay.
- [ ] A Trail of 10 copies and an Array with keys, with the Step above and below.
- [ ] A form with a body part (particles, a model with physics) and a Step on the parent, with "Include body parts" on and off.

**The colours (SC5)**

- [ ] A Grade above and below a Tint, on a model, a mob, a block, a label and a particle, with a shader pack and without.
- [ ] A film with a Grade above a Tint made before the change: it follows the stack, and the Grade below the Tint gives the old look.
- [ ] An old 2.2 form with a paint and a grade keeps its look.

**The fade of the states (SC6)**, in the world and not in the state editor, whose preview has no fade

- [ ] A state with fade in and out and a Shake, a Math, a Material and a Leash.
- [ ] A Shake in the form itself does not change when the state starts or ends.

**Trail and Array (SC7)**

- [ ] A Trail (Distance) and two Arrays after it, one with an offset object that turns around the form and one with a fixed step, in both orders.
- [ ] The same with Freeze on, after tick 200: the copies stay where they were left.
- [ ] A Trail that comes on in the middle of the film shows nothing from before.
- [ ] Moving the keys of the object with the film paused moves the copies.

**The texts (SC8)**

- [ ] The tip of the list, in Spanish and in another language: it fits, and its options are the ones of the menu.

## 12. For the notes of 3.0.1

- *A Step holds more of what is after it: the Action Overlay, the Arrays with keys, and everything in the body parts of the form (particles, physics, properties). Placed in a replay or in an animation state, it also holds the particle forms. Its option "Include body parts" works, and so does a rule on its time.* A film that has one of these
  below a Step will show it change on the steps.
- *The modifiers of an animation state come in and go out with its fade: Shake, Math, Replace, Material, Leash and Fishing line, as the Overlays did.*
- *A Trail spaced by distance follows the copies of the Arrays after it, with any number of them. Its frozen copies no longer slide after 200 ticks, and a Trail that comes on in the middle of a film no longer shows copies from before.*
- The colours in the order of the list are in the notes of the second release candidate of 3.0 (SC5).

## 13. What stays as a limit

Reviewed at the end of the series. None is left out for lack of time: each one is another feature, or cannot be done.

| Limit | Why |
|---|---|
| A Trail or an Array in an animation state draws no copies | Another feature: nothing that draws copies looks at the stack of a state |
| The keys a state has for a modifier **of the form** apply at once, with no fade | Another feature: each value would have to be mixed with the stored one |
| Frozen copies slide when the Array has keys or a rule on what places its copies, or its object is a limb | The past of those copies changes from one frame to the next, so there is no path to keep |
| A Trail follows the copies of an Array only in films | Live forms and the preview have no offset object |
| A delay on an Array, or a Trail in between, does not shift the path a Trail follows | As before. It shows only when the speed changes a lot within that delay |
| Colours on particles under a shader pack, with a mask read inside each particle | In the colour document |
| Two GPU checks of the history (`GlowShaderCheck`, the negative paint of `ColorLayersShaderCheck`) fail on `master` too | From before the series, not looked into |
