# Modifiers — Core skeleton blueprint (3.0)

> **Status:** Pre-implementation package and class map. Names follow 2.2-shaped roles where
> helpful; 3.0 may rename types if the repo already chose a different root package — keep
> **layer boundaries**, not necessarily these exact strings.
>
> **Product spec:** [bbs-3.0-modifiers-and-variables.md](bbs-3.0-modifiers-and-variables.md)  
> **Authoring:** [how-to-modifier.md](how-to-modifier.md)  
> **Structure rules:** [code-organization.md](code-organization.md)

This document closes the last structural questions before implementing the **modifiers v1
core**: domain model, persistence hooks, evaluation entry point, registry, and minimal
client UI (form stack editor + film timeline shell). Variables timeline and full animation-
state UI are **out of scope** for the first skeleton PR unless noted.

---

## 1. Goals of the core skeleton

| In scope (MVP skeleton) | Out of scope (follow-up PRs) |
|---|---|
| `ModifierStack` on `Form`, stable **instance ids** | Full animation-state Modifiers tab |
| `ModifierKeyframeMaps` on `Replay` (film path) | Every modifier type in catalog |
| `ModifierKeyframeContext` resolver (film = replay only) | Variables timeline integration |
| `ModifierRegistry` + one reference type (**Shake**) | Outline / Array / RENDER passes |
| `evaluate()` pipeline (DATA only) | Export-specific modifier baking |
| Form editor: add/remove/reorder + defaults | Limb multi-check sticky, drop blacklist (**4d**); Limb↔BP subtree nav (**4g**) |
| Film: mirrored tracks + key on replay; **Add modifier** from timeline mutates form stack | Drag + compact/expanded (**4e**); component mask (**4f**); addon docs beyond stubs |

---

## 2. Module split (Domain vs adapter)

```text
src/main/java/mchorse/bbs_mod/modifiers/     ← shared / server-safe domain
src/client/java/mchorse/bbs_mod/modifiers/   ← UI, MC form inspection, GL renderers
```

**Domain (no `net.minecraft.*`, no UI, no Iris/GL)**

* Serializable `Value` graphs (`Modifier`, `ModifierStack`, maps).
* `IModifierType`, compatibility, `ModifierEvaluator` / `ModifierContext`.
* Keyframe **resolution** math (given channels + tick + context), not widget code.

**Client adapter**

* `FormCapabilitiesBuilder` (reads `ModelForm`, `.bbs.json` bones, body parts).
* Timeline widgets, picker menus, descriptor panels.
* `IModifierRenderer` implementations and hooks into the form render orchestrator.

---

## 3. Package layout (by role)

Aligned with [code-organization.md §2.5](code-organization.md):

```text
mchorse.bbs_mod.modifiers
├── model/              # Value data: stack, instances, target filter, enums
├── registry/           # IModifierType, ModifierRegistry, compatibility DTOs
├── runtime/            # Evaluation: context, resolver, evaluator, result DTOs
├── keyframes/          # ModifierKeyframeMaps, channel path conventions
└── types/              # Concrete modifier ValueGroups (shake, …)

mchorse.bbs_mod.modifiers.types.shake
    ShakeModifier, ShakeModifierType

src/client/.../modifiers
├── registry/           # IModifierClientDescriptor, client registries
├── adapter/            # FormCapabilitiesBuilder, ModifierCompatibilityUi
├── ui/
│   ├── stack/          # Form editor Modifiers subsection
│   ├── timeline/       # Film modifiers timeline orchestrator + track list
│   └── picker/         # Add-modifier menu (camera-style categories)
├── types/shake/        # UIShakeModifierPanel, ShakeModifierClientDescriptor
└── render/             # IModifierRenderer, RenderModifierState (future Outline)
```

**Integration hosts (existing 3.0 packages — touch points only)**

| Host | Addition |
|---|---|
| `forms…Form` | `public final ModifierStack modifiers = new ModifierStack("modifiers");` |
| `film.replays.Replay` | `public final ModifierKeyframeMaps modifierKeyframes = new ModifierKeyframeMaps("modifier_keyframes");` |
| `forms.states.AnimationState` | `public final ModifierKeyframeMaps modifierKeyframes = new ModifierKeyframeMaps("modifier_keyframes");` |
| Film orchestrator / replay editor | Mount `UIModifiersTimelinePanel` collaborator |
| Form editor | Mount `UIModifierStackPanel` |

---

## 4. Identity: stack slots and keyframe binding

Each modifier **instance** on a form stack needs a stable id so replay/state maps and
UI tracks stay aligned when the user reorders the stack.

```java
public abstract class Modifier extends ValueGroup
{
    /** Stable UUID string; never changes when stack order changes. */
    public final ValueString instanceId;

    public final ModifierTargetFilter targetFilter;
    public final ValueBoolean enabled;
    public final ValueFloat envelope;

    public abstract String getTypeId();

    public abstract void evaluate(ModifierContext ctx);
}
```

```java
public class ModifierStack extends ValueList<Modifier>
{
    public void evaluateAll(ModifierContext ctx) { /* top → bottom, enabled only */ }
}
```

**Track binding key:** `modifierInstanceId` (not stack index). UI sorts tracks by
current stack index but reads/writes channels under the instance id.

---

## 5. Keyframe storage (replay + future state)

Reuse the **same channel machinery** as `FormProperties` in 2.2 (see
`film.replays.FormProperties`: `Map<String, KeyframeChannel>` keyed by property paths).

```java
/**
 * Sparse overlay: only parameters the user keyed in this context.
 * Paths: "instances/{instanceId}/{paramId}" e.g. instances/8f3…/amount
 */
public class ModifierKeyframeMaps extends ValueGroup
{
    private final Map<String, KeyframeChannel<?>> channels;

    public KeyframeChannel<?> getOrCreateChannel(String path, IKeyframeFactory<?> factory);

    public void shift(float tick); /* same semantics as FormProperties.shift */
}
```

| Owner | Field | Context at resolve |
|---|---|---|
| `Form.modifiers` | Static defaults on each `Modifier` | Always |
| `Replay.modifierKeyframes` | Sparse channels | `FILM_REPLAY` |
| `AnimationState.modifierKeyframes` | Sparse channels | `ANIMATION_STATE` |

**Resolver (domain)**

```java
public final class ModifierKeyframeResolver
{
    public static float resolveFloat(
        float formDefault,
        ModifierKeyframeMaps maps,
        String channelPath,
        float tick,
        ModifierKeyframeContext context
    );
    /* boolean: hold semantics; int/float: interpolation from factory */
}
```

When `context == FILM_REPLAY` and maps have no keys for a path → return `formDefault`.
When `context == ANIMATION_STATE` → read state maps (skeleton may leave unwired).

---

## 6. Evaluation pipeline (single entry)

```java
public final class ModifierEvaluationRequest
{
    public final Form form;
    public final ModifierKeyframeContext keyframeContext;
    public final float keyframeTick;       /* film tick or state local time */
    public final ModifierKeyframeMaps keyframeMaps; /* replay or state */
    public final IVariableScope variables; /* nullable off-film */
    public final float basePoseTick;       /* existing replay/form evaluate input */
}

public final class ModifierEvaluator
{
    public ModifierEvaluationResult evaluate(ModifierEvaluationRequest request);
}
```

**`ModifierContext` (per stack pass, reused each modifier)**

* `filmTick` / `localTime`, `variables`, `baseValues[]`, `deltaBuffer[]`
  (numeric Math-style channels; still typically additive)
* Running Form/Limb transform/pose is updated by transform DATA via sequential
  compose (see [modifiers-sequential-composition-blueprint.md](modifiers-sequential-composition-blueprint.md));
  not every type only writes `deltaBuffer`
* `RenderModifierState renderState` (empty stub in skeleton)
* Optional: `instanceIndex` for future Array (unused in skeleton)

**Call site (conceptual)**

1. Existing replay/form property evaluation produces base transforms.
2. Build `ModifierEvaluationRequest` with `FILM_REPLAY` + `replay.modifierKeyframes`.
3. Evaluator walks `form.modifiers` then context stack, top → bottom; each
   `evaluate(ctx)` (transform types compose onto running state).
4. Adapter consumes the running transform/pose plus any resolved numeric
   context for morph/render input.

Skeleton may **log-only** or apply Shake to a single test float until form hook exists.

---

## 7. Registry and events

**Common**

```java
public interface IModifierType { /* see architecture doc */ }

public final class ModifierRegistry
{
    public static void register(IModifierType type);
    public static IModifierType get(String id);
    public static Collection<IModifierType> all();
}
```

```java
/** Server/common initializer */
public class RegisterModifierTypesEvent extends Event
{
    public void register(IModifierType type);
}
```

**Client**

```java
public interface IModifierClientDescriptor { /* icon, color, panel, tooltips */ }

public final class ModifierClientRegistry { /* … */ }
public final class ModifierRendererRegistry { /* RENDER types; empty in skeleton */ }
```

```java
public class RegisterModifierClientEvent extends Event
{
    public void registerDescriptor(IModifierClientDescriptor d);
    public void registerRenderer(String typeId, IModifierRenderer r);
}
```

**Bootstrap registration (example)**

* `BBSMod` / common init: `ShakeModifierType`.
* `BBSModClient`: descriptor + panel; no renderer for Shake.

---

## 8. Compatibility (domain + client builder)

```java
public final class FormCapabilities { /* formTypeId, hasBoneRig, hasBodyParts, limbsWithGeometry */ }

public enum ModifierCompatibilityReason { OK, INCOMPATIBLE_FORM_TYPE, NO_VIABLE_SCOPE, … }

public final class ModifierCompatibility
{
    public final ModifierCompatibilityReason reason;
    public final String detailId; /* optional limb/type id for tooltips */
}
```

* **Domain:** `IModifierType.evaluateCompatibility(FormCapabilities)` — pure rules.
* **Client:** `FormCapabilitiesBuilder.build(Form root)` — sets `limbsWithGeometry` per
  `.bbs.json` visible cubes; future BOBJ per-bone rules stay in builder only.

`UIModifierPickerMenu` calls compatibility once per type before rendering rows.

---

## 9. Client UI collaborators (orchestrator pattern)

Do not grow `UIFilmPanel` inline — add collaborators:

| Class | Role |
|---|---|
| `UIModifiersTimelinePanel` | Orchestrator: track list + keyframe lane + transport tick source |
| `ModifierTrackListModel` | Mirrors `form.modifiers` order; hover drag + compact icon |
| `ModifierTrackContextMenu` | Move up/down, remove instance (delegates to form stack) |
| `UIModifierStackPanel` | Form editor subsection: list, add picker, defaults, reorder |
| `UIModifierPickerMenu` | Category groups + `ColorfulContextAction`-style rows |
| `UIModifierPanel` | Abstract editor; `UIShakeModifierPanel` first |

**Film timeline data flow**

```text
Selected replay → replay.form.get() → ModifierTrackListModel.refresh()
User keys parameter → write Replay.modifierKeyframes channel path
Scrub → ModifierEvaluator(FILM_REPLAY, filmTick, replay.modifierKeyframes)
```

**Add modifier** from **either**:

* `UIModifierStackPanel` (form editor), or
* Modifiers timeline context menu → **Add modifier** → category picker
  (same shared picker as form; UX analogous to curve-clip / camera “add track”).

Both paths append an instance to the form's `ModifierStack` (new `instanceId`),
then the film/state timeline mirrors an empty track. The timeline does **not**
own a parallel stack — it mutates the form stack and optionally keys channels on
the replay / animation state immediately after.

---

## 10. Serialization & migration

| Blob | Location | When written |
|---|---|---|
| `modifiers` (stack + defaults) | Form asset / `ValueForm` | User adds modifier on **form panel or** film/state Modifiers timeline |
| `modifier_keyframes` | `Replay` | First key set on film modifiers timeline |

* Missing sections → empty stack / empty maps (2.2 compatibility rule).
* Do not duplicate defaults into `modifier_keyframes`.
* `instanceId` must survive save/load and copy-form-to-replay.

---

## 11. Feature gate & phased PR plan

**Gate:** `BBSFeatures.MODIFIERS` (or settings flag) — timeline panel hidden until enabled.

| PR | Deliverable |
|---|---|
| **M1 — Domain** | `model`, `registry`, `runtime`, `ShakeModifier`, `ModifierEvaluator` unit-testable without MC |
| **M2 — Form** | `Form.modifiers`, `UIModifierStackPanel`, register Shake, add/remove/reorder |
| **M3 — Replay maps** | `ModifierKeyframeMaps`, wire `Replay`, resolver float/boolean hold |
| **M4 — Film UI** | `UIModifiersTimelinePanel`, mirrored tracks, keyframe write/read, **Add modifier** context menu → form stack |
| **M5 — Playback** | Hook evaluator into replay morph evaluate (film path only) |
| **M6 — State** | `AnimationState.modifierKeyframes`, dual Base/Modifiers in state editor |
| **M6b — UX catch-up** | Plan phases **4d–4g**: sticky multi-check (no blacklist), timeline drag/compact, component mask, Limb hybrid BP nav + orphans — see product doc scopes section |

M1–M5 = **core skeleton** referenced in the architecture doc.

---

## 12. Open items (non-blocking for M1)

These can be decided during M2–M4 without rewriting domain:

* Exact `UIKeys` prefix (`bbs.ui.modifiers.*`).
* Whether `ModifierKeyframeMaps` subclasses `FormProperties` vs parallel class (prefer
  **composition** over inheritance if `FormProperties` is too form-property-specific).
* Undo bucket ids for modifier timeline (`undoId` strings).
* Dock panel id for layout presets (`modifiersTimeline` in film layout JSON).

---

## 13. Verification checklist (skeleton done)

- [ ] `ShakeModifier.evaluate` has zero Minecraft imports; passes domain review.
- [ ] Reorder stack → track order changes; `instanceId` unchanged; keys still bind.
- [ ] Empty replay channels → playback uses form defaults only.
- [ ] Film scrub uses `FILM_REPLAY` only (no state maps).
- [ ] Incompatible type shown disabled in picker with red tooltip on hover.
- [ ] LIMB_WITH_GEOMETRY: checkable empty bone + red tooltip; no effect at runtime on that id.
- [ ] `runClient`: add Shake on form, mirror track on replay, key `amount`, see evaluate change.

---

## 14. Form parity (invariant)

A modifier does the same on every form type. The logic lives in the shared layer (the playback frame, the plans and tables, `StepLiveHold` / `StepFilmHold`, the Trail copy frames) and each renderer calls it; a renderer does not carry a version of its own. The differences that remain are **limitations of the system** (a shader pack that does not run an own program, a clock that cannot be stepped) and are listed, with the reason, in the table of limits of the blueprint of each modifier. The checklist every modifier and every new form renderer has to answer is in [how-to-modifier.md](how-to-modifier.md) ("Form parity rule").

---

## Related

* [bbs-3.0-modifiers-and-variables.md](bbs-3.0-modifiers-and-variables.md) — behavior and UX
* [how-to-modifier.md](how-to-modifier.md) — per-type authoring
* [film-replays-alignment-plan.md](film-replays-alignment-plan.md) — where replay editor collaborators live
* 2.2 reference: `FormProperties`, `Replay`, `UIAnimationStateEditor` (behavior only)
