# Estudio Completo de Funciones BBS CML 2.0 / 2.2 para Rehacer desde Cero en BBS CML 3.0

> [!WARNING]
> **Superseded for day-to-day port tracking.**  
> Use **[`docs/plans/cml2-to-cml3-port-roadmap.md`](../plans/cml2-to-cml3-port-roadmap.md)** as the live multi-dev checklist (phases, parallel blocks, exclusions, status marks).  
> This file remains as **historical context / first-pass catalog** from earlier gap analysis. Prefer the roadmap when statuses disagree.

> **Fuentes y Referencias Analizadas:**
> - Repositorio Histórico: `C:\Users\PC\Documents\GitHub\BBS-CML-Historial` (Commit `b2a25d18c5d9c61806b5894069b80aaddf3c6434` — BBS CML 2.1.2)
> - Repositorio de Producción 2.x: `C:\Users\PC\Documents\GitHub\BBS-CML` (BBS CML 2.2 Functional Spec)
> - Wiki Oficial de Cambios: `C:\Users\PC\Documents\GitHub\Extra\CML-Resources\BBS-CML.wiki` (Versiones 2.0, 2.1, 2.1.1, 2.1.2)
> - Centro de Noticias y Recursos: `C:\Users\PC\Documents\GitHub\Extra\CML-Resources\CML-NEWS`
> - Repositorio 3.0 (Greenfield): `C:\Users\PC\Documents\GitHub\Extra\CML-Resources\BBS-CML-3.0`
>
> **Objetivo:** Catálogo arquitectónico exhaustivo de todas las capacidades, herramientas, formas, clips, modificadores, shaders, bloques, ítems, paneles de rigging y utilidades de la versión 2.x que faltan en BBS CML 3.0, con sus especificaciones de diseño limpio para reconstrucción desde cero bajo los estándares de 3.0 (Domain/Adapter, Orquestadores, Passes DRY, Processors sin UI, límites de LOC).

---

## 1. Resumen Ejecutivo y Estado del Gap 2.x ➔ 3.0

BBS CML 3.0 ha completado con éxito la base del framework UI, el sistema unificado de acoplamiento (*Dock Layout*), el sistema reactivo de valores (*Value System*), la Film Shell orquestada, y los formularios/clips básicos.

Sin embargo, **BBS CML 2.x acumulaba más de 3 años de herramientas especializadas** orientadas a producción cinematográfica avanzada, renderizado VFX, animación procedural, rigging interactivo, grafos de shaders y herramientas de mundo que aún deben ser reimplementadas limpiamente.

```mermaid
graph TD
    subgraph "Base Estable en 3.0"
        Dock["Shared Dock & UI Framework"]
        FilmBase["Film Shell Orchestrator & Viewport"]
        CoreForms["Model, Block, Item, Mob, Particle, Structure Forms"]
        CoreClips["Camera, Action, Audio, Subtitle, Keyframe Clips"]
        Values["Value System & Undo Infrastructure"]
    end

    subgraph "Brecha de Funcionalidades CML 2.x a Rehacer en 3.0"
        ScreenNodes["Post-Processing & Screen Node Graph (18+ Nodos)"]
        ShapeNodes["Material & Procedural Shape Node Graph (21+ Nodos)"]
        AdvRig["Cinemática Inversa (IK), LookAt, PhysBones & Poses"]
        FormVFX["Paint Masks, Glow, Illusions, Texture Blends"]
        MediaHUD["Video Clips, BossBar, Hotbar, Image Overlays"]
        WorldTools["Trigger Block, Structure Picker, Chroma Blocks, Cleaners"]
        ModelSuite["Model Panel & Editores (UV Editor, Eyes, Sneak, Items)"]
        RenderQueue["Render Queue (Batch Export) & World Film Browser"]
        PickingShaders["Pixel Color-ID Picking Shaders (Billboard, Model, Particle)"]
        SkinMojang["Mojang API Skin Downloader & Discord RPC"]
    end

    Dock --> ScreenNodes
    Dock --> ModelSuite
    FilmBase --> MediaHUD
    FilmBase --> RenderQueue
    CoreForms --> AdvRig
    CoreForms --> FormVFX
    CoreForms --> ShapeNodes
    Values --> WorldTools
    FilmBase --> PickingShaders
```

---

## 2. Matriz Comparativa General por Subsistemas

| Subsistema | Estado en CML 2.1.2 / 2.2 (`b2a25d1`) | Estado en CML 3.0 | Brecha Principal / Faltante | Complejidad |
|---|---|---|---|:---:|
| **Formas (Forms)** | 18 formas + Grafos de materiales | 11 formas base migradas | Falta `ShapeForm` (Grafo Shaders), `FluidForm` (Simulación de ondas), `LightForm` | Alta |
| **Modificadores de Rigging & Animación** | IK, LookAt, PhysBone, Pose Overlays, Secondary Motion | Parcial (solo transformaciones y overlays básicos) | Faltan solvers de Cinemática Inversa (IK), LookAt bones, huesos con física en tiempo real (`PhysBone`), posturas procedurales de uso de ítems | Alta |
| **Capas de Renderizado & VFX de Formas** | Paint Masks, Glow, Illusions, TextureBlend, Shading granular | Renderizado base con tintes ARGB | Faltan pases de pintura multicapa (`PaintSettings`), halos emisivos (`GlowSettings`), estelas fantasma (`Illusion`), transiciones de textura (`TextureBlend`) | Media-Alta |
| **Clips de Pantalla & Post-Procesado** | Grafo nodal de pantalla (18 nodos) + 6 clips FX | 0 clips de pantalla dedicados | Faltan `ScreenNodeClip`, `ColorClip`, `LetterboxClip`, `VignetteClip`, `GrainClip`, `EyeClip`, `LensDistortionClip` | Alta |
| **Clips de HUD & Multimedia** | Video (.mp4), BossBar, Hotbar, Image overlays | Solo Audio y Subtitle | Faltan `VideoClip` (decodificador y waveform), `BossBarClip`, `HotbarClip`, `ImageClip` | Alta |
| **Clips de Acción & Replays** | 10 clips de acción, interacción con cofres, drop al morir, soft-sync | 8 clips de acción base | Faltan `MobDeathActionClip`, `ProjectileAttackActionClip`, interacción con cofres, drop visualizer en repeticiones | Media |
| **Suite de Edición de Modelos (Model Panel)** | Suite completa: Geometría, UVs, PhysBone, Eyes, Sneak, Items | Solo visor y lista de formas | Falta el orquestador `UIModelPanel` con editores acoplables (`UIModelUVEditor`, `UIModelPhysBonePanel`, `UIModelEyesSection`, `UIModelItemsTransformEditor`) | Muy Alta |
| **Herramientas de Mundo & Bloques** | TriggerBlock, StructurePicker, BlockPicker, MobKiller, ChromaBlocks (8) | Solo `ModelBlock` y `GunItem` | Faltan bloques con disparo de eventos (`TriggerBlock`), selector 3D en mano (`StructurePickerItem`), clonador (`BlockPickerItem`), 8 bloques Chroma | Media |
| **Shaders & Color-ID Picking** | Shaders de picking por píxel, overlays de pintura y fluidos | Shaders básicos de UI/Model | Faltan shaders `picker_models`, `picker_billboard`, `picker_particles`, overlays `block_paint_overlay`, `block_glow_overlay`, `rendertype_fluid_sim` | Alta |
| **Flujo de Trabajo & Productividad** | Render Queue, World Film Browser, drag & drop de proyectos `.zip` | Funcionalidad directa en partida | Faltan cola de renderizado por lotes (`RenderQueue`), explorador multi-mundo (`WorldFilmsBrowser`), empaquetador de proyectos | Media |
| **Integraciones & Servicios** | Mojang API Skin Downloader, Discord RPC, 19 idiomas | 19 idiomas al 100% | Faltan cliente de descarga de skins Mojang (`MojangApiClient`, `SkinManager`) e integración con Discord RPC | Baja |

---

## 3. Desglose Exhaustivo de Funcionalidades por Subsistema

### 3.1. Formas & Modificadores Visuales Avanzados

#### A. Nuevas Formas Faltantes
1. **`ShapeForm` (Grafo Nodal de Shaders y Materiales Procedurales)**:
   - **Referencia 2.x:** `src/main/java/mchorse/bbs_mod/forms/forms/shape/`
   - **Concepto:** Permite crear materiales visuales procedurales conectando 21 tipos de nodos que generan código GLSL en tiempo de ejecución.
   - **Catálogo de Nodos a Reconstruir:**
     - *Generadores:* `NoiseNode`, `FlowNoiseNode`, `VoronoiNode`, `TimeNode`, `CoordinateNode`.
     - *Matemáticas:* `MathNode`, `VectorMathNode`, `ClampNode`, `SmoothstepNode`, `InvertNode`, `RemapNode`.
     - *Color:* `ColorNode`, `CombineColorNode`, `SplitColorNode`, `MixColorNode`.
     - *Mapeo & Texturas:* `TextureNode`, `BumpNode`, `IrisShaderNode`, `IrisAttributeNode`.
     - *Control:* `ValueNode`, `TriggerNode`, `OutputNode`.
   - **Arquitectura 3.0:**
     - **Domain:** `ShapeGraph`, `ShapeNode`, `ShapeGraphEvaluator`, `ValueShapeGraph` (Java puro, serialización `Value`).
     - **Adapter:** `ShapeShaderCompiler` (genera GLSL seguro para Sodium/Iris) y `ShapeFormRenderer`.

2. **`FluidForm` (Simulación de Fluidos Dinámicos)**:
   - **Referencia 2.x:** `FluidSimulation.java`, `FluidController.java`, `rendertype_fluid_sim.fsh / .vsh`.
   - **Concepto:** Malla interactiva de agua o lava con simulación física de ondas en tiempo real que reacciona al movimiento.
   - **Arquitectura 3.0:**
     - **Domain:** `FluidGridProcessor` (solver numérico de propagación de ondas 2D sin dependencias de MC).
     - **Adapter:** `FluidFormRenderer` + pase `FluidMeshPass` usando `rendertype_fluid_sim.fsh`.

3. **`LightForm` (Fuentes de Luz Dinámicas)**:
   - **Referencia 2.x:** Integración con LambDynamicLights / Luces puntuales.
   - **Arquitectura 3.0:** Modelo de datos en dominio con radio, intensidad, color RGB y parpadeo; adaptador cliente que inyecta luces a LambDynLights / Iris.

---

#### B. Modificadores de Rigging & Animación en ModelForm

```mermaid
graph LR
    subgraph "Domain Processors (Pure Java)"
        IK["InverseKinematicsProcessor (CCD/FABRIK)"]
        LookAt["LookAtProcessor (Angular Constraints)"]
        Phys["PhysBoneProcessor (Spring / Damping Math)"]
        Effect["EffectTransformProcessor (Procedural Waves)"]
    end

    subgraph "ModelForm Rendering Pipeline"
        PoseInput["Base Keyframe Pose"] --> IK
        IK --> LookAt
        LookAt --> Phys
        Phys --> Effect
        Effect --> BoneMatrices["Computed Bone Matrices"]
        BoneMatrices --> ModelRenderer["ModelFormRenderer"]
    end
```

1. **Cinemática Inversa (`InverseKinematics` & `InverseKinematicsBone`)**:
   - **Referencia 2.x:** `InverseKinematics.java`, `InverseKinematicsKeyframeFactory.java`.
   - Permite que pies y manos alcancen objetivos en el espacio 3D calculando automáticamente la flexión de rodillas y codos mediante solvers CCD-IK / FABRIK.
   - *3.0 Standard:* Procesador matemático puro `InverseKinematicsProcessor` en el paquete de dominio `mchorse.bbs_mod.cubic.processors`.

2. **Seguimiento de Mirada (`LookAt` & `LookAtBone`)**:
   - **Referencia 2.x:** `LookAt.java`, `LookAtBone.java`, `LookAtKeyframeFactory.java`.
   - Permite orientar la cabeza, ojos o huesos específicos hacia un actor, la cámara o un punto de interés con límites angulares (`minPitch`, `maxPitch`, `minYaw`, `maxYaw`) y suavizado por resortes.

3. **Huesos Físicos Secundarios (`PhysBone` & `PhysBoneSettings`)**:
   - **Referencia 2.x:** Dinámicas de pelo, capas, orejas y accesorios que reaccionan a la inercia, gravedad y aceleración del actor en tiempo real.
   - *3.0 Standard:* `PhysBoneProcessor` en dominio que simula sistemas de masa-resorte-amortiguador.

4. **Poses Procedurales de Uso de Ítems (`UsingItemPoses`)**:
   - **Referencia 2.x:** Inyección automática de poses para tensar arco, comer, apuntar catalejo, cargar ballesta y lanzar tridente sin necesidad de animarlas a mano fotograma a fotograma.

5. **Movimiento Procedural Secundario (`EffectTransform` & `EffectTransformMath`)** — *corrección: en 2.2 estas clases son la transformación espacial de las máscaras de paint / color / glow, no movimiento de huesos; 3.0 las cubre con el modificador Color Mask*:
   - Generación de oscilaciones sinusoidales o ruido Perlin en huesos (respiración, viento, temblor) configurable por frecuencia, amplitud y fase.

---

#### C. Capas de Renderizado & Efectos Visuales (VFX) en Formas

1. **Máscaras de Pintura Dinámica (`PaintSettings` & `PaintMaskShape`)**:
   - **Referencia 2.x:** `PaintSettings.java`, `block_paint_overlay.fsh`, `flat_paint_overlay.fsh`.
   - Permite aplicar capas de color, suciedad o sangre sobre modelos, bloques o billboards usando máscaras esféricas, cúbicas o de gradiente.
   - *3.0 Standard:* Pase ligero `PaintOverlayPass` desacoplado del renderer principal.

2. **Halos Emisivos y Glow (`GlowSettings`)**:
   - **Referencia 2.x:** `GlowSettings.java`, `block_glow_overlay.fsh`.
   - Permite hacer que partes específicas de un modelo o bloque brillen con intensidad configurable y soporte de Bloom en shaders.

3. **Ilusiones y Estelas Fantasma (`Illusion` & `FormIllusionRenderer`)**:
   - **Referencia 2.x:** `Illusion.java`, `IllusionKeyframeFactory.java`.
   - Genera estelas de copias fantasma translúcidas con desvanecimiento temporal siguiendo la trayectoria de movimiento del actor (*afterimages* estilo anime).

4. **Transición de Texturas (`TextureBlend`)**:
   - **Referencia 2.x:** `TextureBlend.java`.
   - Permite realizar transiciones suaves (fade / wipe con mapa de disolución) entre dos texturas sobre el mismo modelo.

---

### 3.2. Clips de Timeline, Post-Procesado & Multimedia

```mermaid
graph TD
    subgraph "Pipeline de Clips de Pantalla (Post-Processing)"
        FrameBufferIn["Scene Color Buffer"] --> ScreenNodeEvaluator["ScreenNodeGraph Evaluator"]
        ScreenNodeEvaluator --> ColorGrade["ColorGrade / Levels / LUT"]
        ColorGrade --> Distortion["Lens Distortion / Glitch / Wave"]
        Distortion --> GrainVignette["Film Grain / Vignette / Letterbox"]
        GrainVignette --> EyeBlink["Eye Blink Transition"]
        EyeBlink --> FinalScreen["Final Composited Display"]
    end
```

#### A. Grafo Nodal de Post-Procesado (`ScreenNodeClip` & 18 Nodos)
- **Referencia 2.x:** `src/main/java/mchorse/bbs_mod/ui/framework/elements/nodes/`
- Permite diseñar pipelines completos de efectos de cámara conectando nodos visualmente en la timeline:
  - **Ajustes de Color:** `ColorGradeEffectNode` (Brillo, contraste, saturación, tinte), `LevelsNode`, `PosterizeNode`, `GammaCorrectionNode`, `BrightnessContrastNode`, `HueSaturationNode`.
  - **Efectos Ópticos & Distorsión:** `DistortionEffectNode` (Ondas de calor, aberración cromática), `GlitchNode`, `GrainEffectNode` (grano de celuloide), `VignetteEffectNode`, `LetterboxEffectNode`.
  - **Composición & Canales:** `LayerNode`, `OverlayBlendNode`, `ScreenBlendNode`, `ScreenOutputNode`, `ScreenUVNode`.
  - **Generadores Temporales:** `SineWaveNode`, `SquareWaveNode`.

#### B. Clips de Pantalla Clásicos (Atajos Directos)
1. **`ColorClip`**: Flash o tinte de color de pantalla completa con curvas de opacidad.
2. **`LetterboxClip` / `CinematicClip`**: Barras negras cinematográficas con recorte superior/inferior proporcional y animación de apertura/cierre.
3. **`VignetteClip`**: Viñeteado oscurecido o tintado con radio y suavidad ajustables.
4. **`GrainClip`**: Ruido analógico de película con grano dinámico por fotograma.
5. **`EyeClip`**: Efecto de apertura/cierre de párpados para simular despertares o parpadeos.
6. **`LensDistortionClip`**: Efecto ojo de pez (*fish-eye*), distorsión de barril y aberración cromática.

#### C. Clips de HUD & Multimedia
1. **`VideoClip` (Reproducción de Video en Timeline y Mundo)**:
   - **Referencia 2.x:** `VideoLikeManager.java`, `VideoRenderer.java`, `VideoWaveformCache.java`.
   - Permite cargar archivos de video (`.mp4`, secuencias de imágenes) proyectándolos en la pantalla o como textura dinámica sobre formas en el mundo, con sincronización de audio.
2. **`BossBarClip`**: Barra de jefe interactiva y animada en pantalla con keyframing de título, porcentaje, color y estilo de división.
3. **`HotbarClip`**: Visualización animada de la barra de inventario rápido durante repeticiones o cinemáticas.
4. **`ImageClip`**: Superposición de imágenes PNG con rotación, escala, color, blend modes y transiciones de entrada/salida.

#### D. Clips de Acción Faltantes
1. **`MobDeathActionClip`**: Sincroniza la animación exacta de muerte de un mob/actor sin que reaparezca o genere duplicados.
2. **`ProjectileAttackActionClip`**: Dispara flechas, bolas de fuego o proyectiles custom desde el actor hacia un objetivo en un fotograma determinado.

---

### 3.3. Suite Completa del Model Panel & Rigging Interactivo

En 2.x, el editor de modelos era un entorno completo de modelado y rigging acoplable:

```mermaid
graph TD
    subgraph "UIModelPanel (Orquestador 3.0)"
        MP_Viewport["3D Interactive Viewport"]
        MP_Tree["Bones Hierarchy Tree View"]
        MP_UV["UIModelUVEditor (Interactive Canvas)"]
        MP_Phys["UIModelPhysBonePanel (Spring Config)"]
        MP_Eyes["UIModelEyesSection (LookAt & Blink)"]
        MP_Sneak["UIModelSneakingSection (Offset Calibration)"]
        MP_Items["UIModelItemsTransformEditor (Held Items)"]
        MP_Actions["Action Clips & Pose Library"]
    end
```

1. **`UIModelUVEditor` (Editor Interactivo de UVs)**:
   - **Referencia 2.x:** Lienzo interactivo 2D para mapear texturas sobre caras de cubos con previsualización en tiempo real, volteo horizontal/vertical y ajuste milimétrico.
2. **`UIModelPhysBonePanel` (Calibrador de Huesos Físicos)**:
   - Panel para ajustar masa, rigidez, fricción y gravedad de los huesos elásticos.
3. **`UIModelEyesSection` & `UIModelLookAtSection`**:
   - Calibrador de límites de rotación de ojos, texturas de parpadeo y velocidad de seguimiento.
4. **`UIModelItemsTransformEditor`**:
   - Editor visual 3D para posicionar y rotar ítems equipados en mano derecha, izquierda, cabeza o espalda.
5. **`UIModelSneakingSection`**:
   - Ajuste de desfase de postura agachada (*sneak offset*) para modelos no humanoides o de escalas especiales.

---

### 3.4. Bloques, Ítems & Herramientas en el Mundo

1. **`TriggerBlock` & `TriggerBlockEntity`**:
   - **Referencia 2.x:** Bloque invisible o visible que reacciona a redstone, colisión del jugador o comandos, disparando películas, clips, sonidos o cambios de forma en el mundo.
   - Acompañado de `UITriggerBlockPanel`, `UITriggerEditor` y `UITriggerOverlayPanel`.
2. **`StructurePickerItem` & `UIStructurePickerPanel`**:
   - Herramienta que permite seleccionar dos esquinas en el mundo con clics y exportar la región inmediatamente a un archivo de estructura NBT utilizable en `StructureForm`.
3. **`BlockPickerItem`**:
   - Herramienta para clonar el bloque apuntado con todas sus propiedades, estados y NBT hacia una `BlockForm`.
4. **`MobKillerItem`**:
   - Herramienta para eliminar actores o réplicas duplicadas en la escena según filtros de radio y tipo.
5. **`ChromaBlock` (8 Colores Clave)**:
   - Bloques emisivos y sin sombreado (*Black, Blue, Cyan, Green, Magenta, Red, White, Yellow*) para fondos de recorte en el mundo (*greenscreen*).
6. **Restauración del Mundo post-filmación**:
   - Sistema para registrar bloques destruidos durante una escena de acción y restaurarlos automáticamente tras detener la reproducción.

---

### 3.5. Sistema de Shaders de Selección por Color (*Color-ID Picking*)

En CML 2.x, el visor 3D utilizaba framebuffers con shaders de selección por color único (*Pixel Picking*):
- **`picker_billboard.fsh / .vsh`**: Selección exacta de imágenes y billboards.
- **`picker_models.fsh / .vsh`**: Selección hueso a hueso al hacer clic sobre el cuerpo del modelo en el visor 3D.
- **`picker_particles.fsh / .vsh`**: Selección de emisores de partículas.
- **`picker_preview.fsh / .vsh`**: Detección de gizmos y controles en el preview.

*Beneficio en 3.0:* Permite interactuar con la escena haciendo clic directamente sobre los objetos en el espacio 3D en lugar de buscarlos en listas de texto.

---

### 3.6. Productividad, Flujo de Trabajo & Servicios

1. **`RenderQueue` (Cola de Renderizado por Lotes)**:
   - `UIRenderQueueOverlayPanel`: Permite encolar múltiples películas o tomas para exportación continua en segundo plano.
2. **`WorldFilmsBrowser` (Navegador Multi-Mundo)**:
   - Permite importar películas desde otros mundos sin salir de la partida.
3. **Importación / Exportación Rápida de Proyectos (`.zip`)**:
   - Arrastrar y soltar archivos comprimidos en el panel Inicio para instalar proyectos completos con sus assets.
4. **Gestor de Skins de Mojang (`MojangApiClient`, `SkinManager`)**:
   - Descarga automática de texturas de jugadores de Minecraft oficial para aplicar en `ModelForm`.
5. **Integración con Discord Rich Presence (RPC)**:
   - Muestra el estado actual de edición de películas y modelos en Discord.

---

## 4. Guía de Reconstrucción Limpia bajo Estándares BBS CML 3.0

Para garantizar que ninguna de estas características introduzca la deuda técnica o los archivos monolíticos de 2.x, cada módulo debe seguir la arquitectura **Domain / Adapter / UI Orchestrator**:

```mermaid
graph TD
    subgraph "Domain Layer (src/main/java — Pure Java)"
        ModelData["Value Models (Pure Data)"]
        MathEngines["Processors (IK, Physics, Evaluators)"]
        DomainEvents["Domain State Machines"]
    end

    subgraph "Adapter Layer (src/client/java — Minecraft/OpenGL)"
        RenderPipeline["Render Pipelines (Pass Sequencing)"]
        RenderPasses["Lightweight Passes (PaintPass, GlowPass)"]
        GLSLShaders["GLSL Core Shaders & Uniforms"]
    end

    subgraph "UI Layer (src/client/java — Shared Dock)"
        PanelOrchestrator["Panel Orchestrator (Wires Collaborators)"]
        DockViews["Dockable Collaborator Views"]
    end

    ModelData --> MathEngines
    ModelData --> RenderPipeline
    MathEngines --> RenderPipeline
    RenderPipeline --> RenderPasses
    RenderPasses --> GLSLShaders
    PanelOrchestrator --> DockViews
    DockViews --> ModelData
```

### Reglas de Oro 3.0:
1. **Dominio Puro (Zero MC Imports):** Todos los grafos (`ShapeGraph`, `ScreenGraph`), el solver de cinemática inversa (`InverseKinematicsProcessor`), el motor de físicas (`PhysBoneProcessor`) y las interpolaciones matemáticas **NO deben importar ninguna clase de Minecraft**.
2. **Renderers como Pipelines de Passes:** Ningún renderer debe superar las ~300 líneas ni contener bucles monolíticos. Deben secuenciar pases especializados (`BaseGeometryPass`, `PaintOverlayPass`, `GlowPass`).
3. **Paneles como Orquestadores:** Los paneles (`UIModelPanel`, `UITriggerBlockPanel`) no calculan posiciones ni tamaños de layout; solo montan vistas en el `DockLayout`.
4. **Límites Estrictos de Código:** Clases ≤ 600–800 LOC, Métodos ≤ 150 LOC.
5. **UI / i18n:** Strings con `IKey` / `UIKeys` (p. ej. `en_us`); traducciones a otros idiomas son contribución humana, no DoD obligatorio de paridad multi-idioma por cada cambio.

---

## 5. Hoja de Ruta de Reimplementación por Olas (Roadmap)

```mermaid
gantt
    title Hoja de Ruta de Reimplementación BBS CML 3.0
    dateFormat  YYYY-MM-DD
    section Ola 1: FX & Clips Pantalla
    Screen Clips (Color, Letterbox, Vignette, Grain, Eye) :a1, 2026-10-01, 7d
    HUD Clips (BossBar, Hotbar, Image)                     :a2, after a1, 6d
    section Ola 2: Rigging & Modificadores
    Inverse Kinematics (IK) & LookAt Solvers                :b1, 2026-10-14, 8d
    Paint Masks, Glow Overlays & Illusions                  :b2, after b1, 8d
    section Ola 3: Herramientas de Mundo
    TriggerBlock & Sistema de Disparadores                  :c1, 2026-10-30, 7d
    StructurePicker, BlockPicker & ChromaBlocks             :c2, after c1, 6d
    section Ola 4: Grafos Nodales
    ScreenNodeGraph (Compositor de Pantalla)                :d1, 2026-11-12, 10d
    ShapeNodeGraph (Materiales Procedurales)                :d2, after d1, 12d
    section Ola 5: Model Suite & Multimedia
    UIModelPanel (PhysBone, UV Editor, Eyes, Sneak)         :e1, 2026-12-04, 14d
    VideoClip & RenderQueue Batch Export                    :e2, after e1, 10d
    section Ola 6: Servicios & Picking 3D
    Pixel Color-ID Picking Shaders                          :f1, 2026-12-28, 7d
    Mojang Skin Downloader & Discord RPC                    :f2, after f1, 4d
```

### Resumen de Prioridades:
- **Ola 1 (Impacto Inmediato en Producción Cinemática):**
  - Clips de pantalla esenciales (`ColorClip`, `LetterboxClip`, `VignetteClip`, `GrainClip`, `EyeClip`).
  - Clips de HUD (`ImageClip`, `BossBarClip`, `HotbarClip`).
- **Ola 2 (Expresión de Animación & VFX de Modelos):**
  - Cinemática Inversa (IK) y `LookAt` en `ModelForm`.
  - Capas de renderizado: `PaintSettings`, `GlowSettings`, `Illusion` (Ghost trails).
- **Ola 3 (Herramientas en Mundo):**
  - `TriggerBlock` (disparo de cinemáticas/comandos).
  - `StructurePickerItem`, `BlockPickerItem`, 8 `ChromaBlocks`.
- **Ola 4 (Sistemas Nodales Modulares):**
  - `ScreenNodeClip` con los 18 nodos de post-procesado.
  - `ShapeForm` con los 21 nodos de shaders procedurales.
- **Ola 5 (Suite de Modelado & Video):**
  - `UIModelPanel` (Editor UV interactivo, `PhysBone` de físicas secundarias, editor de ítems).
  - `VideoClip` con decodificación de video y cola de renderizado (`RenderQueue`).
- **Ola 6 (Picking 3D Directo & Servicios):**
  - Shaders de selección precisa por color-ID (`picker_*`).
  - Gestor de skins de Mojang API y Discord Rich Presence.
