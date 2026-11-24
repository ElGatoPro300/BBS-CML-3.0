# Prompt para el agente de Cursor — VT3f (expresiones en los campos de los modificadores)

Copia todo lo que hay debajo de la línea en el chat del agente.

---

Continúa el trabajo en **BBS CML 3.0** (rama `feature/modifiers-and-variables`) con la fase **VT3f** de la timeline de variables. **Solo VT3f**: no hagas VT3, VT4 ni ninguna fase de estados de animación, y **no hagas commits** (los hace el usuario). Al terminar: compila, pasa los checks, escribe las notas de VT3f en el blueprint con ✅ y **para**.

## Cómo trabajar

- Reglas: `AGENTS.md` y `.cursor/rules/FEATURE-RULES-*.mdc`. Estilo: llaves en línea nueva, `this.`, literales `1F`/`2D`, comentarios en inglés con `/* */`, sin `var`. Imports con `python tools/organize_imports.py`. Compila con `./gradlew compileClientJava` (no toques gradle).
- Informa en **español**; código y comentarios en inglés.
- Toda cadena de interfaz va en `UIKeys` con JSON en los **22 idiomas** en el mismo cambio, traducida de verdad; ejecuta `python tools/organize_lang.py --parity`.
- Checks aislados al estilo de `tools/check_array_modifier.py` + `tools/checks/*.java`. **Deben seguir pasando:** `check_variables_timeline`, `check_variables_resolver`, `check_array_modifier`, `check_trail_*`, `check_rule_*`, `check_replay_order`, `check_modifier_stack_gate` y `check_modifier_type_contract` (todos, incluido el de contrato, que ya pasa completo).
- Si hay una decisión que no esté aquí o en el blueprint, **pregunta al usuario**.

## Fuente de verdad

`docs/architecture/variables-timeline-blueprint.md` (lee entero: decisiones D-V1…D-V25, sección 4.5, fases y notas de VT1, VT1b y VT2). También `bbs-3.0-modifiers-and-variables.md` y `modifiers-instances-variables-trail-blueprint.md` (D11 reserva `bbs.*`; D18 queda fuera).

## Lo que ya está hecho (no lo rehagas)

Paquete `mchorse.bbs_mod.film.variables`, dominio puro:

- **VT1/VT1b:** `VariableTrack` (nombre, etiqueta, color, `kind` float|int, canal double `keyframes` o entero `int_keyframes`; `getChannel()`, `isInt()`), `VariableTracks` (lista con `addTrack`, `rename`, `find`, `validTracks()`, `validNames()`), `VariableKind`, `VariableScope` (`bbs.local.` / `bbs.global.`), `VariableCatalog` (`formulaNames`, `entries` con tipo). Guardado disperso: `Film#globalVariables` (`global_variables`) y `Replay#localVariables` (`local_variables`).
- **VT2 (evaluación):** `VariableTrack#sample(tick)` (double para ambos tipos; sin keys 0; antes de la primera key la primera; tras la última la última; entre keys interpola). **`FilmVariablesLookup`** (`has`, `value`, `missing()`; nombre inexistente o fuera de contexto → 0, anotado en `missing()`, nunca excepción; `NONE`) y **`FilmVariablesResolver(locals, globals)`** con `at(tick)` (caché del último tick, cada nombre se muestrea una vez por lookup) e `invalidate()`. Los locales son los del **replay host**, nunca los del replay seleccionado en la UI. Cualquiera de los dos almacenes puede ser `null`.
- Todavía **no hay nada conectado**: ni fórmulas, ni UI, ni runtime leen estas clases.

## Tu fase: VT3f

Objetivo (D-V18…D-V25 del blueprint): que los **trackpads y sliders numéricos (float e int) del timeline de modificadores del film** acepten una **expresión persistida** como `16 + bbs.global.variable_de_ejemplo`, que se evalúe en cada tick y siga a la variable, sin necesitar el modificador Variables.

Requisitos:

1. **Persistencia (D-V22):** mapa disperso `(instanceId del modificador, id del parámetro) → texto` en el mismo anfitrión que guarda las keys de modificadores (el replay en el film), escrito solo cuando no está vacío. Nombre sugerido `ModifierFieldExpressions`. Los films antiguos cargan sin cambios; borrar la expresión quita la entrada.
2. **Evaluación:** si hay expresión para un parámetro, su valor evaluado **manda** y las keys numéricas de ese parámetro se **ignoran** mientras la expresión exista (D-V21). Engánchalo en `ModifierParamResolver` (la capa por la que ya pasan las keys y las reglas). Usa el **mismo motor** que el resto: `ModifierMathBuilder` (perfil Math de modificadores) con las variables resueltas a través de `FilmVariablesResolver` / `FilmVariablesLookup`; no inventes otro parser. Hay que declarar/resolver `bbs.local.<id>` y `bbs.global.<id>` en el builder (hoy solo un comentario las reserva). Expresión inválida o variable inexistente → **0 + aviso, nunca excepción** (el aviso sale de `lookup.missing()`).
3. **Cómo llega el resolutor al punto de evaluación:** hay que decidirlo mirando el código. Una idea a verificar: seguir el patrón de `ModifierKeyframeMaps#getEvaluationOverrides()` (un objeto de evaluación del frame que el anfitrión rellena), con un resolutor por frame construido por el host (el film en la ruta de `FilmModifierPlayback` / adaptadores de copias) con los locales del **replay host** y los globales del film. Documenta la decisión en las notas.
4. **Tiempo:** tiempo del film, con su fracción (transition) donde el anfitrión ya la pase.
5. **UI (D-V19, D-V20, D-V23):** modo **opt-in** en los trackpads/sliders del timeline de modificadores (`UIModifierPanel#wireAnimatableTrackpad` y las filas de peso de bindings del replay), **no** un cambio global de `UITrackpad`. Hoy `UITrackpad` solo permite un alfabeto matemático limitado y al perder el foco evalúa con `MathBuilder` y **sustituye el texto por un número** (`evaluate()`, `allowedNumberCharacters`, `onlyNumbers`). El modo nuevo debe: (a) permitir caracteres de identificador para `bbs.local`/`bbs.global`, (b) **conservar el texto** en el control y en los datos guardados, (c) enrutar el arrastre, la rueda, los chevrons y las flechas arriba/abajo a **reescribir solo el último literal numérico** de la cadena (`16 + bbs.global.x` → `17 + bbs.global.x`) con las mismas reglas de paso/amplificador, y re-evaluar el valor para los callbacks. Un número simple sigue como hoy. Si la expresión no tiene literal numérico, el arrastre no hace nada (con aviso opcional); anota la decisión.
6. **Helper puro:** `FieldExpressionLiterals` (hallar y reemplazar el último literal numérico de un texto) comprobable sin cliente.
7. **Int (D-V24):** los campos enteros guardan expresiones igual; el valor final se convierte a entero como ya hacen los trackpads enteros. Una variable `int` dentro de una expresión float se ensancha a float.
8. **Keys con expresión activa (D-V21):** propuesta por defecto: **bloquear** insertar keys con un aviso corto; si prefieres otra cosa, pregunta.
9. **Alcance:** solo el film (replay) por ahora. El editor de forms sin film, los estados de animación, la timeline de variables y el modificador Math real quedan fuera. El panel «Variables» (VT4) no hace falta: las pistas pueden crearse en dominio/checks o con fixtures temporales para verificar.

## Qué no hacer

- No conectes las reglas del modificador Variables ni el clip Math de cámara (es VT3).
- No hagas UI de la timeline de variables (VT4) ni nada de estados de animación (VT6+).
- No conviertas todos los `UITrackpad` del producto en campos de expresión.
- No reescribas fórmulas al renombrar variables (D-V10).

## Pruebas

- Check aislado de dominio: último literal (casos: `16 + bbs.global.x`, `bbs.global.x * 0.5`, negativos, notación decimal, sin literal), persistencia dispersa del mapa de expresiones (guardado/carga, film antiguo sin bloque), resolución en `ModifierParamResolver` (la expresión manda sobre las keys, int/float, inválida → 0 sin excepción, variable ausente → 0 y anotada).
- Compila el cliente. Para lo que solo se ve en el juego, deja una **lista de comprobación** en las notas: escribir `16 + bbs.global.x`, mover el cursor del film y ver que el parámetro sigue la variable, arrastrar el trackpad y ver que cambia el 16, borrar la expresión y recuperar el número y las keys, deshacer/rehacer, guardar y recargar el film.

## Qué entregar

Informe en español: qué cambió (archivos y decisiones), checks ejecutados y su resultado, qué **no** pudiste verificar (lo que solo se ve en el cliente), y qué decisiones quedan para el usuario. Notas de VT3f en el blueprint con ✅ (y la línea de estado de `docs/architecture/README.md`).

**Empieza ahora por VT3f.**
