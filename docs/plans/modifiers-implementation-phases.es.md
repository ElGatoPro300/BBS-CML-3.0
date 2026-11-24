# Modifiers y Variables — Fases de implementación

> **Copia en español** del plan vivo. La versión de trabajo para PRs/agentes en inglés:
> [`modifiers-implementation-phases.md`](modifiers-implementation-phases.md)  
> (mantén ambas alineadas al cambiar subtareas o potencias).
>
> Plan para aterrizar el bloque **J** (prerrequisito del bloque **B**, color masks como modifiers) con **máximo uso de Auto / mínimo API premium**, aceptando más PRs y más tiempo de calendario.
>
> **Producto / comportamiento:** [`docs/architecture/bbs-3.0-modifiers-and-variables.md`](../architecture/bbs-3.0-modifiers-and-variables.md)  
> **Mapa de paquetes / clases (M1–M6):** [`docs/architecture/modifiers-core-blueprint.md`](../architecture/modifiers-core-blueprint.md)  
> **Checklist de autoría:** [`docs/architecture/how-to-modifier.md`](../architecture/how-to-modifier.md)  
> **Roadmap de port:** [`cml2-to-cml3-port-roadmap.md`](cml2-to-cml3-port-roadmap.md) (bloque **J**, fase **P1**)

**Regla:** no reabrir ownership, scopes, orden del stack ni los dos puntos de entrada para añadir (form **y** timeline). Eso ya está **decidido**. Los puntos abiertos se dejan hasta la fase que los necesite.

---

## 0. Política de coste / potencia (Auto primero)

### 0.1 Niveles de potencia

| Potencia | Uso en Cursor | Cuándo |
|----------|---------------|--------|
| **Auto** (normal / Composer) | **Por defecto** en la mayoría de subtareas | Cableado, stubs, UIKeys, feature gates, UI espejo, copiar patrones, organize imports, checklists DoD, follow-ups pequeños |
| **Media** | De vez en cuando | UI no trivial pero con patrón existente; pegamento fino en 3–5 archivos; primer pase tras un fallo de Auto |
| **Fuerte** | **Pocas** rebanadas core | API Domain nueva, contratos Value/persistencia, bucle evaluate, resolver de keyframes, esqueleto del primer tipo DATA |
| **Muy fuerte** | **Raro** | Primer camino RENDER/Iris; perfil de parser si Media/Fuerte se atascan; solo tras fallar niveles inferiores o si la tabla lo marca |

**Mezcla objetivo (ideal):** ~60–70% Auto · ~15–25% Media · ~10–15% Fuerte · ≤5% Muy fuerte.

### 0.2 Escalera de escalado (no saltar peldaños)

```text
Auto (intento 1) → Auto (intento 2, brief más cerrado) → Media (corto) → Fuerte (corto) → Muy fuerte (último recurso)
```

- Tras **2 fallos de Auto** en la misma subtarea → **Media**, no Fuerte.
- Tras **1 fallo de Media** (o Media claramente insuficiente) → **Fuerte**.
- **Muy fuerte** solo si: (a) la tabla lo marca, o (b) Fuerte falló dos veces en el mismo corte core.
- Nunca “quedarse en Auto una semana” reescribiendo la misma API.

### 0.3 Higiene de chats (obligatoria)

1. **Una subtarea = un PR / un claim** (`port(J): 3d-mirror-tracks`).
2. **Contexto mínimo:** la fila de esta subtarea + 1 § del blueprint + ≤5 archivos. Nunca pegar el doc de arquitectura de ~1400 líneas entero.
3. **Sin rediseño** en chats de implementación; una pregunta aclaratoria y parar si hay bloqueo.
4. Preferir **muchos PRs Auto pequeños** a un PR Fuerte enorme (excepto Domain **1a**).
5. Cada chat en frío; al mergear, actualizar tabla de estado + iconos del roadmap.
6. El bloque **B** (paint/glow/grade) se queda **fuera** hasta que el esqueleto de film (hasta **3h**) sea usable.

### 0.4 Por qué más Auto está bien

Se cambia **tiempo de calendario** (más PRs, más merges) por **menos API premium**. La calidad se mantiene si Fuerte/Muy fuerte solo **asientan contratos** que Auto rellena después.

### 0.5 Modo CLI eco (prep → execute) en filas Media★ / Fuerte★ / Muy fuerte★

Cuando el chat usa **modo CLI** y la subtarea es **Media / Fuerte / Muy fuerte**, se puede activar además **modo CLI eco** (`modo CLI eco`, `CLI + eco`, etc.):

1. **Prep (Auto + `agy` Gemini barato):** despejar camino — receta de `agy`, hechos del repo, context pack, borrador del prompt premium. No rehacer todo el diseño Fuerte.
2. **Execute (Media / Fuerte / Muy fuerte):** decidir e implementar con **mínimas** llamadas a la API premium de Cursor.

Detalle canónico: [`docs/architecture/subagent-agy.md`](../architecture/subagent-agy.md) §5.1–§5.2. **No** añade filas nuevas a la tabla de fases; es protocolo de ejecución.

Al **nombrar la siguiente** subtarea Media/Fuerte/Muy fuerte, el agente debe **sugerir brevemente** activar CLI eco (sin auto-arrancar sin frase de activación del usuario).

---

## 1. Modelo mental (cómo se usan los modifiers)

Los modifiers son una **pila no destructiva** en el **form** (slots + valores estáticos por defecto). La animación en film de esos parámetros vive en el **replay** como keyframes dispersos. Una pasada de evaluación recorre la pila de **abajo → arriba**.

**Scopes (v1):** `FORM` | `LIMB` — nunca la pose mundial del replay. **Scope `BODY_PART` eliminado**; los body parts anidados se eligen bajo **Limb** (subárbol que sustituye la vista).

**Selección:** un scope por instancia; en Limb, multi-selección con **checkboxes fijos a la izquierda** + path ids (sin whitelist/blacklist). Form + limb con params distintos → **dos** filas en el stack.

**Superficies de UI (creación dual)**

| Superficie | Qué haces |
|------------|-----------|
| Form editor → **Modifiers** | Añadir / quitar / reordenar; editar defaults — funciona offline |
| Film → **Modifiers timeline** | Espeja form + `contextModifiers` del film; **Add** → solo contexto; **key** en replay |
| Animation state | Misma lista dual; **Add** → `contextModifiers` del state; keys en el state |

**Ownership (4i):** Form Add → `Form.modifiers`. Timeline Add → solo
`Replay`/`AnimationState.contextModifiers`. Timeline muestra form luego context
con **iconos** de ownership (morph / film / pose). Eval: form-then-context.

### Ejemplo A — Shake en ambos brazos

1. Form Modifiers **o** timeline del film → **Add modifier → Shake**.
2. Scope **Limb**, marcar `left_arm` + `right_arm` (multi-select).
3. Amount/speed estáticos; sin keys → defaults del form en todas partes.
4. Amount distinto por brazo → dos filas Shake.

### Ejemplo B — Crear + animar solo desde el film

1. Timeline → Add modifier → Shake (fila en `contextModifiers` del film + track vacío).
2. Inspector: scope/limbs; scrub y key de `amount`.
3. Playback: keys `FILM_REPLAY` si hay; si no, defaults de esa instancia.
4. El panel Modifiers del form **no** muestra esta fila.

### Ejemplo C — Orden del stack

Abajo Translate (Form) y arriba Shake (head): primero translate, luego shake en ese contexto.

### Ejemplo D — Lo que no son modifiers

Movimiento del actor en el mundo → tracks del replay. Color paint/glow/grade → más adelante tipos del bloque **B** en esta misma pila.

---

## 2. Mapa de fases (subdivisión pesada en Auto)

Alineado con el blueprint **M1–M6** + Variables. Las subtareas con ★ son **cores premium**; el resto debería empezar en **Auto**.

| Fase | ID | Entrega | ≈ | Potencia **inicial** | Notas |
|------|-----|---------|---|----------------------|--------|
| **1 Domain** | **1a** ★ | Contratos `Modifier` / `Stack` / `Context` / `Registry` / `Evaluator` + bucle evaluate vacío | M1 | **Fuerte** | Una sola base; no diluir |
| | **1b** | `ShakeModifier` + `ShakeModifierType` implementando 1a | M1 | **Auto** → Media | Tras 1a estable |
| | **1c** | Pulido de paquetes, constantes, stub de feature-flag | M1 | **Auto** | |
| **2 Form** | **2a** | Campo `Form.modifiers` + serializar stack vacío | M2 | **Auto** | |
| | **2b** | Feature gate + stubs `UIKeys` | M2 | **Auto** | |
| | **2c** | `UIModifierStackPanel` solo lista + reorder | M2 | **Auto** → Media | Patrón de otras listas |
| | **2d** | Shell del picker compartido **Add modifier** (categorías) | M2 | **Media** | Patrón cámara / curve-clip |
| | **2e** | `UIShakeModifierPanel`: scope + árbol de limbs + defaults | M2 | **Media** → Fuerte | Escalar si el rig tree cuesta |
| | **2f** | Cablear picker → stack; smoke save/load | M2 | **Auto** | |
| **3 Film** | **3a** ★ | `ModifierKeyframeMaps` + resolver float/bool hold (domain) | M3 | **Fuerte** | Sin UI |
| | **3b** | Campo `Replay.modifierKeyframes` | M3 | **Auto** | |
| | **3c** | Montar shell `UIModifiersTimelinePanel` en el dock del film | M4 | **Auto** → Media | Patrón collaborator |
| | **3d** | Espejar tracks desde el stack del form (lanes vacías) | M4 | **Auto** | |
| | **3e** | Menú contextual **Add modifier** → stack del form + track nuevo | M4 | **Media** | Mismo picker que 2d |
| | **3f** | Lectura/escritura de keyframes de Shake `amount` en UI | M4 | **Auto** → Media | |
| | **3g** ★ | Hook de playback solo `FILM_REPLAY` | M5 | **Fuerte** (probar **Media** si el call site es obvio) | Chat corto |
| | **3h** | Checklist DoD in-game / fixes pequeños | M5 | **Auto** | |
| **4 States** | **4a** | Campo `AnimationState.modifierKeyframes` | M6 | **Auto** | |
| | **4b** | Reutilizar widgets de timeline en state editor (Base/Modifiers) | M6 | **Media** | |
| | **4c** | Smoke: key en state; el film ignora maps del state | M6 | **Auto** | |
| **4 UX catch-up** | **4d** | Multi-check Limb (sticky) + quitar blacklist del dominio/UI | — | **Media** | Tras 4c |
| | **4e** | Drag handle + compact/expanded en timeline (film **y** state) | — | **Media** | |
| | **4f** | Máscara de componentes (Shake: translate XYZ; Form+Limb) | — | **Media** → Fuerte | |
| | **4g** | Nav subárbol Limb↔BP; filas huérfanas “no encontrado” | — | **Media** | Paths `limb/…/bp/…` |
| | **4h** | UX híbrida timeline: keys pisan defaults del form; clear keys ≠ quitar slot | — | **Media** | Tras 4g |
| | **4i** ★ | Ownership asimétrico: espejo form + Add timeline solo-contexto | — | **Fuerte** | ✅ Landed |
| | **4j** | Transferencia ownership: promote al quitar del form + bake→form desde film | — | **Media** → Fuerte | ✅ Landed |
| | **4k** | Higiene post-4j: clear playback, inspector sin key, demote state, arm nested | — | **Media** | ✅ Landed |
| | **4l** | Composición secuencial (orden de stack estilo Blender para DATA) | — | **Media** → Fuerte | **4l-a** ✅; b/c/d pendientes |
| **5 Variables** | **5a** ★ | Modelo numérico de variables + storage film/replay | — | **Fuerte** | Preferible tras 4l |
| | **5b** | Shell UI de Variables timeline + lanes de keys | — | **Auto** → Media | |
| | **5c** ★ | Perfil de **parser** Modifier Math (`math.*`, `bbs.*`) | — | **Fuerte** (Muy fuerte si se atasca) | Tras 5a |
| | **5d** | Enlazar parser a un campo fórmula stub | — | **Auto** → Media | |
| **6 Más allá** | **6a** ★ | Tipo Outline RENDER + adapter | post | **Muy fuerte** | Acotar alcance Iris |
| | **6b** | Descriptor UI Outline + fila en picker | post | **Auto** → Media | Tras API 6a |
| | **6c** | Modifier Math DATA usando 5c | post | **Media** → Fuerte | |
| *(después)* | **B\*** | Tipos paint / glow / grade | Bloque B | **Muy fuerte** | Plan aparte |

**Esqueleto usable en film** = hasta **3h**.  
**J listo para addons / bloque B** ≈ hasta **3h** + preferible **5a**; Appearance necesita **6a**.

---

## 3. Briefs por subtarea

### 1a — Contratos Domain ★ (Fuerte)

- **Entra:** blueprint §§1–7. **Sale:** UI, Replay, MC.  
- **DoD:** compilan los paquetes; evaluate recorre el stack; cero imports Minecraft en domain.

### 1b — Tipo Shake (Auto)

- **Entra:** interfaces 1a. **Sale:** UI del form.  
- **DoD:** Shake se registra; evaluate escribe delta stub de amount/speed.

### 1c — Pulido (Auto)

- **DoD:** imports organizados; flag/constante nombrada; sin cambio de comportamiento.

### 2a — Campo Form (Auto)

- **DoD:** round-trip NBT/JSON del form con `modifiers` vacío.

### 2b — Gate + keys (Auto)

- **DoD:** el gate oculta el panel; keys de config/UI resuelven en **`en_us` + `es_es`** (idiomas que mantiene el equipo). Otros locales del repo los aportan contribuidores cuando quieran; no bloquean 2b.

### 2c — Lista del stack (Auto → Media)

- **DoD:** la lista muestra instancias; reorder actualiza el orden del stack.

### 2d — Shell del picker (Media)

- **DoD:** categorías + filas incompatibles deshabilitadas; click añade Shake.

### 2e — Panel Shake (Media → Fuerte)

- **DoD:** UI de selección Limb + defaults editables; save/load. (Multi-check sticky / sin blacklist → **4d**; subárbol BP → **4g**.)

### 2f — Cableado (Auto)

- **DoD:** end-to-end añadir Shake en form sin film.

### 3a — Key maps ★ (Fuerte)

- **DoD:** canales por `instanceId`; vacío → defaults; hold en bool.

### 3b — Wire Replay (Auto)

- **DoD:** el campo en Replay serializa.

### 3c — Shell timeline (Auto → Media)

- **DoD:** el panel monta en el layout del film con el gate activo.

### 3d — Espejo de tracks (Auto)

- **DoD:** un track por instancia del stack; reorder sincroniza.

### 3e — Add modifier en timeline (Media)

- **DoD:** menú contextual añade al **stack del form** + track vacío (estilo curve-clip).

### 3f — UI de keys (Auto → Media)

- **DoD:** set/read de keys `amount` en el map del replay desde la UI.

### 3g — Playback ★ (Media primero, si no Fuerte)

- **DoD:** `runClient` — Shake con keys afecta limbs; sin mezclar maps de state.

### 3h — Fixes (Auto)

- **DoD:** checklist del blueprint §13; solo fixes mínimos.
- **Aterrizado:** `ModifierKeyframeMaps.removeChannelsForInstance` usa el prefijo `instances/<id>/`; el remove del form editor (`UIModifierStackPanel`) y el del timeline comparten `ModifierKeyframeUiCleanup` para limpiar canales huérfanos del replay cuando el film abierto usa la misma referencia `Form`.

### 4a — Campo de maps en state (Auto)

- **DoD:** `AnimationState.modifierKeyframes` persiste vía Value I/O (mismo tipo/id que Replay).
- **Aterrizado:** campo + `add` en `AnimationState` (UI en 4b; playback en 4c).

### 4b — UI Base/Modifiers en state editor (Media)

- **DoD:** barra de iconos (estilo categorías de replay) alterna Base vs Modifiers; keys escriben `AnimationState.modifierKeyframes`; `UIModifiersTimelineView` compartido film + state.
- **Aterrizado:** extracción (`ModifierTimelineHost` / `UIModifiersTimelineView` / sheet builder); `UIAnimationStateCategoryBar` en `UIAnimationStateEditor` (cubre form + model-block vía `UIFormPalette`); cleanup también limpia maps de state; apply en viewport deferido a **4c**. Locales: `en_us` + `es_es` para keys nuevas.

### 4c — Smoke (Auto)

- **DoD:** key en state; el film ignora maps del state; apply en preview del state editor / in-world.
- **Aterrizado:** `ModifierPosePlayback` de dominio (context + maps); `FilmModifierPlayback` = solo `FILM_REPLAY` + maps del replay; preview de `UIFormEditor` + `StatePlayer.assignValues` usan `ANIMATION_STATE` + `state.modifierKeyframes`.
- **Follow-up (UX aterrizado):** tracks compactos titulados por tipo (no `· Cantidad`); al pick de un key se monta el mismo `UIModifierPanel` que el form editor.
- **Fix visual Shake:** apply sobre la *copia* de pose de render con limbs asegurados (`ModelFormRenderer`); `Form.modifierPlayback` arma film/state/defaults (el `pose.transforms` vacío en el form era un no-op silencioso).

### 4d — Multi-select Limb + quitar blacklist (Media) ✅

- **DoD:** checkboxes sticky a la izquierda; multi-select; eliminar modo blacklist/whitelist del dominio y la UI; solo `selectedIds`.
- **Spec:** `bbs-3.0-modifiers-and-variables.md` (rig mini-tree / target filter).
- **Landed:** eliminado `ModifierFilterMode`; `ModifierTargetFilter` = scope + `targets` (legacy `mode=blacklist` vacía targets; `body_part` → `LIMB`); ciclo de scope FORM↔LIMB; `UIBoneTreeList.checks()` columna sticky + toggle al clic; sin toggle whitelist en `UIModifierPanel`.

### 4e — Drag + compact/expanded (Media) ✅

- **DoD:** icono drag + compact/expanded en timeline modifiers; film **y** state; compact = un track paquete, expanded = tracks anidados por param.
- **Spec:** controles de cabecera de track en la doc de arquitectura.
- **Landed:** `IModifierType.getAnimatableParams()` (+ Shake amount/speed); builder compact vs `ModifierTrackGroup` + hijos; chrome hover (`ALL_DIRECTIONS` + `LIST`/`VERTICAL_ARROW`); drag → `moveModifier` con highlight de slot; **bancos duales** (`instances/<id>/{compact|expanded}/…`) con banco activo en maps `__active_banks` (layout = espejo UI); toggle expand **S2** seed one-shot vía `ModifierKeyframeBankSeeder`.

### 4f — Máscara de componentes (Media → Fuerte) ✅

- **DoD:** checkboxes dinámicas Form y Limb; Shake por defecto translate X/Y/Z; el playback respeta la máscara.
- **Spec:** sección Component selection (no solo Math).
- **Landed:** `Modifier.componentMask` (`ValueStringKeys`); Shake = todos los ejes del transform; UI X/Y/Z corta (opt-in `getComponentMaskOptions`); FORM → root `Form.transform`; LIMB → huesos; vacío → TX/TY/TZ; idea futura “aplicar a todos los huesos” documentada.

### 4g — Nav Limb↔body-part (Media) ✅

- **DoD:** sin scope `BODY_PART`; [+] en limbs con BP anidados sustituye el árbol + volver; selección cruzada; huérfanos en rojo “no encontrado”; paths `limb/…/bp/…`.
- **Fuera:** drill-down con historial de carpetas (alternativa futura).
- **Landed:** `ModifierLimbPaths` (`limb/…`, `limb/…/bp/…` con `part.getId()`); `matchesBodyPart` + playback BP; chrome `[+]`/`..`/huérfanos en `UIBoneTreeList`; `ModifierLimbTreeFiller` root/subárbol con merge de selección; huérfanos solo en root; locale `not_found`.

### 4h — Reajuste UX timeline híbrida (Media) ✅

Alinear film/state con ownership híbrido
([`bbs-3.0-modifiers-and-variables.md`](../architecture/bbs-3.0-modifiers-and-variables.md)).
**Sin stack paralelo.**

**DoD**

1. Params animables desde inspector film/state → key en playhead (no default del form).
2. Config no animable / stack sigue en el form.
3. Menú: **Clear keys** (maps del contexto) ≠ **Remove modifier** (slot + cleanup).
4. Playback `FILM_REPLAY` + sync de entidad en `FilmModifierPlayback`.
5. Locales nuevas.

**Landed:** `ModifierAnimatableSink` / `ModifierTimelineAnimatableSink`; Shake
`amount`/`speed` keyean en timeline; form editor sin sink; `getKeyframeContext()`;
**Clear keys** + Remove; locales `clear_keys`; sync de `FilmModifierPlayback`
conservado.

### 4i — Rediseño ownership asimétrico ★ (Fuerte) — ✅ landed

Objetivo: **Form → timeline** espeja slots del form; **Add en timeline** no crea
en el form. Modifiers solo-film/state viven en ese contexto. Keys siguen
pisando defaults (4h).

Sustituye la regla “Add en timeline crece `Form.modifiers`”. El doc de producto
debe alinearse (follow-up OK).

#### Fase 0 — Impacto

| Pregunta | Respuesta |
|----------|-----------|
| Subsistema | Domain modifiers + UI film/state + playback |
| Archivos (est.) | `Replay`, `AnimationState`, playback, `UIModifiersTimelineView`, stack panel, docs — **>5** → significativo |
| Reutilizar | `ModifierStack`, maps, sink 4h / Clear keys |
| Blast radius | Preview film, state Modifiers, lista form, save/load |
| Domain vs Adapter | Stacks nuevos = Domain; concat/badges = Adapter |

#### Enfoque

```text
Form.modifiers                 → slots + defaults (Add/Remove en form editor)
Replay.contextModifiers        → stack solo-film (Add en timeline film)
AnimationState.contextModifiers → stack solo-state (Add en timeline state)
Replay/State.modifierKeyframes → keys sparse por instanceId (igual)
```

UI timeline: concat `form.modifiers` + `contextModifiers` (badge Form / Film /
State). **Evaluate v1:** form de arriba a abajo, luego context de arriba a abajo.

#### Contratos (borrador)

- `contextModifiers` serializado; ausente en saves viejos → vacío.
- `instanceId` único entre ambos stacks.
- Playback: form luego context; canal vacío → defaults de **esa** instancia.
- Preferir evaluate-from-source (no volcar context slots en la copia del form
  de la entidad).

#### UX v1

| Acción | Comportamiento |
|--------|----------------|
| Form Add | Solo `Form.modifiers`; aparece en timelines como Form |
| Timeline Add | Solo stack de contexto; nunca el form |
| Clear keys | Solo maps del contexto |
| Remove Form | Bloqueado si hay keys (ya landed) |
| Remove Film/State | Gate clear-keys en ese contexto; luego quitar slot context |
| Reorder | Solo dentro del stack propietario (v1) |

#### Riesgos

Colisión `instanceId`; saves viejos; orden evaluate vs UI; sync a entidad;
persistencia state.

#### Fuera de 4i v1

Modifiers compartidos entre replays; `mergedOrder`; migración automática de
slots creados por timeline Add antiguos.

#### Decisiones (sign-off)

1. **Evaluate:** form-then-context (sin `mergedOrder` en v1). ✅
2. **Render:** **evaluate-from-source** (no sync de context a la copia de entidad). ✅
3. **State `contextModifiers`:** **persistir** con el animation state. ✅
4. **Migración:** dejar slots pre-4i como **form-owned**; sin herramienta de
   migración. ✅
5. **Badge:** **icono** distintivo en filas de timeline (Form vs Film/State). ✅

**Landed:** `contextModifiers` en Replay/AnimationState; evaluate form-then-context
desde source; timeline concat + Add→contexto + iconos (`MORPH` / `FILM` / `POSE`);
reorder dentro del stack propietario; gates Remove/Clear-keys.

**Potencia:** Fuerte. Digest CLI (Claude) usado como crítica.

### 4j — Transferencia de ownership (promote + bake→form) — ✅ landed

Cierra el bucle asimétrico tras **4i**: mover instancias entre **form** y
**contexto** sin huérfanas de keys ni bloqueo duro.

#### Fase 0 — Impacto

| Pregunta | Respuesta |
|----------|-----------|
| Subsistema | UX ownership + helpers de transferencia de stack |
| Archivos (est.) | Remove del form, menú timeline film, bake playhead, docs — ~4–7 |
| Reutilizar | `hasKeys*`, maps por `instanceId`, stacks duales 4i |
| Blast radius | Form Remove, timeline Modifiers film, replays/states abiertos |
| Domain vs Adapter | Clone/move/`instanceId` ≈ Domain; scan film + menú + playhead = UI |

#### Reglas de producto (sign-off)

**A — Promote al Remove del form (si hay keys)**

Sustituye el bloqueo duro **KEEP_KEYS** cuando hay canales no vacíos.

1. Buscar **cada** Replay / AnimationState con keys no vacías para ese
   `instanceId` (**opción B** — todos los contextos con keys).
2. En cada uno: asegurar en `contextModifiers` un **clon** del modifier con el
   **mismo `instanceId`** (un objeto no puede colgar de dos stacks; el id
   mantiene los maps).
3. Quitar la instancia de `Form.modifiers`.
4. En timelines, esas filas pasan a ownership de contexto (icono FILM / POSE);
   keys intactas.

Si **ningún** contexto tiene keys → quitar slot form + cleanup de canales (4h).

**B — “Añadir al form base” (solo timeline film, v1)**

Menú contextual en track **context-owned** del film (aún no en state):

1. Samplear params animables en el **playhead** (misma prioridad que playback).
2. Escribir esos valores en los campos estáticos de la instancia (bake).
3. **Move** ownership: sacar de `Replay.contextModifiers`, meter en
   `Form.modifiers` (**mismo `instanceId`** — no una segunda copia).
4. El **track permanece**; icono FILM → MORPH. Las keys del replay siguen
   pisando defaults (4h).
5. Índice en el form: vecinos form-owned del concat visual (v1 form-then-context
   → el demote suele **append** al stack del form).

Nunca dejar la misma instancia lógica en ambos stacks a la vez.

#### Decisiones (sign-off)

1. **Fan-out del promote:** todos los contextos con keys (replays **y** states) — **B**. ✅  
2. **Mismo `instanceId`** en clones de promote / move de demote. ✅  
3. **Demote = move + bake playhead**; track sigue; icono form; keys con prioridad. ✅  
4. **Menú solo en film** (tracks context) por ahora. ✅  
5. Bug “borrar del form con keys y desaparece el track”: re-probar tras 4j. ✅  

**Potencia:** Media → Fuerte (corto).

**DoD**

1. Form Remove con keys → instancia en cada context stack con keys; ya no en
   panel form; icono FILM/POSE.  
2. Form Remove sin keys → desaparece (igual que ahora).  
3. Menú film “Añadir al form base” → aparece en form; icono MORPH; bake =
   playhead si no hay keys.  
4. Keys siguen pisando tras demote.  
5. Locales del string del menú en todos los idiomas soportados.

**Landed:** `ModifierOwnershipTransfer` + `ModifierOwnershipUi`; Form Remove →
promote B; menú film **Añadir al form base** (bake playhead); locales
`add_to_form_base` / `promoted_to_context`.

### 4k — Higiene post-4j ★ (Media) — ✅ landed

Cierra huecos del audit CLI de 4j y UX posterior. No reabre ownership (4i/4j).
Un PR con cuatro slices pequeños.

#### Fase 0 — Impacto

| Pregunta | Respuesta |
|----------|-----------|
| Subsistema | Armado playback film/state + inspector timeline + demote state + nested BP |
| Archivos (est.) | Film controller / `FilmModifierPlayback`, call sites de clear, timeline view, host state, path body-part — ~5–8 |
| Reutilizar | `FilmModifierPlayback.apply`, `demoteContextToForm`, inspector actual, `shouldApply` |
| Blast radius | Scrub/play al cambiar replay; timeline state; forms anidados; inspector sin keys |
| Domain vs Adapter | Clear/arm = Adapter; demote ya Domain; inspector = Adapter |

#### Ítems

```text
4k-a  Ciclo de vida del playback frame (clear)
4k-b  Inspector de timeline sin keyframe picado
4k-c  Demote “Añadir al form base” en timeline de animation state
4k-d  Armar forms anidados en BodyPart para playback de film
```

##### 4k-a — `modifierPlayback.clear()` — ✅ landed

**Landed:** `FilmModifierPlayback.clearTree(Form)` limpia raíz + nested.
`BaseFilmController.startRenderFrame` hace clear-all-then-rearm (pass 1 clear
entidad + actor/morph; pass 2 apply solo si `canUpdate` PROPERTIES).

**DoD:** Pause/skip/cambio de replay sin evaluate FILM_REPLAY residual.
Armado nested (apply) queda en 4k-d.

##### 4k-b — Inspector sin keyframe — ✅ (factor); B1 label revertido

**Landed:** `createModifierInspectorForInstance` + `showEditPanel`. **Entrada B1
por click en label revertida:** el label no expande/contrae ni abre inspector;
el icono list/arrow sigue cambiando compact↔expanded. Hitboxes drag/expand
realineados.

**Follow-up:** B2 menú Edit si hace falta el DoD sin keys.

##### 4k-c — Demote en state — ✅ landed

Menú “Add to form base” también con `ANIMATION_STATE` + ownership CONTEXT
(además de film). Misma `demoteContextToForm` + locale; icono POSE→MORPH.

**DoD:** Shake solo-state → demote → panel form + icono MORPH; keys del state
siguen pisando.

##### 4k-d — Armado nested BodyPart — ✅ landed

**Landed:** `FilmModifierPlayback.apply` recorre nested: sync `modifiers` por
parte (id/índice) + same maps/tick/`contextModifiers`. Call sites sin cambio.
Clear ya recursivo (4k-a).

**Riesgo residual:** Form-scope context puede acumular en nested (sign-off
shared stack); revisar si el smoke muestra 2× amplitud.

#### Decisiones (sign-off)

1. **Inspector:** **B1** (click en track/label). ✅
2. **Nested:** maps + `contextModifiers` del replay compartidos. ✅
3. **Clear:** clear-all-then-rearm cada frame de properties. ✅

**Potencia:** Media. Orden: **4k-a → 4k-d → 4k-b → 4k-c**.

### 4l — Composición secuencial ★ (Media → Fuerte) — ✅ aterrizado (4l-a–d)

Sign-off: compose local + quat mul + scale mul; Option **B**; form-then-context;
UI sin flip; tooltip sí.

Detalle: `docs/architecture/modifiers-sequential-composition-blueprint.md`

```text
4l-a  Helper compose + Shake apply — ✅ landed
4l-b  Limb + reorder form↔film en timeline — ✅ landed
4l-c  Docs producto / core — ✅ landed
4l-d  StructuralWalk (Option B) — ✅ landed
```

**4l-a:** `ModifierTransformCompose` + apply secuencial. Residual T⊕T puro.

**4l-b:** Limb/body-part usan `ModifierTransformShakeApply`. Drag concat + Move
Up/Down → `moveVisual`; cruzar form/film transfiere propiedad (keys por
`instanceId`); lista sigue form-then-context. `reorder_hint` actualizado.

**4l-c:** Docs producto/core: compose transform vs `deltaBuffer` numérico;
overlay no destructivo; drag form↔film documentado.

**4l-d:** `applyOrdered` — un pase form-then-context despacha por scope.
Fachadas `applyTo*` intactas. Scopes FORM | LIMB (body parts bajo LIMB).
Base para Array/RENDER. Sin FoldCrossScope.

**4l follow-up — fase Shake por índice de stack:** `phase = f(concatIndex)`
(no `instanceId`). Drag timeline y lista del form cambian mixes translate-only;
compose T⊕T sigue conmutando (sin fingir no-conmutatividad en `composeLocal`).

**DoD (fase):** par con rotate distinto al reordenar; StructuralWalk; reorder
translate-only visible vía fase por índice.

### 5a — Storage de variables ★ (Fuerte)

- **DoD:** tracks numéricos `bbs.global` / `bbs.local` persisten.

### 5b — UI de variables (Auto → Media)

- **DoD:** crear/key visible en el panel.

### 5c — Parser ★ (Fuerte)

- **DoD:** perfil Modifier Math resuelve `math.*` + `bbs.*`; perfil de cámara aparte.

### 5d — Bind stub (Auto → Media)

- **DoD:** un campo evalúa expresión vía 5c.

### 6a — Outline ★ (Muy fuerte)

- **DoD:** silueta; smoke shaders on/off; orden del stack documentado.

### 6b — UI Outline (Auto → Media)

- **DoD:** picker + panel de params Outline.

### 6c — Modifier Math (Media → Fuerte)

- **DoD:** una fórmula mueve un componente; usa 5c.

---

## 4. Flujo sugerido en Cursor

```text
# Por defecto
Chat: Auto · "port(J): solo 3d. Lee modifiers-implementation-phases.md §3d
      + blueprint track-binding. Toca solo los archivos listados."

# Tras 2 fallos de Auto
Chat: Media · mismo brief + "fallo anterior: <un párrafo>"

# Solo cores
Chat: Fuerte · "port(J): solo 1a. …"
```

**No** empieces 2e/3e/5c/6a en Auto esperando que invente la arquitectura — usa el nivel ★ marcado.

Nunca pegues entero `bbs-3.0-modifiers-and-variables.md`; cita anclas de sección.

---

## 5. Diagrama de dependencias

```mermaid
flowchart TB
  subgraph domain [1 Domain]
    A1a[1a Fuerte ★]
    A1b[1b Auto]
    A1c[1c Auto]
    A1a --> A1b --> A1c
  end

  subgraph form [2 Form]
    B2a[2a Auto]
    B2b[2b Auto]
    B2c[2c Auto/Media]
    B2d[2d Media]
    B2e[2e Media]
    B2f[2f Auto]
    B2a --> B2c --> B2d --> B2e --> B2f
    B2b --> B2c
  end

  subgraph film [3 Film]
    C3a[3a Fuerte ★]
    C3b[3b Auto]
    C3c[3c Auto/Media]
    C3d[3d Auto]
    C3e[3e Media]
    C3f[3f Auto/Media]
    C3g[3g Media/Fuerte ★]
    C3h[3h Auto]
    C3a --> C3b --> C3d
    C3c --> C3d --> C3e --> C3f --> C3g --> C3h
  end

  A1c --> B2a
  A1c --> C3a
  B2f --> C3e
  C3h --> D4a[4a–4c States]
  D4a --> D4d[4d Media]
  D4d --> D4e[4e Media]
  D4e --> D4f[4f Media/Fuerte]
  D4d --> D4g[4g Media]
  D4g --> D4h[4h Media]
  D4h --> D4i[4i Fuerte ★]
  D4i --> D4j[4j Media/Fuerte]
  D4j --> D4k[4k Media]
  D4k --> D4l[4l Media]
  D4f --> E5a[5a Fuerte ★]
  D4l --> E5a
  E5a --> E5c[5c Fuerte ★]
  D4a --> F6a[6a Muy fuerte ★]
```

Tras **1a**, **2\*** y **3a** pueden ir en paralelo; **3e** necesita picker **2d** + espejo **3d**.

---

## 6. Fuera de alcance

- ShapeForm / ScreenNodeClip.  
- Catálogo completo de modifiers.  
- Reescritura de ownership de color-masks (al claim del bloque **B**).  
- Modifier de custom shaders (investigación).

---

## 7. Seguimiento de estado

| ID | Potencia inicial | Estado |
|----|------------------|--------|
| 1a ★ | Fuerte | ✅ |
| 1b | Auto | ✅ |
| 1c | Auto | ✅ |
| 2a | Auto | ✅ |
| 2b | Auto | ✅ |
| 2c | Auto | ✅ |
| 2d | Media | ✅ |
| 2e | Media | ✅ |
| 2f | Auto | ✅ |
| 3a ★ | Fuerte | ✅ |
| 3b | Auto | ✅ |
| 3c | Auto | ✅ |
| 3d | Auto | ✅ |
| 3e | Media | ✅ |
| 3f | Auto | ✅ |
| 3g ★ | Media→Fuerte | ✅ |
| 3h | Auto | ✅ |
| 4a | Auto | ✅ |
| 4b | Media | ✅ |
| 4c | Auto | ✅ |
| 4d | Media | ✅ |
| 4e | Media | ✅ |
| 4f | Media→Fuerte | ✅ |
| 4g | Media | ✅ |
| 4h | Media | ✅ |
| 4i ★ | Fuerte | ✅ |
| 4j | Media→Fuerte | ✅ |
| 4k | Media | ✅ |
| 4l | Media → Fuerte | 4l-a ✅; b/c/d 🔳 |
| 5a ★ | Fuerte | 🔳 |
| 5b | Auto | 🔳 |
| 5c ★ | Fuerte | 🔳 |
| 5d | Auto | 🔳 |
| 6a ★ | Muy fuerte | 🔳 |
| 6b | Auto | 🔳 |
| 6c | Media | 🔳 |

También actualizar el bloque **J** en [`cml2-to-cml3-port-roadmap.md`](cml2-to-cml3-port-roadmap.md).
