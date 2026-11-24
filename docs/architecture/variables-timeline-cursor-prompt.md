# Prompt para el agente de Cursor — Timeline de variables

Copia todo lo que hay debajo de la línea en el chat del agente.

---

Vas a trabajar en **BBS CML 3.0** (rama `feature/modifiers-and-variables`). Tu tarea es diseñar e implementar, por fases pequeñas, la **timeline de variables** (variables locales y globales con keyframes) que el diseño del proyecto ya prevé pero que **todavía no existe en código**.

## 0. Cómo trabajar (obligatorio)

- Lee primero `AGENTS.md` y las reglas que enlaza (`.cursor/rules/FEATURE-RULES-PROTOCOL.mdc` y `.cursor/rules/FEATURE-RULES-ARCHITECTURE.mdc`): planificación antes de código, buscar antes de crear, separación Domain/Adapter, estilo de código (llaves en línea nueva, `this.`, literales `1F`/`2D`, comentarios en inglés con `/* */`, sin `var`), orden de imports con `python tools/organize_imports.py`.
- **Una sola fase por petición.** Cuando termines una fase: compila, pasa los checks, escribe las notas de la fase en el blueprint, marca la fase con ✅ y **para**. No adelantes fases siguientes. No hagas commits (los hace el usuario).
- No modifiques la configuración de gradle. Compila con `./gradlew compileClientJava` (compileJava se salta `src/client`).
- **Localización:** todo texto de interfaz va en `UIKeys` / `IKey` con JSON en `src/client/resources/assets/bbs/assets/strings/`, y toda clave nueva debe estar en **los 22 idiomas** en el mismo cambio, traducida de verdad (nada de copias en inglés). Ejecuta `python tools/organize_lang.py --parity`. Si dudas de una traducción, dilo en tu informe.
- **Pruebas:** no hay suite automática. Para cada fase de dominio crea un check aislado en `tools/checks/` con su envoltorio `tools/check_*.py` (copia el patrón de `tools/check_array_modifier.py` y `tools/checks/ArrayModifierCheck.java`). Los checks existentes deben seguir pasando: `check_array_modifier`, `check_trail_*`, `check_rule_*`, `check_replay_order`, `check_modifier_stack_gate`, `check_modifier_type_contract` (todos).
- Si algo es ambiguo o hay una decisión de diseño que no esté aquí, **pregunta al usuario** antes de inventarla.
- Responde y documenta para el usuario en español; el código y sus comentarios, en inglés.

## 1. Lecturas previas

1. `docs/architecture/bbs-3.0-modifiers-and-variables.md` — secciones «Variables Timeline», «Formula Parser Profiles», «Modifier Ownership Model», el apartado de estados de animación y «Open Design Questions».
2. `docs/architecture/modifiers-instances-variables-trail-blueprint.md` — §2 (tres niveles de variables), D11 (motor de fórmulas, `var.*`) y D18 (integración con la timeline de variables, que queda para después).
3. `docs/architecture/how-to-modifier.md`, `docs/architecture/how-to-modifier-trail-variables.md` y `docs/architecture/array-modifier-blueprint.md` (como ejemplo del formato de blueprint por fases, de las notas por fase y de cómo se documentan las decisiones).
4. Código de referencia: `CurveClip` (`camera/clips/misc`) y su editor `UICurveClip` (canales con nombre en un `ValueChannels` de `KeyframeChannel<Double>`); `Film`; `Replay`; `UIFilmPanel` (dock de paneles, `panelById`, `fillPanelsMenu`, layouts en `ValueEditorLayout`); `ModifierMathBuilder` (reserva `bbs.local.*` / `bbs.global.*` en un comentario, no los implementa); `ModifierKeyframeMaps` y `ModifierKeyframeResolver`; el modificador Variables (`modifiers/types/variables`: reglas y variables declaradas, que usan `var.*` y **no** son esta timeline); y el modelo de estados de animación (`AnimationState` y su editor: localízalos con búsqueda).

## 2. Decisiones ya cerradas (no las cambies sin preguntar)

- Es una **timeline nueva** con dos categorías: **«Variables locales»** y **«Variables globales»**.
- **Locales:** guardadas en el **replay** seleccionado; se leen como `bbs.local.nombre`. **Globales:** guardadas en el **film**; se leen como `bbs.global.nombre`.
- Tipo de la primera versión: **solo `float`** (nada de `int`, booleanos ni texturas por ahora).
- Nombres: ids estables sin espacios ni caracteres no soportados; la etiqueta visible puede ser más bonita. Al renombrar una variable referenciada, **avisa** de las referencias rotas (la propagación automática queda como mejora posterior).
- **Evaluación:** en contexto de film, con el **tiempo del film**, para locales y globales.
- **Compatibilidad:** los films antiguos cargan igual; los bloques nuevos solo se escriben cuando el usuario crea datos.
- **Consumidores:** las fórmulas con `bbs.local.*` / `bbs.global.*` (perfil Math de modificadores y clip Math de cámara) y las reglas/expresiones del modificador Variables. Un «modificador Math» **aún no existe**: deja la API preparada para él, sin crearlo. Publicar una variable del stack en la timeline (D18) queda para otra fase futura.
- **Estados de animación:** un estado reproducido en el mundo en vivo no tiene film, así que **no puede leer las variables del film**. El editor de estados tendrá un apartado **«Variables»** junto al de modificadores, con **solo la categoría local** (variables propias de ese estado, evaluadas con el **tiempo del estado**). Dentro de un estado, `bbs.local.*` son **siempre las variables de ese estado** (no se filtran las del replay). Si el estado se reproduce dentro de un film, puede además **leer** `bbs.global.*` del film (solo lectura); en el mundo en vivo `bbs.global.*` no existe y vale 0.

## 3. Fases (una por petición; razona el esfuerzo de cada una en el blueprint)

- **VT0 — Blueprint (sin código).** Crea `docs/architecture/variables-timeline-blueprint.md` con el mismo formato que el del Array: problema y objetivo, términos, decisiones (tabla D-V1…), diseño por capas (dominio / adaptador), fases, lista de comprobación en juego, casos límite y preguntas abiertas. Añade su línea a `docs/architecture/README.md`. **Para aquí y espera la aprobación del usuario.**
- **VT1 — Dominio y guardado.** Valor de pista de variable (nombre/id, etiqueta, canal de keyframes `float`), colecciones para el film (globales) y el replay (locales), validación de nombres, serialización dispersa, registro de las variables disponibles. Check aislado: guardado/carga, nombres válidos/duplicados, film antiguo sin bloque.
- **VT2 — Evaluación.** Un resolutor que, dado un tick del film, devuelve los valores de globales y locales (replay del host); API para que el perfil de fórmulas los consulte; caché por frame. Check: interpolación entre keys, valor antes de la primera key, locales de otro replay no visibles.
- **VT3 — Fórmulas.** Reconocer `bbs.local.x` y `bbs.global.x` en el perfil Math de modificadores y en el clip Math de cámara, y que las reglas/expresiones del modificador Variables las lean. Variable inexistente: valor 0 y aviso, nunca excepción. Check de fórmulas.
- **VT4 — Panel de la timeline en el film.** Panel nuevo «Variables» en el dock de `UIFilmPanel` (menú de paneles, layouts guardados, deshacer): dos categorías (locales del replay seleccionado y globales), lista de pistas con añadir/renombrar/borrar y el editor de keyframes de `UICurveClip`. Aviso al renombrar una variable referenciada. Sin replay seleccionado, las locales aparecen deshabilitadas.
- **VT5 — Textos y guía.** Cadenas de las fases anteriores en los 22 idiomas (si no se hicieron ya), y guía de uso `docs/architecture/how-to-variables-timeline.md` con ejemplos.
- **VT6 — Estados: dominio y evaluación.** Guardado de las variables locales en el `AnimationState`, evaluación con el tiempo del estado, resolución de `bbs.local.*` dentro del estado, lectura de `bbs.global.*` solo cuando hay film. Check aislado.
- **VT7 — Estados: editor.** Apartado «Variables» (solo local) en el editor de estados de animación, junto al de modificadores, reutilizando los widgets de VT4.
- **VT8 — Cierre.** Revisión, guía, lista de comprobación en juego, README y estado del blueprint.

## 4. Qué entregar en cada fase

Al terminar cada fase informa en español: qué cambió (archivos y decisiones), qué checks se ejecutaron y su resultado, qué **no** pudiste verificar (por ejemplo, lo que solo se ve en el cliente), y qué decisiones quedan para el usuario. Añade las notas de la fase al blueprint y márcala con ✅.

**Empieza ahora por VT0.**
