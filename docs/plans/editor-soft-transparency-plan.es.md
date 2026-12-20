# Plan: transparencia suave en el visor del editor de formas

Estado: **implementado, pendiente de probar en el juego**.

Decisiones de la Fase 2:
1. Alcance: todas las vistas previas. El ámbito se abre en `UIFormRenderer.renderUserModel`, así que lo heredan las poses, los presets 3D, las tarjetas de morph, la vista previa de animación y las demás. También se abre en `UIPickableFormRenderer`, para la malla visible y no para el picking, y en `UIModelSettingsPreview`, incluido el brazo en primera persona. Un ámbito abierto dentro de otro no hace nada.
2. Siempre activo, sin interruptor.
3. Con shaders se acepta el aspecto del shader de BBS en el editor.

Dentro del ámbito, la puerta encola todo lo que no sea picking, aunque la entidad no diga que se dibuja en la UI. Así se cubren también las vistas que usan una entidad del mundo, como el bloque de modelo en el editor.

## Fase 0: análisis de impacto

1. **Subsistema:** transparencia suave (`client/rendering/soft`) y el visor del editor de formas (`UIPickableFormRenderer`).
2. **Archivos:** 3.
   - `SoftDrawGate.java` (se modifica)
   - `SoftTransparency.java` (se modifica, o una clase nueva pequeña `SoftPreviewScope.java`)
   - `UIPickableFormRenderer.java` (se modifica)
3. **¿Existe ya algo parecido?** Sí, y es el patrón que se reutiliza. `FramebufferFormRenderer` (líneas 266-283) ya aparta la cola del mundo con `SoftDrawQueue.hold()`, deja que lo de dentro se encole, lo dibuja con `SoftFlushScheduler.flushNested()` y la devuelve con `restore()`. La puerta ya contempla ese caso con `FramebufferEmission.inFill()`. No hace falta una cola nueva ni otro runner.
4. **Alcance del riesgo:** todo lo que dibuja `UIPickableFormRenderer`, es decir, el editor de formas en cualquier panel: bloques de modelo, películas, morphing y similares. Las miniaturas (presets, tarjetas de morph, `UIModelPreview`, ajustes del modelo) no cambian: siguen dibujando en vivo.
5. **¿Dominio o adaptador?** Adaptador: es estado de GL y de la UI. No toca `src/main`.

## Fase 1: diseño

### Problema

`SoftDrawGate.canDefer` devuelve `false` si la llamada es una vista previa (`preview`, que viene de `context.ui`). En el editor, los huesos translúcidos se dibujan en vivo en el orden de la malla, sin ordenarse de atrás hacia delante y sin la marca de profundidad. Por eso aparecen las caras traseras e interiores y la mezcla con el torso cambia respecto al mundo (con F7 activado).

### Solución: un ámbito de vista previa con cola propia

Mientras el editor dibuja la malla visible de su forma, se abre un ámbito con estos pasos:

1. **Abrir:** si la cola no se está vaciando, se aparta lo que haya (`hold()`) y la puerta pasa a aceptar las llamadas de vista previa.
2. **Dibujar:** `CopyPreviewRenderer.renderCopies` y `drawPreview` como ahora. Los huesos y las formas con alpha suave entran en la cola, igual que en el mundo.
3. **Cerrar** (en un `finally`): `flushNested()` dibuja la cola de atrás hacia delante sobre lo que hay en ese momento en el framebuffer de la GUI. Después `restore(held)` devuelve lo apartado y la puerta vuelve a su estado normal.

El ámbito rodea solo la primera llamada a `drawPreview` de `renderPickablePreview`. La pasada del stencil ya es de picking (`stencilMap != null`) y se queda en vivo. Los ejes del gizmo se dibujan después del vaciado, así que siguen encima.

### API

```java
/* SoftTransparency (o SoftPreviewScope) */
public Scope openPreview();            /* AutoCloseable; no hace nada si la cola se está vaciando */

/* SoftDrawGate */
void setPreviewOpen(boolean open);     /* solo lo llama el ámbito */
public boolean canDefer(boolean preview, boolean picking)
/* nuevo: preview && previewOpen && !picking && !flushing -> true,
   antes de comprobar isRenderingWorld() */
```

El indicador es un campo de instancia de la puerta (el servicio `SoftTransparency` ya es instancia única del cliente), no un `static`. Así se cumple la regla de no tener estado global mutable.

### Lo que no cambia

- **Cola "No shading" (post-composite):** `canDeferPostComposite` sigue devolviendo `false` en la vista previa. En la GUI no hay un frame compuesto por el pack.
- **Ajuste `irisImprovements`:** se sigue respetando. Si está desactivado, la vista previa dibuja en vivo, como en el mundo.
- **Framebuffer forms dentro de la vista previa:** ya apartan y vacían su propia cola anidada sobre la del ámbito, así que funcionan igual.

### Riesgos

- **Profundidad:** el vaciado ocurre justo después de `drawPreview`, en el mismo framebuffer y con la profundidad del visor intacta. Si algo entre medias la limpiara, los huesos translúcidos saldrían por encima de todo. Ahora mismo no hay nada entre medias.
- **Orden:** `eyeDistanceSq` usa `RenderSystem.getModelViewMatrix() × stack`. En el visor, la cámara del editor debe estar en una de las dos para que el orden sea correcto. Se verifica en el juego.
- **Estado de GL:** `SoftEntryRunner` guarda y restaura la proyección, el model-view, la niebla, las luces y la máscara de profundidad por cada entrada. `releaseLightmap` también se ejecuta en el vaciado. Hay que comprobar que la rejilla y el gizmo no heredan estado.
- **Rendimiento:** una entrada por hueso suave y fotograma, como en el mundo. Coste despreciable.

### Alternativas descartadas

- **Quitar `preview` de `canDefer` en general:** las miniaturas se encolarían sin que nadie vaciara la cola, o se vaciarían en el frame del mundo con matrices de GUI.
- **Ordenar las caras en vivo dentro de `ModelFormSoftDraw`:** duplicaría lo que ya hacen la cola y `SoftFaceReplay`.

### Relación con 2.2

En 2.2 esto no existía en el editor. 2.2 no se usa como referencia aquí.

## Fase 2: preguntas

1. **Alcance:** ¿solo el editor de formas (`UIPickableFormRenderer`) o también la vista previa del panel de Modelos (`UIModelSettingsPreview`) y la de poses (`UIPosePreview`)?
2. **¿Interruptor en ajustes?** ¿Siempre activo, o un ajuste de cliente (con sus claves en todos los idiomas) para volver al dibujo en vivo si un addon lo necesita?
3. **Con shaders:** en la GUI el modelo usa el shader de BBS y no el del pack. ¿Es aceptable que en el editor se vea como sin shaders aunque Iris esté activo, como ocurre hoy con lo opaco?

## Fase 3: pasos

1. `SoftDrawGate`: añadir el indicador y la rama de `canDefer`. Compilar.
2. `SoftTransparency`: añadir `openPreview()` con `hold`, `flushNested` y `restore`. Compilar.
3. `UIPickableFormRenderer.renderPickablePreview`: envolver las copias y `drawPreview` con el ámbito. Compilar y ejecutar `organize_imports.py`.

Un commit por paso, o uno solo si se prefiere.

## Fase 4: verificación (en el juego, con permiso)

- Bloque de modelo con un hueso translúcido: el editor (F7 desactivado) debe verse igual que el mundo (F7 activado).
- Picking de huesos y gizmo sobre el hueso translúcido.
- Framebuffer form con hijos translúcidos dentro del editor.
- Repetir con Iris activado (un pack) y desactivado. También en Fabulous.
- Miniaturas de presets y morph: sin cambios.
