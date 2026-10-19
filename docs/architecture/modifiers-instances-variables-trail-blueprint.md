# Modifiers — instance context, exposed variables, Variables modifier and Trail

> **Status:** **Blueprint, signed off in conversation (2026-10-19).** **F0 ✅** (formula engine), **I0 ✅** (instance context, exposed variables, walk), **I1 ✅** (override layer), **I2 ✅** ("?" catalog), **V0 ✅** (Variables modifier core), **V1 ✅** (rules), **V2 ✅** (live values viewer), **T0 ✅** (Trail domain and time model); T1–D0 pending. F0 and I0 are compile-verified and isolated-tested, not checked in game (no UI or generator type yet).  
> **Related:** [bbs-3.0-modifiers-and-variables.md](bbs-3.0-modifiers-and-variables.md) (stack model, timeline of variables, formula profiles),  
> [modifiers-order-anchors-blueprint.md](modifiers-order-anchors-blueprint.md) (merged evaluation order),  
> [modifiers-multi-extras-params-blueprint.md](modifiers-multi-extras-params-blueprint.md) (per-target tracks),  
> [how-to-modifier.md](how-to-modifier.md) (authoring contract; gains the exposed-variables rule in the same change)

---

## 1. Problem and goal

Modifiers are closed boxes: a user can change the parameters a type shows, and nothing else. Two planned modifiers show the limit:

- **Trail** makes delayed, fading copies of the form. Users will ask: "only every 5th copy blue", "every 4th copy at full opacity", "shrink each copy in Y", "even copies only".
- **Color grade** (and any later modifier) has no way to know which copy it is working on.

Goal: treat a modifier as an **object with internal variables** (Blender-like) and add a **Variables modifier** that bridges the user and those variables with rules and free expressions, without scripting. Every modifier type declares its **exposed variables** (readable context, writable instance values) so the system stays discoverable and extensible.

This is **not** the *timeline of variables* feature (named film / replay values, `bbs.local.*` / `bbs.global.*`). The two meet later (see §7, D18).

## 2. Terms and the three levels of variables

Evaluation order uses **before / after** (rows above / below in the Modifiers timeline, which already shows evaluation order): a modifier receives the result of those before it, as in Blender.

| Level | Who can read it | Status |
|---|---|---|
| **Local** (default) | Only the rules and expressions of the Variables modifier that declares it | In this blueprint |
| **Published in the stack** | Any modifier, rule or expression of the **same host** (one form being evaluated: an entity or a replay, with its form and film / state stacks). It is never shared between entities: two players with the same form asset share the *declaration*, each has its own values and evaluation | In this blueprint |
| **Shared / global to a film or world** | Several hosts | The *timeline of variables* feature; integrates later |

Exposed variables of a modifier type come in two kinds:

- **Context (read-only):** facts the system provides, e.g. `index`, `count`, `t` (0 to 1), `copy.time`.
- **Instance (writable):** per-instance values a type lets rules override, e.g. a Trail copy's opacity, delay, offset, shadow, freeze anchor. Each has a default that comes from the type's basic parameters.

## 3. Decisions to lock

| # | Decision |
|---|----------|
| D1 | **Instance context.** A generator (first one: Trail) turns the evaluation into N+1 **instances**; the original is instance 0 (Blender Array logic), so `count` includes it and `index` runs 0..N. Modifiers **before** the generator form the state that is copied and delayed; modifiers **after** it run once per instance with its context. |
| D2 | **Nested generators** are supported from the first version. The context stacks: `index` / `count` refer to the innermost generator, and a composed path (outer index, inner index) is exposed for expressions (`var.outer.index`, depth-qualified names). A global safety valve for runaway counts is a **future setting** (disable modifier processing from the start menu); there is no per-modifier cap now. |
| D3 | **Exposed variables are an open registry per type.** A type (or an addon) registers variables with id, kind (context / instance), value type, default, and localized name and description; more can be added later without touching the core. Every new modifier must document its exposed variables (how-to rule, §6). |
| D4 | **Override layer.** Effective value of an animatable parameter or instance variable = default, then keyframes, then Variables rules. Rule operations: set, add, multiply, min, max. |
| D5 | **Overridable value types:** float, int, bool, color and **enum** in the first version; **sets** (e.g. the bones of a Limb scope) and **resources** (links) in their own later phase (V3). Enum changes are discrete. |
| D6 | **Variables modifier is a driver, not a pipeline step.** Its rules may target any modifier of the stack (form- and film-owned, in merged order) regardless of position; its position only orders it **against other Variables** modifiers. Rules can **read** only context produced by generators **before the target** modifier. |
| D7 | **Rules** are listed top to bottom and accumulate (the last rule that sets a value wins over earlier ones; add / multiply combine). Each rule has an optional **"Stop here if it matches"** flag: when it matches, later rules are skipped for that target (`switch` / `break`). |
| D8 | **Rule modes**, chosen with a mode button (like the scope button of Shake): every N (with offset), even / odd, index range, curve over `t` (interpolation selectable, linear by default), pattern (repeating value list), random (deterministic from index and seed), free expression. Each mode shows its own fields. |
| D9 | **Own variables.** A Variables modifier declares variables (name, type float / int / bool). Ownership follows modifier parameters: the **declaration and default live in the owner** (form asset or film / state), the **keys live in the replay / state** by variable id. So a form-owned variable is animated from a film without duplicating it. Each variable has a **"Publish in the stack"** check (off by default). |
| D10 | **Name clashes** between published variables are rejected: the name field turns **red while typing / parsing** when invalid or duplicated (same red mark used for any invalid expression). A published variable can also be referenced with its qualified name `ModifierName.variable`. |
| D11 | **Formula engine** is the existing `mchorse.bbs_mod.math` engine with a **Modifier Math profile** (capability profile as in the main doc), built first and independently. Built-ins live under `var.*`: `var.index`, `var.count`, `var.t`, `var.tick`, `var.copy.time`, `var.random` (random in [0, 1), deterministic per instance, tick and seed so playback, scrubbing and export agree); `bbs.local.*` / `bbs.global.*` stay reserved for the timeline of variables. Functions: `mod`, `floor`, `min`, `max`, `lerp`, `sin`, `cos`, conditionals, and `ease(name, t)` with the existing interpolation names. |
| D12 | **Trail basics (panel):** copies count, delay in **ticks per copy**, opacity curve (linear default) from recent to old with a **"Reverse opacity order"** check, minimum opacity, **Freeze** (animatable enum), **shadows** check (off by default: only the base form casts), scope **Form** with **"Propagate to body parts"** (on by default) or **Limbs**. Forms with no bones offer Form scope, and Limbs when they have body parts. |
| D13 | **Trail in the stack:** modifiers after the Trail use the **current tick** by default; a Trail toggle **"Later modifiers use the copy's time"** switches them to the copy's own time, and `var.copy.time` is available to expressions. Everything else (spatial offsets, outline per copy, shadow every N copies) is reachable through instance variables + Variables, not through panel parameters. Outline will be its own future modifier (apply before the Trail for all copies, after it for the base only). |
| D14 | **Time model.** A copy shows the form at `tick - index * delay` including form modifiers before the Trail. Two sources: a **history buffer** (one final evaluated state per tick: transform, pose, form properties; interpolated with the partial tick) used in continuous playback and for live forms; **re-evaluation** at the delayed tick when there is no history (timeline jumps, first ticks). Video export does a **pre-roll** (steps the film through the history window before the first exported frame) and then fills the buffer while exporting, so IK and physics are the real ones. Sounds and running particles are not delayed (accepted). |
| D15 | **No past yet:** copies without enough past stay hidden and fade in progressively (a configurable clamp mode is a future option). Applies to tick 0 of a replay, to a player who just morphed, and to jumps. |
| D16 | **Freeze.** In freeze mode a copy is a snapshot taken every X ticks, kept where it was taken and fading with age. Anchor mode as an exposed enum: **world** (default), **follow position** (frozen pose, moves with the form), **follow all**. The freeze enum is animatable: each copy uses the value active at the instant it represents, so previous copies stay as they were and new ones appear with the new mode (deterministic, no extra state). |
| D17 | **Limbs scope for Trail:** the copies show **only the selected bones**; per-bone weight is a multiplier of that bone's copy opacity; the Form ↔ Limbs weight crossfade mixes those opacities; only the chosen bones get their tracks, as in Shake. |
| D18 | **Timeline of variables integration** is a later step: a published variable can be linked to or read from the timeline of variables when that feature exists. |
| D19 | **Catalog panel.** Every modifier's parent-keyframe UI gets a **"?" icon** (bottom right of that UI, placed so it never covers a selectable control) that switches the panel to the catalog of exposed variables: name, kind (context / instance), value type, default, description. Names and descriptions are localized. |
| D20 | **Live values viewer** inside the Variables modifier: current `index`, `count`, `t`, declared variables and the result of each rule at the current tick. |
| D21 | **Performance posture.** No allocation per frame in per-instance evaluation; rule conditions and overrides are compiled once per rule change; evaluation cost is copies × rules, assumed by the user (no cap), documented as a risk. |

## 4. Design

### 4.1 Instance context and evaluation (domain)

- New zero-UI value `InstanceContext` (index, count, t, time offset, alpha multiplier, instance transform delta, writable instance variables, parent context for nesting).
- The evaluation walk (`ModifierEvaluationOrder`, `ModifierPosePlayback`, overlays) splits at a generator: the part before runs once; the part after runs per instance with its `InstanceContext`. The renderer receives a list of instances, each with its alpha, time offset and transform (adapter concern).
- `IModifierType` gains the exposed-variable registration (`getExposedVariables()`), open to addon extension.

### 4.2 Override layer

- A resolver in front of `ModifierKeyframeResolver`: default, keys, then rule overrides keyed by `(instanceId, paramId)` and by instance-variable id, per instance index.
- Overrides are computed in a first phase per frame: collect generators and Variables rules, then evaluate each modifier with its overrides.

### 4.3 Variables modifier

- Rules model, mode button, operations, stop flag, own variables with tracks (dynamic channels under the Variables group), local / published, red-name validation, live values panel.
- Targets are chosen from a picker listing every modifier of the stack and its overridable variables (the same picker style as Replay bindings).

### 4.4 Trail

- Domain: instance generation, time model (history buffer + re-evaluation + pre-roll), freeze snapshots, opacity curve.
- Adapter: draws instances (N draws), alpha, Limbs-only rendering (bone visibility per copy), shadow toggle, order of drawing (oldest behind).
- Panel and scopes follow Shake's structure.

## 5. Phases

One phase per request; each compiles and is checked in game before the next. Reasoning levels: **low / medium / high / very high** (very high only where the risk is exceptional).

| Phase | Reasoning | Content | Check |
|-------|-----------|---------|-------|
| **F0** ✅ | **Medium** | Formula engine with the Modifier Math profile on `mchorse.bbs_mod.math`: capability profile, `var.*` namespace with a context provider interface, `ease(name, t)`, `mod`, `lerp`, deterministic `var.random`, error reporting with a position (for the red mark). Isolated tests. | Expressions parse and evaluate; invalid input reports an error and a position. |
| **I0** ✅ | **High** | `InstanceContext`, exposed-variable registry on `IModifierType` (open to addons, localized metadata), evaluation split at a generator, nested contexts, no render yet. Isolated tests with a stub generator. | A stub generator yields N instances with the right `index`, `count`, `t`; nesting composes. |
| **I1** ✅ | **High** | Override layer: resolution order, operations (set / add / multiply / min / max), per-instance overrides, enum / bool / color / float / int, keys under overrides. | A hand-built override changes a parameter of a modifier after the generator for chosen instances only. |
| **I2** ✅ | **Medium** | "?" catalog panel in the parent-keyframe UI (placement that does not cover controls), entries from the registry; the how-to rule is already documented. Strings en / es. | Every type shows its exposed variables; nothing underneath becomes unselectable. |
| **V0** ✅ | **High** | Variables modifier core: declared variables, dynamic tracks, ownership (declaration in owner, keys in replay by id), local / published, name validation (red), qualified names. | A form-owned variable is animated from a film without duplication; a clashing name turns red. |
| **V1** ✅ | **High** | Rules: targets anywhere in the stack (driver model), modes with the mode button, operations, accumulation, "Stop here if it matches", order among Variables. Strings en / es. | Every-N, even / odd, range, curve, pattern, random and expression rules change the intended instances only. |
| **V2** ✅ | **Medium** | Variables panel polish: rule list UI, live values viewer, red parse errors in expression fields. | Values match what the rules do at the playhead. |
| **T0** ✅ | **Very high** | Trail domain: instance generation, time model (history buffer, re-evaluation fallback, pre-roll in export, live forms, hidden-until-past), freeze snapshots with the animatable enum. Isolated tests for the time model; verification of the export path. | Deterministic copies in playback, scrubbing and export; no copies pile up at the start. |
| **T1** | **High** | Trail render adapter: N draws with alpha, oldest behind, Limbs-only copies with per-bone weight opacity, shadow toggle. | Copies look right in the film view, the form editor and live; shadows only when enabled. |
| **T2** | **Medium** | Trail modifier type and panel: basics (D12), scopes with propagate, curve opacity with reverse check, "Later modifiers use the copy's time", exposed instance variables registered. Strings en / es. | The basic Trail works without Variables; the catalog lists its variables. |
| **T3** | **High** | Nested generators: composed context, nested history, global ordering; examples (Trail inside Trail). | Two Trails compose predictably; variables see the innermost context and the composed path. |
| **V3** | **Medium–High** | Sets and resources overrides (non-animable): per-instance bone sets and resource links. | A rule changes which bones a Limbs modifier affects per copy. |
| **D0** | **Low** | Docs: how-to, README, edge cases, mark phases. | Pass over Trail + Variables + a Color grade stand-in. |

### F0 implementation notes ✅

- New package `mchorse.bbs_mod.modifiers.math` on top of the shared `mchorse.bbs_mod.math` engine (no engine change):
  - `ModifierMathBuilder` (the profile): a `MathBuilder` without the non-deterministic and string functions (`random`, `randomi`, `roll`, `rolli`, `str_*`, `lerprotate`), plus `ease("name", t)` (names of `Interpolations.MAP`, `t` clamped to 0..1) and deterministic `rand(seed[, seed2])`. Built-in variables `var.index`, `var.count`, `var.t`, `var.tick`, `var.copy.time`, `var.random` with setters (`setInstance`, `setTick`, `setCopyTime`, `setRandom`); `var.t` = index / (count - 1), 0 for a single instance. `declare(name)` adds user variables (valid dotted identifier, not built-in, not `bbs.*`, not a duplicate; returns `null` otherwise, which is what the red name mark in V0 uses). `unit(seed)` / `instanceRandom(seed, index, tick)` give the deterministic [0, 1) values for `var.random`.
  - `ModifierFormula.compile(builder, text)` never throws: it keeps a `ModifierFormula.Error(message, start, end)` for the red mark and evaluates to 0 when invalid; `evaluate()` / `evaluateBoolean()` read the builder's current values.
  - `ModifierFormulaValidator` (package-private) runs before the engine and reports positions for: empty input, illegal characters, unmatched / unclosed parentheses, unknown functions and variables (string literals are ignored), unknown interpolation names. Engine errors that have no position cover the whole text.
- One builder per evaluator (it holds the variable values; not thread-safe). The existing camera Math clip keeps its own `MathBuilder`; nothing else changed.
- Isolated run (`Check18`, 48 checks): built-ins and instance values, ternaries, `mod` / `lerp` / `clamp` / `floor`, `ease` (linear, sine, cubic, quad, clamping), deterministic `rand` and `unit`, declared variables and the reserved / duplicate / invalid names, removed functions, error positions, independent builders.

### I0 implementation notes ✅

- New package `mchorse.bbs_mod.modifiers.instances` (domain, no Minecraft):
  - `ExposedVariable` (record: id, kind CONTEXT / INSTANCE, value type FLOAT / INT / BOOL / COLOR / ENUM, default, enum options, name and description localization keys; formula name `var.<id>`). `IModifierType#getExposedVariables()` (default none) is the type's own list.
  - `ExposedVariableRegistry`: **open** extras per type id (`register` rejects duplicate ids, `variablesOf(type)` = own + extras, `find`, `clearExtras`), so forgotten or addon variables are added without touching the type.
  - `GeneratorVariables.CONTEXT`: the context variables every generator provides (`index`, `count`, `t`, `copy.time`, `outer.index`, `outer.count`, `outer.t`, `depth`); keys under `bbs.ui.forms.editors.modifiers.var.*` (strings come with I2).
  - `InstanceContext` (immutable, nests): `ROOT`, index / count / t of the innermost generator, `getDepth`, `getPath` (outermost first), `getParent`, time offset (adds up over nested generators), alpha (multiplies), `copyTime(tick)`, instance variables (`get(id, fallback)`). Built with `InstanceContext.builder(parent, index, count)`; instance 0 is the original, so `count` includes it and counts below 1 collapse to the original.
  - `IInstanceGenerator` (implemented by a `Modifier`): `getInstanceCount()` and `configureInstance(builder)` (time offset, alpha, instance variables; index 0 stays at the defaults).
  - `InstanceWalk`: walks the merged evaluation order; modifiers before a generator are visited once, the ones after it once per instance with that instance's context, nesting expands again at the next generator (`z[0, 1]` = inner copy 1 of outer copy 0). A `Host` supplies enabled / keyed counts / adjustments; disabled modifiers and generators are skipped; `countInstances` gives the product for cost diagnostics. No cap (D2).
- `ModifierMathBuilder` gains `var.outer.index`, `var.outer.count`, `var.outer.t` (0, 1, 0 without an outer generator), `var.depth`, and `setInstance(InstanceContext, tick)` (also sets `var.tick` and `var.copy.time`).
- Isolated run (`Check19`): no generator, one generator, generator last, nested order and counts, context values (offsets, alpha, `t`, instance variables, copy time), nested composition (offsets add, alphas multiply, path, parent), host overrides (disabled, keyed counts, disabled generator), count 0, the builder reading the context, the registry (extras, duplicates, enum, clear).
- Not wired into playback yet: no generator type exists, so `ModifierPosePlayback` / overlays are unchanged. The split joins the playback walk in T0, together with the delayed time model, where the first generator (Trail) appears.

### I1 implementation notes ✅

- New package `mchorse.bbs_mod.modifiers.overrides` (domain):
  - `OverrideOp`: `SET`, `ADD`, `MULTIPLY`, `MIN`, `MAX`.
  - `OverrideMath.apply(type, op, base, operand[, optionCount])`: type-aware. FLOAT plain; INT rounded; BOOL (`SET` replaces, `ADD` / `MAX` = OR, `MULTIPLY` / `MIN` = AND); ENUM only `SET`, index clamped to the options (other operations keep the base); COLOR packed ARGB, `SET` replaces and the rest work per channel (add and min / max clamped to 0..255, multiply as a 0..1 factor). Values travel as `double`.
  - `ModifierOverrides`: the overrides in force for one evaluation (one instance at one tick). Targets are `(owner, id)`: a parameter (owner = modifier instance id) or an instance variable (owner = the generator). Overrides of a target accumulate in insertion order; `stop(owner, id)` makes later ones ignored (the rule flag "Stop here if it matches", used by V1). Mutable, one per evaluation.
  - `ModifierParamResolver`: effective value = default, then keys, then overrides (`resolveFloat / Int / Boolean / Enum / Color`, plus `resolveInstanceValue(context, overrides, generatorId, variable)` for instance variables: the value the generator put in the context, or the variable's default, then overrides). Keys stay in charge underneath (an `ADD 0.5` rides on the keyed curve). Bools and enums read float channels when keyed; colors have no keyed source yet (the first color parameter wires it; the override path is ready).
- Isolated run (`Check20`, 70 checks): every operation per type, ordering and accumulation, stop, owner separation, resolver with real keyed channels (interpolation, no maps, form-defaults context, other params untouched), per-instance overrides (every 4th instance set to 10, the others untouched), bool / int / enum / color through the resolver, instance variables with context defaults and enum clamping.
- Not wired into playback yet (as with I0): the Shake and other consumers still call `ModifierKeyframeResolver` directly. Consumers switch to `ModifierParamResolver` as they get a per-instance `ModifierOverrides` (Variables in V1, the walk in T0); no behaviour changes without overrides.

### I2 implementation notes ✅

- `UIModifierInspectorFrame` (client, `modifiers/ui/panel`) wraps a modifier inspector: a column with the inspector (or the catalog) and, **after** it, a row with the "?" icon aligned to the right. Because the icon has its own row at the bottom of the content, it never covers a selectable control, and it works the same in the folded (factory + inspector) and unfolded (parent chrome) cases.
- Mounted at both places that build a modifier inspector: the Modifiers timeline (`createModifierInspectorForInstance`, so every parent-keyframe UI) and the form editor stack panel. The panel itself is untouched (`boundTimelineInspector` still points to it).
- `UIModifierVariablesCatalog`: read-only list from `ExposedVariableRegistry#variablesOf(type)`; per variable: formula name (`var.<id>`), display name, kind (context read-only / instance writable by rules), value type, default (instance variables; enum shown by option id, colors as hex), description. A type with none shows an empty-state line. The icon toggles inspector and catalog; its tooltip switches to "Back to the modifier settings".
- Strings en / es: catalog labels and the eight generator context variables (`bbs.ui.forms.editors.modifiers.var.*`: index, count, t, copy time, outer index / count / t, depth). Other languages fall back to `en_us`.
- Compile-verified only; the layout (column inside the scroll panel, icon row, resize after the swap) needs a look in game. No type exposes variables yet (Shake has none), so for now the catalog shows the empty state until Trail registers its own.

### V0 implementation notes ✅

- **Type `bbs:variables`** (`modifiers/types/variables`, registered in `BBSMod` and with a client descriptor, picker accent and `Icons.CODE`): `VariablesModifierType` (pipeline category EXTRA, UI category TIMING, FORM scope only, no component mask, only `enabled` animates, no static dope tracks) and `VariablesModifier` (`name`, default "Variables", plus `variables`). It adds nothing to the evaluation by itself (V1 adds the rules); it shows in the Add menu of films, states and the form editor.
- **Declared variables:** `DeclaredVariable` (`uid` stable identity, `name`, `type` float / int / bool, `value` default, `published`) in `DeclaredVariables` (a `ValueList` like the replay bindings: add with uid-clash regeneration, remove, find by uid / name). All types share one float channel; `toFormulaValue` turns the raw value into what a formula sees (int rounded, bool at 0.5). Ownership follows the parameters: the declaration and default live in the modifier (form asset or film / state), the keys live in the replay / state by uid, so a form-owned variable is keyed from a film without being duplicated.
- **Dynamic tracks:** channel `instances/<id>/<bank>/var/<uid>` (`ModifierKeyframePaths#variablePath`, `variableParam`, `isVariablePath`, `extractVariableUid`; `var` is now a reserved first segment, so it cannot be a per-target param). New `isFloatCompanionPath / isFloatCompanionParam` (per-target tracks + variable tracks) replace the former `isPerTargetPath / isPerTargetParam` at the editing sites (sink, cache expander, companion move / remove, timeline view): variable tracks are plain float companion channels edited with the value factory and not coupled to the column. `ModifierKeyframeSheetBuilder` adds one track per variable titled with its name; the sync fingerprint includes `uid:name` so structure and renames rebuild the sheets.
- **Names (`VariableNames.check`):** `OK`, `EMPTY`, `INVALID` (identifier: letters, digits, underscore, not starting with a digit), `RESERVED` (built-ins such as `index`, `count`, `random`, `depth` and the first segment of dotted ones: `outer`, `copy`), `DUPLICATE_LOCAL`, `DUPLICATE_PUBLISHED` (only when the variable is published). The name field turns red with the reason as tooltip; the modifier name is validated the same way (identifier, unique among Variables modifiers of the host). `VariablesModifier#formulaNames` gives `var.<name>` and, when published, `var.<Modifier>.<name>`.
- **Panel (`UIVariablesModifierPanel`):** name, one block per variable (name, type cycle button, publish toggle, value trackpad, remove) and "Add variable"; structural edits mark the undo unmergeable; with the timeline sink the value writes a key at the playhead, otherwise it sets the default; removing a variable also removes its channel when the maps are available. `UIModifierPanel` gained `usesTargetChrome()` (false here: no envelope, scope, mask or limb rows) and `setHostModifiers(...)`, wired in the timeline and the form editor stack panel, for the published-name check.
- Strings en / es (panel, name errors, type display name `bbs:variables`).
- Isolated run (`Check21`): save / load round trip through the registry (uid, type, value, published, name), uid clash, type conversions and cycle, formula names, every name rule, paths and the companion predicates. The panel and the timeline sheets are compile-verified only: check in game that rows rebuild after add / remove, the red name and tooltips, the keyed value, and that the fold / unfold shows one track per variable.
- Not in V0 (V1+): rules, reading the variables from formulas (`ModifierMathBuilder` declaration from the host), overrides applied to other modifiers. Qualified-name clashes between modifiers are covered by the modifier-name check.

### V1 implementation notes ✅

- **Rule model** (`modifiers/types/variables`): `VariableRule` (rule id, `enabled`, `mode`, target = `target_modifier` instance id + `target_param`, `op`, `stop`, and the fields of every mode, which keep their values when the mode changes) in `VariableRules` (ordered `ValueList`: add, remove, move). `RuleMode`: `EVERY_N` (index >= offset and (index - offset) mod n == 0), `EVEN_ODD`, `RANGE` (inclusive), `CURVE` (any interpolation of `Interpolations.MAP`, from value to value over `var.t`, always matches), `PATTERN` (comma separated numbers, `index mod size`), `RANDOM` (min..max, deterministic from seed, index and tick), `EXPRESSION` (a condition formula and a value formula). Operations are the `OverrideOp` of I1.
- **Evaluation** (`ModifierRuleEvaluator.evaluate(ordered, instance, keyContext, maps, tick)` → `ModifierOverrides` or `null`): driver model, the Variables modifiers act on any modifier of `ordered` whatever their position (their order only orders them against each other); a disabled Variables modifier (keyed `enabled` included), a disabled rule, a rule without target or with a target that is not in the host are skipped; rules run top to bottom and accumulate; a matching rule with **Stop here if it matches** stops its target (`ModifierOverrides.stop`). `RuleRuntime` (per Variables modifier, never saved) caches the formula builder with the visible names (its own variables, the published ones of the other Variables modifiers bare and as `var.<Modifier>.<name>`), compiled formulas and parsed patterns; it is rebuilt when the visible names change. Declared variable values are read with their keys at the tick (`var.<name>` follows its track). An invalid expression never matches (no half-applied rules).
- **Targets** (`ModifierRuleTargets`): the animatable numeric / boolean parameters of the host's modifiers (`enabled`, `envelope`, `amount`, ...) and the writable instance variables of their types; Variables modifiers themselves are not targets. Enums, sets and resources wait for V3.
- **Runtime hand-off:** `ModifierRuleHost.prepare(maps, keyContext, tick, ordered)` evaluates the rules for the root instance and leaves the result on the host's `ModifierKeyframeMaps` (`getEvaluationOverrides`, per-host scratch, never saved, cleared when there are no rules). It is called at the evaluation entry points (`ModifierPosePlayback#applyOrdered`, `ModifierReplayOverlay#applyPropertyOverlays` and `resolveNumericTrackDelta`, the Clip overlay), and Shake's resolution (`enabled`, `envelope`, `amount`, `speed`, `phase` in `ModifierChannelOverlay` and `ModifierPosePlayback`) goes through `ModifierParamResolver#resolveFloatHost / resolveBooleanHost`. The Form / Limb amount is already a keyed amount x scope product, so an override on `amount` rescales it by effective / raw (or uses the scope weight when the raw amount is 0). Without Variables rules nothing changes. The scratch is replaced by explicit per-instance contexts when generators arrive (T0).
- **UI** (`UIVariableRuleBlock`, inside `UIVariablesModifierPanel`): per rule a mode button (cycles the modes, each with its own fields), operation button, up / down / remove, target picker (list of "modifier > parameter"), "Stop here if it matches", "Active"; formula and pattern fields turn red with a tooltip while invalid. Strings en / es.
- Isolated run (`Check22`): every mode with its match / no match cases, curve with two interpolations, pattern wrap, deterministic random, expression with condition, built-ins and a declared variable (also keyed), invalid expressions, accumulation, stop (also after moving a rule), disabled rule / missing target / disabled modifier, position independence, published bare and qualified names (and an unpublished one staying invisible), the Shake runtime reading `amount` 2 + 3 = 5 through the overrides, `prepare` clearing, target listing and the rule save / load round trip.
- Limits: without keyframe maps (the form editor preview) the rules do not apply; modifiers inside nested body-part forms are not rule targets yet; only the root instance exists until T0 (`var.index` is 0 in playback). UI not verified in game: rule blocks after mode changes, the target picker, red fields, up / down.

### V2 implementation notes ✅

- The rule list UI and the red fields were delivered with V1 (blocks, mode button, picker, red formula / pattern fields with tooltip, up / down / remove); V2 adds the **live values viewer** and its domain support.
- `ModifierRuleEvaluator.trace(modifier, ordered, instance, keyContext, maps, tick)` runs the same walk as `evaluate` and records, per rule of the traced modifier, a `RuleTrace(rule, status, value)` with `Status` = `MATCH` (with the value it writes), `NO_MATCH`, `STOPPED` (an earlier rule with "stop" ended the target), `NO_TARGET`, `INACTIVE` (rule off, modifier off or not part of the host); plus the visible variables by bare name (`RuleRuntime#values`). `evaluate` and `trace` share one core, so the viewer can never disagree with playback.
- `UIVariablesLiveView` (under the rules in the Variables panel): the instance line (`var.index`, `var.count`, `var.t`, `var.tick`; the root instance until generators exist), one line per declared variable and one per rule with its status. Recomputed once per frame while on screen; rebuilt when variables or rules are added or removed. `ModifierAnimatableSink` gained `getTick()` and `getKeyContext()` (timeline sink implements them; form editor defaults to tick 0 and form defaults, so it shows defaults and no keyed values).
- Strings en / es (title, context line, five rule statuses).
- Isolated run (`Check23`): every status (match with value, stopped by "stop", no match, inactive rule, missing target, disabled modifier, modifier outside the host), declared variable value, and that `trace` and `evaluate` agree.
- Left as is: the field error tooltip is a generic "Invalid expression" (the engine's messages are English developer text, and `ModifierFormula.Error` ranges are available for a future highlight of the offending span). Viewer layout and per-frame cost need a look in game.

### T0 implementation notes ✅

- New package `mchorse.bbs_mod.modifiers.trail` (domain, no Minecraft, no render):
  - **History:** `TrailHistory<S>` keeps one final state per tick for a *contiguous* range (ring buffer bounded by the window; recording the next tick extends it, the same tick replaces it, a jump or rewind restarts it, because the ticks in between would be missing); `sample(time, blend)` interpolates between the two neighbouring ticks with the adapter's `IStateBlend`. The domain never looks inside a state (T1 defines it: transform, pose, form properties).
  - **Sampler:** `TrailSampler` decides where a copy's state comes from, in order: time before the form existed → `HIDDEN`; history covers it → `HISTORY` (real IK / physics); else the host's re-evaluation → `RE_EVALUATED` (deterministic, no simulated state); a form without re-evaluation (live entities) hides the copy.
  - **Pre-roll:** `TrailPreRoll.firstTick / run` steps the film through `[start - window, start)` in order, never before the form existed, recording each state, so the first exported frame has its past. The hook into the recorder (`Films#startRecording`) is an adapter task (T1).
  - **Planner:** `TrailPlanner.plan(settings, host, tick[, parentContext])` returns one `TrailInstance` per instance (0 = original): time shown, frozen or not, visibility, final opacity, shadow, anchor, offsets, scale and the `InstanceContext` the modifiers after the Trail see. *Follow:* copy `k` shows `tick - k * delay`, opacity along the curve over `k / copies` (linear default, minimum, reverse). *Freeze* (the host's keyed switch read at the instant the copy would represent when following): copy `k` is the snapshot `(floor(tick / X) - (k - 1)) * X`, kept where it was taken, opacity along the curve over its age `(tick - snapshot) / (copies * X)`, so it fades continuously and the oldest drops out. Because the switch is read per copy at its own instant, copies that existed before a change keep their mode and new ones use the new one; nothing is stored, so scrubbing gives the same result. A copy before `host.firstTick()` is hidden and fades in over `fadeIn` ticks once it has a past (D15 option A). The Variables rules run per copy on the base context (`host.overrides`), then the instance variables are resolved (`ModifierParamResolver`): `opacity`, `delay` (also moves the time shown), `shadow`, `anchor` (enum, clamped), `offset_x/y/z`, `scale_x/y/z`.
  - **Data model:** `TrailModifier` (a `Modifier` and `IInstanceGenerator`): `copies`, `delay`, `min_opacity`, `interpolation`, `reverse_opacity`, `freeze`, `freeze_interval`, `anchor`, `shadows`, `fade_in`, `propagate`, `later_use_copy_time`; `settings(keyContext, maps, tick)` resolves the keyed ones through the host overrides; `host(...)` builds the planner host (keyed freeze, rule overrides). `TrailVariables` lists the exposed variables (the generator context plus the instance variables above), `TrailAnchor` the anchor options (world, follow position, follow all), `TrailSettings` the resolved parameters (`window()` gives the history window).
- **Decisions taken inside T0:** (1) `freeze` is an animatable boolean (hold keys); it is the two-option enum of D16 and needs no enum channel type. `anchor` is a stored enum (index) that rules can override per copy, not keyed. `copies` is stored (integer channels are not float keys) and can be overridden by rules. (2) The planner, not `IInstanceGenerator`, is tick-aware; the generator interface only gives follow-mode contexts without keys or rules, for walks that need contexts. (3) `TrailModifierType` exists but is **not registered** until T2 (panel, strings, timeline layout); the exposed-variable strings (`...var.trail.*`) also arrive then.
- Isolated run (`Check24`, 100+ checks): history (contiguity, same tick, jump, rewind, window, growth, interpolation), sampler (history preferred, re-evaluation, hidden before the start, live form without re-evaluation, empty re-evaluation), pre-roll (window, clamps, order, first frame has its past), planner follow (delays, curve, reverse, `quad_in`, zero and negative copies, fade-in and hidden at the start, tick 0), freeze (snapshots, continuous fade by age, grid shift, interval 0), keyed freeze (copies keep the mode of the instant they represent), rules per copy (every 4th at full opacity, shrinking Y, shadow on even copies, offset along `t`, delay doubled, anchor clamped, original untouched), determinism, nested contexts, the generator contract with `InstanceWalk`, save / load.
- Not done here (T1 / T2): recording the per-tick state during playback and the history hook for live forms and the recorder, the render of copies, the panel and registration. Open for T1 to verify: that IK / physics results are part of the state the adapter snapshots.

## 6. Rule for new modifiers (also in how-to-modifier.md)

From now on, when a modifier is designed, its authoring contract must list its **exposed variables** (read-only context and writable instance values) with name, type, default and a one-line description. They are registered with the type, shown in the **"?" catalog**, and are what users will see when they write rules. A variable that was forgotten can be added later through the registry without changing the core.

## 7. Edge cases

- **Rule targets a modifier that was removed:** the rule shows as orphan (red) and does nothing; it can be re-targeted.
- **A rule reads a context variable of a generator that is after its target:** invalid; the field turns red with the reason.
- **Same variable name in form- and film-owned Variables:** published names must be unique across the host's stack; the second name turns red.
- **Duplicated replays and forms:** variables and rules are ids inside the modifier, so copies stay valid.
- **Instance count 0 or 1:** a Trail with no copies is the plain form.
- **Generators in a nested body-part form:** copies are those of that body part's subtree.
- **Live entity change of form:** the history is per form instance and restarts; copies reappear progressively (D15).
- **Disabled modifier:** its rules and generator do nothing.

## 8. Open questions

None at sign-off. Decisions recorded: names `var.*`, parser first, nested generators in v1, sets and resources as a phase, global means "published in the stack", no per-modifier cap.

## 9. Unverified assumptions

- ~~The current film export advances the film sequentially, so a pre-roll plus continuous buffer is possible (T0 verifies it).~~ **Verified in T0 (reading the code):** the video recorder does not render offline: it records the live game while `RenderTickCounterMixin` replaces the tick counter with a fixed step (`20 / fps` ticks per frame, `serverTicks += i`), so the film plays through the ticks in order with the partial tick in `tickDelta`. The history is therefore filled exactly as in normal playback and interpolated with the partial tick. Recording can start at any tick (`Films#startRecording(film, replayId, tick)`), so the first frames of such a recording lack a past: the pre-roll (`TrailPreRoll`) has to run before the first frame, or the copies use the re-evaluation fallback.
- The existing `mchorse.bbs_mod.math` engine can host capability profiles and report error positions without a rewrite (F0 verifies it).
- Per-bone copies can be drawn by hiding other bones in the model renderers (T1 verifies which form types support it; others offer only Form scope).
- IK / physics results can be captured in the per-tick state snapshot (T0 verifies what the final evaluated state contains).
