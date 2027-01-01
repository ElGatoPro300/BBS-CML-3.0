# CML 2.2 → CML 3.0 Port Roadmap

> **Living checklist** for porting BBS CML Edition **2.2** (Minecraft **1.21.1**, `master`) into **BBS CML 3.0**.
>
> - Spec source: local `BBS-CML-EDITION` @ `829c69741` / GitHub `ElGatoPro300/BBS-CML-EDITION`
> - Target: this repository (3.0 architecture)
> - **Port rule:** match **2.2 behaviour**; keep **3.0 structure**. Prefer existing 3.0 improvements when they already cover the capability (e.g. `EffectsClip`).
> - **Not a code clipboard:** reimplement; do not paste 2.2 monoliths.
> - **Closed 2026-12-14:** every block (A–O) is done; what remains is paused or excluded on purpose (see the ⏸ and ❌ rows). Small in-game checks still open on some rows are handled as bugs when they surface.

**Supersedes / absorbs:** [`docs/architecture/cml2-to-cml3-feature-gap-study.md`](../architecture/cml2-to-cml3-feature-gap-study.md) (historical catalog).

**Related:** [`bbs-3.0-bootstrap-plan.md`](../architecture/bbs-3.0-bootstrap-plan.md), [`code-organization.md`](../architecture/code-organization.md), [`bbs-3.0-modifiers-and-variables.md`](../architecture/bbs-3.0-modifiers-and-variables.md), [`master_color_masks_plan.md`](../architecture/master_color_masks_plan.md), [`model-color-effects-plan.md`](../architecture/model-color-effects-plan.md).

**Audit snapshot:** 2026-12-14 (Block I rows re-checked against the code; 2026-12-11: Block M re-checked against the code; 2026-11-24: Blocks J, B, D, H, K, L and O re-checked against the code; earlier: 2026-11-05; rows re-checked against the code and commits since 2026-10-06; the 2026-10-06 reconstruction is kept in §10 and later progress is in §11; modifiers-first decisions preserved). Completed capabilities below do not imply full parity for an entire legacy subsystem. Re-audit when claiming a block.

### Port decisions (product)

| Decision | Implication for this roadmap |
|----------|------------------------------|
| **Modifiers API lands early** | Block **J** is a near-term foundation, not a late “nice to have”. Addons and new VFX should target the modifier registry / timeline. |
| **Color masks → modifiers** | Paint, glow, color grade / transforms, and related color-mask UX are **not** re-ported as the old 2.2 form-property UI. They become **modifier types** (stackable; apply to form / body part / limb per the modifiers design). |
| **Outline + illusions → modifiers** | Migrate off base-form-only tracks/properties so they can target body parts and limbs via the modifier stack. |
| **Colour modifiers: concrete design** | [`color-modifiers-blueprint.md`](../architecture/color-modifiers-blueprint.md): six types (Grade, Tint, Paint, Glow, Alpha, Mask), masks as the only spatial mechanism, migration of `ColorEffects`, forms in order (Model, Block / Item, Structure, flat, framebuffer). |
| **Color remake plan still useful** | [`master_color_masks_plan.md`](../architecture/master_color_masks_plan.md) keeps its **render / shader / pass order** guidance; ownership + editor surface shift to modifiers. Adjust that doc when implementing (UI/ownership sections), do not discard the pipeline order. |
| **Existing 3.0 model color effects** | [`model-color-effects-plan.md`](../architecture/model-color-effects-plan.md) / `ColorEffects` may remain transitional or fold into modifier types — decide at claim time for **J**/**B**, do not double-ship forever. |

---

## 1. How to use this document

### 1.1 Status icons

| Icon | Status | Meaning |
|------|--------|---------|
| 🔳 | **Missing** | Not usable in 3.0 for 2.2 parity |
| ⏸ | **Paused** | Left for later on purpose; nothing started |
| 🟨 | **Partial** | Present but incomplete vs 2.2 (fewer buttons, fixed layout, missing settings, etc.) |
| ✅ | **Done** | 2.2 behaviour covered (or covered by an intentional 3.0 improvement) |
| ❌ | **Excluded** | Will not be ported (see §2) |

One row ≈ one user-facing feature (or a very small family). If it is not fully usable in-game, keep 🔳 or 🟨.

### 1.2 Multi-developer workflow

1. Claim a **§4 block** that is still open (`port(<block-id>): …` in PR/issue).
2. Follow FEATURE-RULES (plan before code for non-trivial work).
3. Flip row icons in the **same PR** that lands the work.
4. Mark the block header ✅ only when every row in that block is ✅ (or consciously 🟨 with agreement).

**§4 blocks** are parallelizable. **§5 phases** are a solo/release order when dependencies matter.

### 1.3 Definition of done (per feature)

- Matches 2.2 user workflow (math, UX, persistence) unless a documented 3.0 improvement replaces it.
- Domain/Adapter + orchestrator patterns; no god-file paste.
- `IKey` / `UIKeys`; `Value` for persistent data.
- Manual check via `./gradlew runClient` (shaders on/off if rendering).

---

## 2. Explicit exclusions

| Status | Feature | 2.2 refs | Reason |
|--------|---------|----------|--------|
| ❌ | ShapeForm (+ material/shape node graph) | `ShapeForm`, `forms/forms/shape/` | Deferred |
| ❌ | ScreenNodeClip (+ screen node graph editor) | `ScreenNodeClip`, screen node UI | Deferred |
| ❌ | Screen graph node types | `ui/framework/elements/nodes/` | Same as ScreenNodeClip |
| ❌ | Debug panel (sandbox) | `UIDebugPanel` | Not needed for now (decision 2026-12-14): a developer tool of about 675 lines |

Add new exclusions here when agreed.

---

## 3. Dependency overview

```mermaid
flowchart TB
  subgraph foundations [Foundations]
    Shell[Dashboard / dock / film shell]
    Values[Values / undo]
    CoreForms[Core forms]
    CoreCam[Camera + modifier clips]
    J[J Modifiers / variables API]
  end

  subgraph parallel [Parallel blocks]
    K[K Film chrome / toolbars]
    O[O Film editor UX settings]
    N[N Replay recording UX]
    M[M Form editor UX]
    A[A World tools]
    C[C HUD clips]
    D[D Extra forms]
    E[E Action gaps]
    F[F Model-block parity]
    G[G Integrations]
    H[H Productivity]
    L[L Shell extras]
  end

  subgraph afterModifiers [Needs modifiers API]
    B[B Form VFX as modifier types]
    I[I Model suite / IK / PhysBone]
  end

  foundations --> parallel
  foundations --> afterModifiers
  CoreForms --> D
  CoreForms --> M
  CoreForms --> I
  Shell --> K
  Shell --> O
  Shell --> N
  Shell --> H
  J --> B
```

---

## 4. Parallel workstreams (claimable blocks)

### ✅ Block A — World tools & blocks (trigger block paused)

| Status | Feature | 2.2 refs | 3.0 notes |
|--------|---------|----------|-----------|
| ✅ | Chroma blocks (8 colours) | `CHROMA_*` | Present |
| ⏸ | Trigger block + entity | `TriggerBlock`, `TriggerBlockEntity` | Paused on purpose (few people use it); nothing started. 2.2 has about 2,600 lines (block 203, entity 308, UI 2,100) |
| ⏸ | Trigger block UI (panel, list, editor, overlay, renderer, keys) | `ui/triggers/*` | Paused with the trigger block; the 1,179 line panel would have to be split when it is taken up |
| ⏸ | Trigger block panel layout preference | `triggerBlockPanelLayout` | Paused with the trigger block |
| ✅ | Structure picker item + client + history + renderer | `StructurePickerItem`, `StructurePickerClient`, … | **Ported reduced, by decision of the team** (2.2 has 11 modes and about 5,950 lines; 3.0 about 1,500 in small classes under `client/structurepicker`). Two tools: **Box** (two right clicks on two corners, no plane or depth steps) and **Block** (hold right click and paint blocks); several regions at once, left click marks a region (Shift adds), `Delete` or the panel removes the marked ones, a *subtract* switch takes a box or a stroke out of the regions, and the box that is marked on its own gets the 2.2 gizmo: a cube on each corner (click one to make it the pivot) and three axis knobs on the opposite corner that scale the box away from the pivot. Actions work on the integrated server, so they are for single player: import to a model block (`StructureForm`, saved in the world structures as `minecraft:pick_<time>`), import to the open film, and break (model blocks are never broken). **Not ported:** rectangle, circle, sphere, triangle, cone, cylinder, same-block and brush modes, erase mode, click on air, plane inference, the place / save / browse structures library (a separate feature, left out for now) and the region merger. **Undo / redo** (`StructurePickerHistory`, 32 steps; `Ctrl+Z`, `Ctrl+Y` or `Ctrl+Shift+Z` with the tool in hand, and two buttons in the panel): every change to the regions (draw, paint, subtract, delete, clear, one gizmo drag as one step) and the actions on the world (break, restoring the blocks with their block entities; import to a model block; import to the film). The `Delete` and undo keys are fixed, not keybinds. In-game check pending |
| ✅ | Structure picker UI panel | `UIStructurePickerPanel` | Ported reduced (`UIStructurePickerPanel`, opened with sneak + right click): tool, subtract, apply to selected or all regions, model block, film, delete selected regions, clear, break, and the two reaches. Texts in the 22 languages (2.2's for most, Azerbaijani, Hebrew, Spanish and Persian ones written here, and the reach comments rewritten because click on air does not exist here; to be reviewed) |
| ✅ | Structure picker reach prefs | `structurePickerReach*` | `structure_picker.reach` (50) and `reach_extended` (200, while holding Ctrl), also in the panel |
| ✅ | Block picker item + mode overlay | `BlockPickerItem`, `UIBlockPickerModeOverlayPanel` | Ported (item, `BlockPickerMode`, `BlockPickerClient`, `UIBlockPickerModeOverlayPanel`, art from 2.2). Used on a block it turns it into a model block that shows it as a `BlockForm`, with the data of its block entity. 3.0's model blocks have no name, hitbox or hardness properties, so only the form is set. **2.2 never wired the mode:** its client class and overlay were not called from anywhere and the import to the open film was dead code. Here it works: sneak + use in the air opens the panel; in the import mode a use on a block adds a replay with that block to the open film (`ReplayListActions.importForm`) instead, and the client tells the server its mode (`SERVER_BLOCK_PICKER_MODE`, `BlockPickerModes`) so the server does not also convert the block. In-game check pending |
| ✅ | Block picker default mode setting | `blockPickerDefaultMode` | `block_picker_default_mode` (replays settings; 0 model block, 1 import to film), read when the client starts and when it changes. Texts in the 22 languages (Azerbaijani and Hebrew written here, to be reviewed) |
| ✅ | Mob killer item | `MobKillerItem` | Ported (item, creative tab, art copied from 2.2, names in the 22 languages): a wood sword that kills anything but a player in one hit. 2.2 also feeds it to the film attack clips (`AttackDamage`, a damage of 1000000 recorded and played back as a kill); 3.0 has its own combat recording in `ActionPlayer`, so that link is not ported and a hit recorded with it stores what the sword does as a plain wood sword. In-game check pending |
| ✅ | Gun item + properties | `GunItem`, `GunProperties` | Present |
| ✅ | Model block (core) | `ModelBlock` | Present |

### ✅ Block B — Form VFX as modifier types (+ remaining bundles)

**Do not** re-port 2.2 paint/glow/color-transform form panels as the primary surface. Implement visual parity via **modifier types** on Block **J** (stackable; form / body part / limb). Use [`master_color_masks_plan.md`](../architecture/master_color_masks_plan.md) for **pass / shader / Iris** order; editor chrome lives on the modifiers UI.

| Status | Feature | 2.2 refs | 3.0 notes |
|--------|---------|----------|-----------|
| ✅ | **Paint** mask modifier type (+ render adapters) | `PaintSettings`, `PaintMaskShape`, paint shaders | `ColorPaintModifierType` (+ luminous); [color-modifiers-blueprint.md](../architecture/color-modifiers-blueprint.md) C0–C10 ✅; in-game verification pending |
| ✅ | **Glow** modifier type (+ render adapters) | `GlowSettings`, glow shaders | `ColorGlowModifierType`, same blueprint |
| ✅ | **Color grade / tint / transforms** modifier type(s) | color transform / BCHSS / spatial tint | `ColorGrade` / `ColorTint` / `ColorAlpha` / `ColorMask` types; `color_effects` migrated (C6) |
| ⏸ | **Illusion / afterimages** modifier type | `Illusion` | Paused on purpose: 2.2's illusions have about 30 options (spread, directions, per-copy textures, real illusions, gradual transform, delay, disintegration, glow, a second overlay layer, `FormIllusionRenderer` of 712 lines) and many users find that too complex. A simpler design is wanted, to be made later; nothing started. When it is taken up it goes through **J** (not as a base-form-only track) |
| ✅ | **Outline** modifier type | outline tracks / `UIFormOutlineControls` | `OutlineModifierType` + `OutlineGeometryModifierType`; see Block **O** outline row and [outline-modifier-blueprint.md](../architecture/outline-modifier-blueprint.md) |
| ✅ | Shake / structure-light / texture-blend settings | `ShakeSettings`, `StructureLightSettings`, `TextureBlend` | Audited: shake is `ShakeModifierType`; structure light is the same data as the `emit_light` and `light_intensity` properties that `BlockForm` and `StructureForm` already have (2.2's unified `structure_light` value only duplicates them); texture blend lives in the modifiers (Texture Transition), and the pose migrator archives the old `texture_blend` field |
| ✅ | Replay shadow settings (X / Z width, offsets, opacity property, compound keyframe type + editor) | `ShadowSettings`, `Replay.shadow*`, `ShadowSettingsKeyframeFactory` | Ported with separate tracks instead of 2.2's compound type: replay properties `shadow_size_z`, `shadow_opacity` and `shadow_offset_x/y/z`, with float tracks of the same names (the groups' tracks go over the replay's, as for the size), edited in the Shadow section of the replay properties panel; the shadow draws as an ellipse by scaling the vanilla blob, the X / Z offsets move the ground that is sampled and Y lifts it. Replays saved before it follow the X width for Z. The film converter (`ShadowTrackMigrator`) splits 2.2's `shadow_settings` track into the float tracks. Not ported: the compound keyframe editor (each value is edited as its own track) and the unused `UIReplaysOverlayPanel`. Mob and orb captures set both widths. Texts in en_us and es_es only. In-game verification pending |
| ✅ | Form lighting: fixed light level mode + editor | `LightingSettings`, `FormLighting`, `LightingSettingsKeyframeFactory` | Ported with a simpler 3.0 design: three form properties instead of 2.2's compound track type, `light_fixed`, `light_level` (0-15) and `light_truncate`, each animatable with the normal track editors (the fixed mode and whole levels hold until the next keyframe) and edited in the General panel of the form editor; `FormRenderer` draws the form at that level, ignoring the world light (`FormLightingRender.packFixedLevel`: whole levels or the continuous light map range). Unlike 2.2 there is no separate keyframe editor, and the whole levels switch applies from the left keyframe instead of needing both ends. The film converter (`LightingMigrator`) turns 2.2's `lighting_v2` values and `lighting_brightness` / `lighting_settings` tracks into the 3.0 meaning and builds the three new tracks from a settings track that uses the fixed mode (checked with plain Java data; 14 films in the 2.2 run folders carry no `lighting_v2`). Texts in en_us and es_es only. In-game verification pending |
| ✅ | EffectTransform (spatial mask volume: offset / scale / rotate / pivot / shape) | `EffectTransform`, `EffectTransformMath` | In 2.2 it is the local transform of paint / colour / glow masks, not bone motion (the gap study mislabelled it). Covered by `ColorMaskModifierType` (box / ellipsoid / triangle / texture, FORM / MODEL / WORLD spaces); see [color-modifiers-blueprint.md](../architecture/color-modifiers-blueprint.md) |
| ✅ | Anchor utility helpers parity | `Anchor` utils | Compared: 3.0's `Anchor` has more than 2.2's (`world`, `instant`, an offset matrix, the previous anchor for blending). 2.2's `hasSameTarget` is not ported on purpose: 3.0's `AnchorKeyframeFactory` blends with the previous anchor instead of comparing targets, and `MountLink` keeps its own `hasSameTarget` |
| ✅ | Legacy form paint / color / outline **widgets** (2.2) | `UIFormPaintTransform`, `UIFormColor`*, `UIFormOutlineControls` | Not ported on purpose, as decided: the Paint, Glow, Color and Outline modifier types above replace them. No thin adapters were needed |
| ✅ | Multiple stacked color-mask modifiers on one target | — | Delivered by the modifiers stack plus Color Mask targeting (C2/C2c) |

### ✅ Block C — HUD & media timeline clips

| Status | Feature | 2.2 refs | 3.0 notes |
|--------|---------|----------|-----------|
| ✅ | Audio clip | `AudioClip` | Present |
| ✅ | Subtitle clip | `SubtitleClip` | Present |
| ✅ | Curve clip | `CurveClip` | Present |
| ✅ | Image clip | `ImageClip` | Present |
| ✅ | Video clip | `VideoClip` | Present |
| ✅ | BossBar clip (+ renderer) | `BossBarClip`, `BossBarRenderer`, `UIBossBarClip` | Authored HUD with vanilla palettes/segments, text, transforms, animated properties and shared overlay composition; [documentation](../BOSS_BAR_CLIP.md) |
| ✅ | Hotbar clip (+ renderer) | `HotbarClip`, `UIHotbarRenderer` | Rebuilt as an animated HUD clip: inventory, stats, replay source, vanilla animations, overlay gizmo and compact editor (`4e94f1c`, `ee270b1`) |
| ✅ | EffectsClip (3.0 consolidated screen FX) | — / `EffectsClip` | 3.0 improvement covering many 2.2 discrete FX |
| ❌ | ScreenNodeClip | `ScreenNodeClip` | Excluded |
| ✅ | Discrete Color / Vignette / Letterbox / Grain / Eye / Cinematic clips | 2.2 screen package | Intentional 3.0 improvement: `EffectsClip` replaces the separate clip types, and `ScreenEffectsConsolidator` converts 2.2 clips into effect channels keeping each range, layer and envelope (overlaps included). Field-by-field check of every 2.2 effect against the channels not done |
| ✅ | Film audio recorder (OpenAL) | `OpenALRecorder`, `UIAudioRecorder` | Present |
| ✅ | Screenplay audio player | `UIAudioPlayer` | Parity checked (see Block K): 2.2 only has `UIAudioPlayer` there, and 3.0's is the same plus a null guard |

### ✅ Block D — Extra forms (non-shape)

| Status | Feature | 2.2 refs | 3.0 notes |
|--------|---------|----------|-----------|
| ✅ | Billboard / Label / Model / Particle / Extruded / Block / Item / Anchor / Mob / VanillaParticle / Trail / Framebuffer / Structure | form registry | Present (deep options often 🟨) |
| ✅ | VideoForm (+ `UIVideoForm` / panel) | `VideoForm` | World-space playback implemented; positional audio deferred ([plan](video-form-plan.md)) |
| ✅ | FluidForm + fluid sim (+ UI) | `FluidForm`, `UIFluidForm*` | `FluidForm`, `FluidFormRenderer`, `renderers/fluid/*`, `UIFluidForm` / `UIFluidFormPanel`; in-game verification pending |
| ✅ | LightForm (+ UI) | `LightForm`, `UILightForm*` | Ported: form `bbs:light` (`enabled`, `level` 0-15), form picker icon, editor panel, and a model block holding it emits that light. Held by an actor, a gun projectile or a morphed player it lights up through the optional LambDynLights integration (current entity light source API with a custom `FormEntityLuminance`, `lambdynlights:initializer` entrypoint, only loaded when that mod is present; the API and SpruceUI are `modCompileOnly`, the mod is `modLocalRuntime`, with the 2.2 settings screen mixin for the missing PrideLib crash). In-game verification pending |
| ❌ | ShapeForm | `ShapeForm` | Excluded |

### ✅ Block E — Action clip gaps

| Status | Feature | 2.2 refs | 3.0 notes |
|--------|---------|----------|-----------|
| ✅ | Chat / Command | present both | Done |
| ✅ | Place / Interact / Break block | present both | Done |
| ✅ | Use item / Use block item / Drop item | present both | Done |
| ✅ | Attack / Damage / Swipe | present both | Done |
| ✅ | Close container | `CloseContainerActionClip` | Ported (`bbs:close_container`, in the blocks tab of the clip menu, with its panel): closes the chest that an interaction of the replay opened, with the lid and the sound, and optionally puts a block state (for a furnace, which changes while it is open). Recording: the server mixin remembers the chest or furnace a player opens and records the clip when the screen is closed. Playback: a recorded interaction with a chest now opens it with the lid and the sound, as in 2.2, and the film closes it when it stops. In-game verification pending |
| ✅ | Mob death | `MobDeathActionClip` | Ported (`bbs:mob_death`, in the clip menu of the actions track): a client clip that plays the 20-particle poof of a mob that disappears after dying, at the tick of the clip over the middle of the body; its panel has no fields. Not ported yet: 2.2 also lets only this clip run once the entity is dead (needs a death time on the entity, with the death capture, phase MC4 of [mob-capture-blueprint.md](../architecture/mob-capture-blueprint.md)); in-game verification pending |
| ✅ | Projectile attack vs 3.0 `ProjectileActionClip` | `ProjectileAttackActionClip` | Compared: 2.2's clip is an empty subclass of the attack clip that only tells the mob capture's projectile hits apart. 3.0's mob capture records those hits as plain attack or damage clips (and none when the projectile is in the film, which hurts by itself), so no separate clip is ported, by decision. `ProjectileActionClip` is a different feature (recorded launches) and stays |
| ✅ | 3.0-only extras to keep | `SpawnEntity`, `Sound`, `ItemPickup`, `InteractEntity` | Keep |

### ✅ Block F — Model block editor parity

| Status | Feature | 2.2 refs | 3.0 notes |
|--------|---------|----------|-----------|
| ✅ | Select / edit form + world transform + gizmo | `UIModelBlockPanel` | Present |
| ✅ | Undo / redo for properties | 2.2 capture / 3.0 `ModelBlockUndoHandler` | Present |
| ✅ | Hitbox toggle | `ModelProperties.hitbox` | Ported: model block property `hitbox` (toggle in the panel, undo). With it on, the block collides: solid structure voxels, else the form hitbox box, else the full cube; with it off the block has no collision. The block picker turns it on. In-game verification pending |
| ✅ | Chroma sky | `chromaSky` | Ported: model block property `chroma_sky` (saved with the block, toggle in the model block panel with undo); the block is still drawn while chroma sky hides the terrain. In-game verification pending |
| ✅ | Local lighting + light level | `localLighting`, `lightLevel` | Ported: `local_lighting` (on by default) picks where the form samples world light; `light_level` (0-15) is the `light_level` block state that makes the block emit light, kept in step by a server tick, and a block form that emits light overrides it. In-game verification pending |
| ✅ | Hardness | `hardness` | Ported: property 0-50 with a panel slider; like 2.2 it is stored only (the block picker copies it from the replaced block) |
| ✅ | Equipment: main/off hand + armor slots | item stacks on properties | Present (`ModelProperties` equipment, editor "Equipment" section; not yet verified in game) — see [armor-heads-iris-port-blueprint.md](../architecture/armor-heads-iris-port-blueprint.md) |
| ✅ | Item transform editor menu (FP / TP / inventory) | `UIModelBlockEditorMenu` | Audited against 2.2: same sections (default, third person, first person, inventory, and the gun sections for gun items), forms, transforms, gun copy/paste, section memory, editor cycling (shift reverses) and transform send on close. 3.0 goes further with a live item preview and a gizmo (`UIItemEditorPreview`, `ItemEditorGizmo`). In-game verification pending |
| ✅ | G / S / R viewport hotkeys | transform gesture | Audited: 2.2 only had the hotkeys of the panel transform; 3.0 keeps them and adds viewport hotkeys (G / S / R start the gesture whenever the gizmo is usable, with the lock and permission checks), plus the same hotkeys in the item editor transforms. In-game verification pending |
| ✅ | Model-block panel layout preference | `modelBlockPanelLayout` | Adapted to the 3.0 sidebar: the sidebar width and the outliner/inspector split are saved in the hidden `panel_layout` setting. The floating dock cards of 2.2 do not exist in 3.0 |
| ✅ | Model-block categories panel toggle | `modelBlockCategoriesPanelEnabled` | The setting is in (`categories_panel_enabled`, model blocks settings, off by default) and it shows the bone categories of the pose editor (see the bone categories manager row of Block **M**) |
| ✅ | Model-block animation-state distance | `modelBlockAnimationStateDistance` | Ported: setting `model_blocks.distance` (64 blocks by default) used by `/bbs model_block play_state` (3.0 had a fixed 8 blocks) |
| ✅ | Model-block camera helpers | `ui/model_blocks/camera/*` | Confirmed: `ImmersiveModelBlockCameraController` is the only 2.2 helper and 3.0 has it, rewired to the renderer |

### ✅ Block G — Integrations & services

| Status | Feature | 2.2 refs | 3.0 notes |
|--------|---------|----------|-----------|
| ✅ | Mojang skin download | `MojangApiClient`, `SkinManager` | Ported as `/bbs getskin name <player>` and `/bbs getskin url <link> <name>` (`SkinCommands` in `commands`, same permission level as the other BBS commands): the skin is downloaded off the server thread, saved in `models/playerskins/<name>.png` and sent to every player (`ServerNetwork.CLIENT_SKIN`) so their forms can use it. Hardened against 2.2: the player name is checked before the Mojang request, only http(s) addresses, a PNG of at most 256 KiB, and the name is checked as a file name on the server and on the client (a packet cannot write outside the skins folder). 3.0's `PlayerCaptureForms` already fetches the skin of a captured player by itself. The three texts of the command are in the 22 languages (from 2.2). In-game check pending |
| ✅ | Discord Rich Presence | `discord/*` + settings | Ported (`DiscordIpcClient`, `DiscordPresenceManager`; hooked in `BBSModClient`, `UIScreen` and `ClientSettingsBootstrap`) with settings `discord_presence` and `discord_application_id` in the appearance settings. **Off by default** (it was on in 2.2) and it needs the ID of a Discord application the user sets (no ID is shipped). It shows the panel that is open in the language of the game; it can send the name of the open film (as 2.2 did) under its own setting, `discord_show_film_name` (on by default, only has an effect while the presence is on). Texts in the 22 languages; Azerbaijani and Hebrew written here (to be reviewed). In-game check pending |

### ✅ Block H — Productivity / workflow (cross-world films paused)

| Status | Feature | 2.2 refs | 3.0 notes |
|--------|---------|----------|-----------|
| ✅ | Render queue overlay + list | `UIRenderQueueOverlayPanel`, `UIRenderQueueList`, `UIFilmPickerOverlayPanel` | Ported (`RenderQueue` domain, `FilmRenderQueueRunner`, overlay, list, picker); in-game verification pending; see "Render queue analysis" below Block K |
| ⏸ | Cross-world film scanner / loader / browser | `CrossWorldFilm*`, `UIWorldFilmsBrowserPanel` | Paused on purpose with the world films browser (Block K): only the domain `WorldFilmScanner` exists, used by the CML 2 converter |
| ⏸ | World list grid (cross-world chrome) | `UIWorldListGrid` | Paused with the cross-world films browser, which is the only thing that uses it |
| ✅ | Project zip / asset pack import-export / home DnD | home flows | Project export and import are in: `FilmProjectArchive` (+ `ProjectImport`, `ProjectDependencies`), `FilmProjectActions` from the film menu, and `FilmProjectImporter` takes a `.bbsproject` dropped on the window. Audited 2026-12-14 in code, not played. Since 2026-12-26 it also carries structures (assets and world), fonts, the models of keyframes and the PBR and animation files of textures, and names what is missing (FP series, `docs/architecture/film-project-completeness-blueprint.md`); the round trip of the references is checked by `check_film_project.py`, the structures of the world and the notice only compile |
| ✅ | Actor mode / onion / first-person film control | actor docs, `FilmActorControl` | The five actor preferences of 2.2 (paused animations, run in place, swipe loop, damage flash, damage animation) and the onion skin value are all in `BBSSettings` (the actor ones as `replayActor*`). Audited 2026-12-14 in code; the earlier work is in `4fde5c2`, `079aec8`, `5dcb313` |
| ✅ | Texture manager / painter / pixels undo | `ui/dashboard/textures/*` | Native editor with layers, frames, palette, brush, selection and clipboard, history, resize (with a centre anchor), crop, flip, rotate, grayscale, invert, alpha lock and mirror X / Y (`ui/textures/*`, `ui/dashboard/textures/*`, `textures/*`). **Ported 2026-12-14 from the audit (reviewed in code, not played yet):** the shading tool (left dodges, right burns), the noise tool, the pixel-perfect mode, the filled rectangle and ellipse, rotate counter-clockwise and 180, brightness and contrast (`UIAdjustColorsOverlayPanel`), copy the pixel last under the cursor as hex, palette presets, import from and export to the clipboard, the blend modes overlay, add, darken and lighten, and one reference image laid over the canvas (picked from the texture picker, with its own opacity). Palette extraction from the texture and the favourites were already in. **Not carried over on purpose:** the 2.2 reference images as extra editors side by side (3.0 has tabs of documents instead) |
| ✅ | Texture inline color picker | `UITextureInlineColorPicker` | Covered by `UITextureColorPanel`, which holds a full `UIColorPicker` with the favourites of the colour widget; the 2.2 class only fitted the same picker into a side panel |
| ✅ | Adjust colors overlay (texture / banner) | `UIAdjustColorsOverlayPanel` | `UIAdjustColorsOverlayPanel` (brightness and contrast, from the texture editor menu); the banner variant of 2.2 is not part of the texture editor |
| ✅ | Utility overlay + language editor hooks | `ui/utility/*` | Present |
| ✅ | Audio editor panel | `UIAudioEditor`, `UIAudioEditorPanel` | Present |
| ✅ | Morphing panel (+ immersive camera) | `UIMorphingPanel` | Present |
| ✅ | Entity selectors overlay | `ui/selectors/*` | Present |
| ✅ | Undo history overlay | `UIUndoHistoryOverlay` | Present |
| ✅ | Notifications framework | `UINotifications` | Present |
| ✅ | World properties overlay (time / weather / mobs / gamma) | `UIWorldPropertiesOverlayPanel` | The World menu covers time, weather, mobs, gamma and now the sun path rotation (a submenu of eight steps from -135 to 180 degrees, the current one checked; any other value is the world setting of the same name). The overlay itself is not needed. Reviewed in code, not played yet |
| ✅ | World dropdown menu (2.2 main-menu World button) | `UIWorldDropdownMenu` | Reimplemented as cascading World menu with controls adapter and state-aware entries (`ac95787`) |
| ❌ | Debug panel | `UIDebugPanel` | Excluded (see §2): not needed for now, a developer tool |
| ✅ | About overlay | `UIAboutOverlayPanel` | Online About overlay backed by CML-NEWS (`9694ab967`), opened from `UIDashboard` / menu |
| ✅ | Graph panel / canvas (dashboard utils) | `UIGraphPanel`, `UIGraphCanvas` | `UIGraphPanel` is in 3.0 but not registered; 2.2 registered it as a hidden panel too (`registerHiddenPanel`), so no user ever reached it |

### ✅ Block I — Model suite & procedural rig

| Status | Feature | 2.2 refs | 3.0 notes |
|--------|---------|----------|-----------|
| ✅ | `UIModelPanel` orchestrator | `ui/model/UIModelPanel` | Reimplemented as `UIModelSettingsPanel` + `ModelSettingsDock` (shared dock, menubar controls, recents) in `71cd678e`, `a2c41ebf`; parity audited 2026-12-14 by reading the code. **Covered by the shared dashboard:** list and mosaic views, document tabs, recents, open, reload (utility overlay), save with history. **Models are made, renamed and removed from the home and from the open window (2026-12-14, reviewed in code, not played yet):** `ModelSettingsRepository` makes a native model (`NativeModelTemplate`: a root bone holding a 4x4x4 cube), renames and removes model folders and folders of models through `ModelFolders`, and lists empty folders; `ModelManager.forget` / `forgetFolder` let go of what was loaded, since the watch dog does not follow a renamed folder; the panel re-keys what it keeps by id (`onDataRenamed`, `onDataFolderRenamed`, `onDataRemoved`, `onDataFolderRemoved`). Same as 2.2, references to the old id (forms, films, model blocks) are not rewritten. Rules: only folders of the assets folder; a model that holds other models is left alone; a folder is only removed when empty; while connected to a server that shares models only a model that stays on this computer can be renamed or removed (the existing request-delete menu covers the rest). `ContentType` now splits `canCreate`, `canModify` and `canDuplicate`: duplicating and pasting stay off for models, since they copy the settings and not the folder |
| ✅ | Geometry / parts / general sections | `UIModelGeometryPanel`, … | Native geometry editor with bones, hierarchy tree (drag and drop), transform and viewport: `UIModelGeometryEditor`, `UIModelGeometryTree`, `UIModelGeometryTransform`, `UIModelSettingsGeneral` (`8da57800`, `13f7d62c`). **Ported 2026-12-14 (reviewed in code, not played yet):** flip in X, duplicate and mirror in X, the pivot shortcuts (centre, bottom centre, reset, centre a bone on its cubes) in the geometry context menu through `ModelGeometryMirror` / `ModelGeometryCommands`, and the viewport render modes (textured, wireframe, x-ray) in the tools menu; then focus on the selection (tools and context menu), copy / paste of bones and cubes (`ModelGeometryClipboard`, kept across models), the cube mirror switch (box UV laid out mirrored, `ModelGeometryMirror.setBoxMirror`) and the outliner search (keeps the parents of a match; a bone shows when it or a bone below it matches). **Last two audit gaps closed 2026-12-14:** the coordinate space is the shared `TransformSpace` (parent, local, global, view, world: wider than the local / global of 2.2), now picked from the tools menu through `UIPropTransform.setSpace` and honoured by where the gizmo sits; gizmo snapping (position grid 1 to 1/16 px and angle steps 15 to 90 degrees, on / off, Shift inverts it) is applied when the drag is written to the model. The UV box button keeps the place and the reading of the box, as in 2.2. Nothing from the audit is missing now; reviewed in code, not played yet. Present: add bone / cube, tree with drag and drop, reparent, rename, duplicate, remove, hide, lock, translate / rotate / scale / pivot fields, inflate, undo / redo. The 2.2 IK locator button belongs to the IK panel, which is closed |
| ✅ | UV editor | `UIModelUVEditor` | Native UV workspace `UIModelGeometryUV` with compact geometry toolbars (`8da57800`, `ee8c7fbc`); parity not audited. Audited 2026-12-14: box UV toggle, per-face selection by direction, rotate, flip both ways, pixel-snapped move and corner resize, fit view and texture picking are all in; no 2.2 function is missing |
| ✅ | PhysBone runtime + panel | `cubic/physics/*`, `UIModelPhysBonePanel` | Runtime (`cubic/physics/*`: `ChainSolver`, `ModelPhysicsCache`, …) and the form Physics tab are in (`d3e16a2a`); the standalone model-suite panel is not ported on purpose (decision 2026-12-14): the physics of 3.0 come from the bbs-fs system and live in the Physics tab of the form editor, where every per-bone setting is edited |
| ✅ | IK solver / chains + panel | `cubic/ik/*`, `UIModelIKPanel` | Runtime (`cubic/ik/*`: `IKRig`, `ClassicLimbSolver`, `ModelIKApplier`, …), form IK tab and IK controls for player models are in (`d3e16a2a`, `598f3234`); the standalone model-suite panel is not **Panel not to be ported:** in 2.2 the IK panel was hidden because it did not work well and used a system different from the current one; the form IK tab already covers it. Do not add it to the form editor model view (decision 2026-12-14: closed, not a pending item) |
| ✅ | ModelForm IK / physics **form panels** (3.0 early peel) | — / `UIModelIKFormPanel`, `UIModelPhysicsFormPanel` | Both Form Editor tabs are enabled (`BBSFeatures.MODEL_FORM_IK_UI` and `MODEL_FORM_PHYSICS_UI` are `true`; restored in `d3e16a2a`) — see [`form-editor-dual-sidebar-plan.md`](form-editor-dual-sidebar-plan.md) |
| ✅ | LookAt / eyes sections | `UIModelLookAtSection`, … | `UIModelSettingsGeneral`: look-at section with a bone picker (with a none entry), pitch and head limit (the 2.2 section only had the picker); in-game check pending |
| ✅ | Sneak / hands / armor / items / first-person transform editors | various `UIModel*Section` / `*TransformEditor` | Armor, held items and first-person hands were already in the Equipment tab (`UIModelEquipment` + `UIModelAttachmentEditor`: bone picker and transform, with the first-person preview). The sneaking pose picker (saved poses, copy / paste) was missing and is now a section of `UIModelSettingsGeneral` (2026-12-14); the pose is applied by `VanillaPlayerAnimator` under the vanilla sneak pose (fixed in the last review: only the unused base animator applied it). Reviewed in code, not played yet |
| ✅ | Gecko animations section | `UIModelGeckoAnimationsSection`, `cubic/animation/gecko/*` | Runtime and section landed (2026-12-14). Runtime: `cubic/animation/gecko/*` (config stored in `ActionsConfig` under `gecko_animations`, same data keys as 2.2; one `GeckoLimbService` for Cubic and BOBJ bones through `RigBone`; applied by `VanillaPlayerAnimator` after the vanilla pose, before `base_post`). UI: `UIModelGecko` inside the Animations tab of the model settings (enabled, transition speed, preview wheel speed, bone picker, swinging / swiping / look X / look Y / idle / invert / wheel with axis and speed). Not carried over on purpose: the event bus (2.2 had no listener) and the JavaScript string (2.2 only wrote a constant); it only runs on models with the procedural flag, as in 2.2 (the section is shown for every model). Reviewed twice in code, not played yet (wheel in the preview, a film with a moving actor) |
| ✅ | Constraints panel | `UIModelConstraintsPanel` | **Since 2027-01-01 the limits are the constraint Limit Rotation** ([constraint-modifiers-blueprint.md](../architecture/constraint-modifiers-blueprint.md), CN6), and old data is migrated when it loads. Before that: the 2.2 panel is **not** ported: it is replaced by the per-bone constraints of [bbs-fs](https://github.com/Wemppy4/bbs-fs) (2026-12-14). `FormBone.constraints` (`BoneConstraint`: per-axis switch and min / max in degrees), `ModelConstraintsRuntime` as the last pose stage (after FK, IK and physics; clamps the evaluated rotation, so a solved pose survives) hooked in `ModelFormWorldDraw` and `ModelFormUiPreview`, and the `UIModelConstraintsFormPanel` tab of the form editor with presets (`ModelConstraintsManager`). `JointDoF` stays the freedom of the IK and physics solvers; the two limits are independent. Film track: the `constraints` property of `ModelForm` (`ValueBoneConstraints`, a `BoneConstraints` map keyed by bone) forwards each entry to the bone's runtime `constraints`, as `ik` does, and `UIBoneConstraintsKeyframeFactory` edits one bone at a time (any bone of the model); a bone the keyframe does not mention keeps its own setting, and to release a limit inside a keyframe keep the axis switch on with the full ±180 range (an all-neutral entry is not stored). Not ported on purpose: the bbs-fs `RenderFrame` memo (optimisation only). Reviewed three times in code, not played yet (track in a film, shaders, a BOBJ rig) |
| ✅ | Procedural item-use poses | `ProceduralItemUsePoses` | `ItemUsePoses` / `ItemUseArms` under `cubic/animation`; in-game verification pending — see [procedural-poses-and-soft-armor-blueprint.md](../architecture/procedural-poses-and-soft-armor-blueprint.md) |
| ✅ | Morphing camera helpers (model package) | `ui/morphing/camera/*` | `ImmersiveMorphingCameraController` is ported and driven by `MorphPreviewSession` |

### ✅ Block J — Modifiers & variables timelines (**priority foundation**) (illusion paused)

Land the registry + form defaults + replay/state keyframes **early**. Later VFX (Block **B**) and addon work should plug into this API instead of new one-off form properties.

| Status | Feature | Docs / 2.2 | 3.0 notes |
|--------|---------|------------|-----------|
| ✅ | Modifier registry + descriptors (Domain + Client) | `bbs-3.0-modifiers-and-variables.md`, `modifiers-core-blueprint.md`, `how-to-modifier.md`, [`modifiers-implementation-phases.md`](modifiers-implementation-phases.md) | `BuiltInModifierTypes`: Shake, Variables, Trail, Array, Outline(+Geometry), Color ×6, Glint, Step, Overlay ×3, Math, Replace |
| ✅ | Form modifier stack (slots + static defaults) + form-editor subsection | same | Phases through 4l (sequential composition) landed |
| ✅ | Replay modifier keyframes timeline (film) | same | Replay tracks, ownership transfer and playback (phases 3h–4l) |
| ✅ | Animation-state modifier keyframes (non-film path) | same | `AnimationState` persists `modifierKeyframes` + `contextModifiers`; `StatePlayer` and `FormEditorStatesController` apply them at runtime (`ModifierKeyframeContext.ANIMATION_STATE`); state timeline in `UIAnimationStateEditor`, promote / demote in `ModifierOwnershipUi`; in-game check pending |
| ✅ | Variables tracks (film-global / replay-local) | [variables-timeline-blueprint.md](../architecture/variables-timeline-blueprint.md) | VT0–VT8 ✅ (incl. animation-state locals); in-game checklist pending |
| ✅ | Target scopes: form / body part / limb | same | `ModifierScope` / `LimbTarget`, form tree + limb selector (Ph0–Ph5 ✅), nested body-part tracks. Only the cosmetic geometry-editor badge is deferred (no code) |
| ✅ | First-party type: outline | modifiers design + 2.2 tracks | `OutlineModifierType` + `OutlineGeometryModifierType`, form and limb scope, migrated (see Block **O** outline row) |
| ⏸ | First-party type: illusion / afterimages | modifiers design + 2.2 `Illusion` | Paused on purpose with the Illusion modifier of Block B (2.2's illusions have about 30 options); no modifier type or code yet |
| ✅ | First-party types: paint / glow / color grade-transform | `master_color_masks_plan.md` + 2.2 | Delivered; see Block **B** |
| ✅ | EffectTransform as modifier type | 2.2 `EffectTransform*` | The mask-volume transform is the Color Mask modifier (`ColorMaskModifier`); there is no separate EffectTransform class by design |
| ✅ | Align / update color-masks plan ownership & UI sections | `master_color_masks_plan.md` | §0 and the pipeline preface already move ownership and UI to modifiers and point to the colour blueprint; pipeline order kept |
| ✅ | Decide fate of transitional `ColorEffects` / model color-effects UI | `model-color-effects-plan.md` | Folded into colour modifiers (C6): old value, editor and strings removed, saved `color_effects` migrated. Some `effects/color/render` classes keep the old name but are the new pass |

---

### ✅ Block K — Film editor chrome & toolbars (world films browser paused)

2.2 has **configurable** viewport / gizmo toolbars and a full **timeline toolbar** dock system. 3.0 has a **fixed** preview icon strip and a first part of the timeline toolbar (plan: [timeline-toolbars-blueprint.md](../architecture/timeline-toolbars-blueprint.md)).

| Status | Feature | 2.2 refs | 3.0 notes |
|--------|---------|----------|-----------|
| ✅ | Configurable **viewport toolbar** (order + hide) | `ValueViewportToolbar`, `ViewportToolbarButtons` | Order and hide, from the settings and the strip (TB10; in-game verification pending — [timeline-toolbars-blueprint.md](../architecture/timeline-toolbars-blueprint.md)) |
| ✅ | Preview icon strip (playback, teleport, flight, control, perspective, record replay/video, onion) | Same + `UIFilmPreview` | Reorderable and hideable `FilmViewportStrip` (TB10; in-game verification pending — [timeline-toolbars-blueprint.md](../architecture/timeline-toolbars-blueprint.md)); render queue button added with the render queue; in-game verification pending |
| ✅ | Viewport: **hide overlays** button | `HIDE_OVERLAYS` | Hides the guides; the audio waveform and actor name of 2.2 do not exist in the 3.0 viewport (TB10; in-game verification pending — [timeline-toolbars-blueprint.md](../architecture/timeline-toolbars-blueprint.md)) |
| ✅ | Viewport: **toggle shaders** button | `TOGGLE_SHADERS` | Part of the configurable strip (TB10; in-game verification pending — [timeline-toolbars-blueprint.md](../architecture/timeline-toolbars-blueprint.md)) |
| ✅ | Viewport: **restore blocks** button | `RESTORE_BLOCKS` | TB10; in-game verification pending — [timeline-toolbars-blueprint.md](../architecture/timeline-toolbars-blueprint.md) |
| ✅ | Viewport: **render queue** button | `RENDER_QUEUE` | Last button of the strip by default (`render_queue`); in-game verification pending |
| ❌ | Viewport toolbar **horizontal** preference | `editorGizmoToolbarHorizontal` pattern / viewport prefs | 2.2 has no such preference for this strip (only for the gizmo bar) |
| ✅ | Configurable **gizmo toolbar** (order + hide) | `ValueGizmoToolbar`, `GizmoToolbarButtons`, `FilmGizmoToolbar` | Done (G4 Value + G7 film strip) — [`form-gizmo-toolbar-port-plan.md`](form-gizmo-toolbar-port-plan.md) |
| ✅ | Gizmo toolbar: move / scale / rotate / combined modes | `MOVE`, `SCALE`, `ROTATE`, `COMBINED` | Shared `GizmoDrawMode` + form (G5) + film (G7) strips |
| ✅ | Gizmo toolbar: top / size / thickness / translate speed | `TOP`, `SIZE`, `THICKNESS`, `TRANSLATE_SPEED` | Menus (G4) + form/film strips (G5/G7); horizontal pref `gizmo_toolbar_horizontal` (film bar; off by default) and the order editors in Settings |
| ✅ | Gizmo size / thickness / translate-speed context menus | `UIGizmoSizeContextMenu`, `UIGizmoThicknessContextMenu`, `UIGizmoTranslateSpeedContextMenu` | Shared under `ui/film/controller/` (G4); form + future film reuse |
| ✅ | Viewport hide-overlays context menu | `UIViewportHideContextMenu` | Hide buttons, hide camera preview and customize (TB10; in-game verification pending — [timeline-toolbars-blueprint.md](../architecture/timeline-toolbars-blueprint.md)) |
| ✅ | **Timeline toolbar** system (dockable sections, menus, registry) | `ui/film/toolbar/`* (`TimelineToolbar`, docks, wiring, interactions) | TB1–TB11 of [timeline-toolbars-blueprint.md](../architecture/timeline-toolbars-blueprint.md); in-game verification pending |
| ✅ | Timeline toolbar: clip placement interaction | `ClipPlacementInteractionState`, `UIClipPlacementInteraction` | Mode of TB7, besides the keys and context actions; in-game verification pending — [timeline-toolbars-blueprint.md](../architecture/timeline-toolbars-blueprint.md) |
| ✅ | Timeline toolbar: keyframe insert / duplicate / paste | `Keyframe*InteractionState`, `UIKeyframe*Interaction` | Modes of TB6 on every keyframe timeline, besides the keys and Alt / Ctrl clicks; in-game verification pending — [timeline-toolbars-blueprint.md](../architecture/timeline-toolbars-blueprint.md) |
| ✅ | Timeline toolbar: select same / neighbor keyframes | `KeyframeSelect*InteractionState` | Mode of TB7, besides the keys and context actions; in-game verification pending — [timeline-toolbars-blueprint.md](../architecture/timeline-toolbars-blueprint.md) |
| ✅ | Timeline toolbar: loop marker mode | `LoopMarkerInteractionState`, `UILoopMarkerInteraction` | Mode of TB7, besides the keys and context actions; in-game verification pending — [timeline-toolbars-blueprint.md](../architecture/timeline-toolbars-blueprint.md) |
| ✅ | Timeline toolbar: viewport interaction mode overlay | `UIInteractionModeOverlay`, `UIViewportInteraction` | Add / move an actor by clicking the viewport (TB8); in-game verification pending — [timeline-toolbars-blueprint.md](../architecture/timeline-toolbars-blueprint.md) |
| ✅ | Timeline toolbar docks persistence | `ValueTimelineToolbarDocks`, `TimelineToolbarDock*` | Saved per timeline, dragged by a handle, part of layout presets and reset (TB1, TB9); in-game verification pending |
| ✅ | Form-editor gizmo toolbar value | `ValueFormEditorGizmoToolbar` | Landed (G4); form strip mount Block M / G5 — see below |
| ✅ | Fullscreen playback bar | `UIFilmFullscreenPlaybackBar` | Present |
| ✅ | Placement gizmo 2D (image/subtitle overlays) | 2.2 placeables / 3.0 `ui/film/gizmo/*` | Present (3.0 peel) |
| ✅ | Onion skin UI | `UIOnionSkinContextMenu` | Same menu as 2.2 (enable, previous / next frames and colours, all, group), opened from the preview strip icon, highlighted while active; the configurable-toolbar entry is tracked in the toolbar rows |
| ✅ | Film status / HUD chrome | `UIFilmStatusIcons` (2.2) | Ported (`UIFilmStatusIcons`, `film_status_icons` setting, on by default): scene-distance warning, loop switch and save button at the right end of the menu bar (3.0 has no document tab bar). Off brings back the toasts (scene far, loop shortcut, saved); on suppresses them. The save icon shows saved / unsaved and flashes green on a save; in-game verification pending |
| ⏸ | World films browser panel | `UIWorldFilmsBrowserPanel` | Paused until further notice (also Block H); only the domain `WorldFilmScanner` exists |
| ✅ | Film mosaic grid | `UIFilmMosaicGrid` | Not ported on purpose: 2.2 drew it on the film panel's own home page, which 3.0 no longer has. Covered by the dashboard grids with film thumbnails, folders, search and list / mosaic toggle: `SelectionListingView` (home) and `OpenAssetListingView` + `OpenAssetMosaic` (open asset). In-game parity check pending (selection, double click, remembering the view) |
| ✅ | Film picker overlay | `UIFilmPickerOverlayPanel` | Ported for the render queue (searchable list of the world's films); in-game verification pending |
| ✅ | Film move overlay | `UIFilmMoveOverlayPanel` | Parity checked: the 3.0 file is identical to 2.2 |
| ✅ | Film details / export / player-settings overlays | 3.0 `UIFilmDetails*`, `UIExportMovie*`, `UIFilmPlayerSettings*` | Parity checked: 2.2 has no details or player-settings overlay and draws its export progress inside `UIFilmRecorder`, so 3.0 is a superset |
| ✅ | Film log overlay | `UIFilmLogOverlayPanel` (2.2) | `UIFilmWorkLogOverlay` (time-spent log of the film), opened from `UIMenuBar` |
| ✅ | Screenplay / audio player in film | `ui/film/screenplay/UIAudioPlayer` | Parity checked: 2.2 has only `UIAudioPlayer` there, and 3.0's is the same plus a null guard; the microphone recorder (`ui/film/audio`) is a larger 3.0 redesign |
| ✅ | Film recorder + video settings entry points | `UIFilmRecorder` | Present |
| ✅ | Editor mode cycle (camera / replay / action focus) | 2.2 controller / 3.0 `FilmEditorModeController` | Parity checked: same key and cycler (Shift cycles backwards: 3.0 keybinds accept Shift by default, so 2.2's `allowShift()` is not needed); the not-flying `active` guard of 2.2 was added; in-game verification pending |
| ✅ | Clip timeline editors | `UIClipsPanel`, clip UI classes | Parity checked against 2.2: the toolbar methods of `UIClips` live on as `ClipSections` / `ClipTimelineActions` (TB5, TB7); placement hints use `TIMELINE_INTERACTION_ADD_AT_*`; the stacked / side layout of the embedded keyframe editor and its side-panel resizer are replaced by the dock (inspector as a dock panel). Only gap found: the "View all clips" entry of the context menu, now added (also used by the toolbar item, which showed the keyframes label). Clip types: see the ScreenNode and discrete effect clip rows (via `EffectsClip`); in-game verification pending |
| ✅ | Replay timeline editor shell | `UIReplaysEditor` | Checked: 3.0 splits the 2.2 class (5126 lines) into 29 files under `ui/film/replays`; its toolbar, viewport interaction and keyframe-column methods live on in the toolbar phases (TB6, TB8, TB11). The recording and quick-access overlays are rows of Block N, not of the shell |

#### Render queue analysis (2.2 → 3.0, ported; in-game verification pending)

**What 2.2 does.** A viewport-strip button (`RENDER_QUEUE` id in `ValueViewportToolbar`, `Icons.FILM`, tooltip `FILM_OPEN_RENDER_QUEUE`) calls `UIFilmPanel.openRenderQueueOverlay()`, which opens `UIRenderQueueOverlayPanel` (500 wide, 0.65 high). The overlay has:

- `UIRenderQueueList`: a `UIList<String>` of film names, kept in insertion order (`sortElements()` false), rows shown as `1. name`.
- Add / remove icon buttons. Add opens `UIFilmPickerOverlayPanel` (a `UISearchList` over a `UIDataPathList` filled with `UIDataUtils.requestNames(ContentType.FILMS, ...)`; picking a non-folder path calls back with its name). Duplicates are ignored.
- A preview area that draws the current `BBSRendering.getTexture()` at the video aspect ratio (or "no preview" text).
- A Render button: does nothing on an empty queue; warns with `GENERAL_FFMPEG_ERROR_DESCRIPTION` if `FFMpegUtils.checkFFMPEG()` fails; otherwise closes the overlay and renders the films one after another.

**How the chain works.** `renderNext(remaining)` takes the first name, loads it with `ContentType.FILMS.getRepository().load(name, ...)`, calls `panel.fill(film)`, sets `panel.recorder.onStop = () -> renderNext(remaining)` and starts `recorder.startRecordingAfterLoad(film.camera.calculateDuration(), BBSRendering.getTexture(), 60)` (60 ticks of warmup so the replay entities and assets load). `UIFilmRecorder.stop()` runs `onStop` on the next render tick (`postRunnable`) after stopping the recorder, and clears it. The queue lives only in the overlay: it is not saved and the strip button state is not persisted anywhere.

**What 3.0 already has.** `UIFilmRecorder` (`startRecording(duration, id, w, h)`, `stop()`, `resetReplays`), `UIFilmPanel.fill(Film)`, the repository `load(...)`, `FFMpegUtils.checkFFMPEG()`, `BBSRendering` texture and size, `UIDataUtils`-style name requests, and `FilmViewportStrip` / `ViewportToolbarButtons` with their ids.

**What is missing, so what to port.**

1. `ValueViewportToolbar.RENDER_QUEUE = "render_queue"` (added to the default list, so old saved orders get it appended) plus the entry in `ViewportToolbarButtons` (icon, tooltip) and the button in `FilmViewportStrip` / `UIFilmPreview`.
2. `UIFilmRecorder`: the `onStop` hook and `startRecordingAfterLoad(duration, id, w, h, warmup)` (3.0 has only the immediate `startRecording`, no warmup ticks); `stop()` must also run `onStop`, and a stop during warmup must clean up.
3. The overlay and list (`UIRenderQueueOverlayPanel`, `UIRenderQueueList`) and the film picker, rebuilt as 3.0 classes: the overlay stays a thin orchestrator and the chain logic goes to a small zero-UI class (queue + "next film" step), so it can be checked as plain Java.
4. Strings: the 9 keys `bbs.ui.film.open_render_queue` and `bbs.ui.render_queue.*` exist in the 2.2 language files of all 22 languages and can be reused (`add.title` and `add.message` are unused by 2.2's overlay, so they can be left out).

**Port result.** Done as listed above, with these 3.0 differences: the chain is `FilmRenderQueueRunner` over the pure `RenderQueue`; `UIFilmRecorder` got `onFinish`, `warmupMs` (the 60 ticks become a 3 s wait that joins the video delay setting, whichever is longer) and `cancel()` (manual cancel, drops the chain) next to `stop()`; a film that fails to load stops the queue with a message naming it (new key `render_queue.load_error`, 22 languages); a film with no camera clips is skipped. The edited film is still replaced and not restored, and the queue is not saved.

**Limits of 2.2 (kept in mind while porting)** (2.2 behaviour, probably worth improving):

- If one film fails to load, the chain stops silently; the user is not told which film failed.
- Stopping a render by hand runs `onStop` too (`stop()` is the same path), so the chain moves on to the next film instead of ending; there is no way to cancel the whole queue. Stopping during warmup does not run it, which ends the chain.
  **Decided:** in 3.0 a manual cancel empties the queue (also during warmup) and only the natural end of a recording moves on to the next film.
- The queue is not remembered: it is empty every time the overlay opens.
- All films render with the current video settings and the 60-tick warmup, with no per-film settings.
- The film being edited is replaced by each queued film (`panel.fill`), and nothing restores it at the end.

### ✅ Block L — Dashboard / shell extras (2.2 chrome outside film) (title films menu paused)

| Status | Feature | 2.2 refs | 3.0 notes |
|--------|---------|----------|-----------|
| ✅ | Dashboard shell + menu bar | 2.2 `UIMainMenuBar` / 3.0 `UIMenuBar` | Present (3.0 redesign) |
| ✅ | Home / selection / project trail | home + selection panels | Present (3.0 redesign) |
| ✅ | Open Asset / Add Asset / Select Folder overlays | dashboard overlays | Present |
| ✅ | Shared dock layout | 3.0 `FilmDockLayout` | Present |
| ✅ | Document tabs bar (multi-document chrome across film / model / particles / audio / graphs) | `UIDocumentTabsBar` | 3.0 `UIDataTabs` / `DataTab` / `UIDataTabElement`, shared by every data panel (`UIDataDashboardPanel`); transient document tabs and native addon menus in `2e0b4640` |
| ✅ | News panel + unread list + priority announcement | `UINewsPanel`, `UIUnreadNewsList`, `UIPriorityAnnouncementOverlayPanel` | On-demand home news with unread indicator and one-time priority announcements: `NewsService`, `UINewsArchive`, `UINewsReader`, `UIPriorityNotice`, `PriorityAnnouncement` (`f78df066`, `1669e532`, `0f8f9aaf`) |
| ✅ | Supporters panel + banner | `UISupportersPanel`, `UISupporterBanner` | Covered by the online About overlay (`UIAboutOverlayPanel`, `UIAboutBannerCard`, `NewsService`): founders, contributors, thanks, community / donate / tutorials links; opened from `UIMenuBar`. Orphan `bbs.ui.supporters.*` strings remain unused |
| ⏸ | Title films menu | `UIBBSTitleFilmsMenu` | Paused with the cross-world films rows of Block H: the 2.2 button on the title screen (`TitleScreenMixin`) opens a list built by `CrossWorldFilmScanner` and started by `FilmLaunchHelper`, which 3.0 does not have. 3.0 has no title screen hook at all. Audited 2026-12-14 |
| ✅ | Addons overlay | `UIAddonsOverlayPanel` | `UIAddonsOverlayPanel` under `ui/dashboard/addons`, opened from `UIMenuBar` (`2e0b4640`) |
| ✅ | Welcome cinematic / slides | `UIWelcome*` | Present: intro, language, theme, FFmpeg, migration (CML 2 to 3) and links slides (the language and migration ones are 3.0 only). **Audit 2026-12-14, missing from 2.2:** the farewell slide (text only) and the layout slide (671 lines: picks the film layout from Premiere style, horizontal, vertical or custom, drawing a mini preview of each). **Done 2026-12-14:** the three layouts are rebuilt in the 3.0 layout format with 3.0 panel ids (`FilmLayoutPresets`: Premiere style, horizontal and vertical, the last one with the 1080x1920 resolution and Properties hidden) and written once into the layout presets of the user, as presets that can be changed or deleted (`BBSSettings.filmLayoutPresetsSeeded`); they show in the film layout presets menu. **Layout slide done 2026-12-14** (`UIWelcomeLayoutSlide`, after the theme slide): draws the panel boxes of each layout from its own tree and sets the film layout as the presets menu would, or keeps the default one; the size of the picture stays with each film. **The farewell slide is left out on purpose:** it is the 2.x goodbye that announces that CML 3.0 is coming, which makes no sense inside 3.0, and the migration slide covers the move. Reviewed in code, not played yet |
| ✅ | Particles editor (sections, preview, undo, dock) | `UIParticleSchemePanel` | Audited 2026-12-14: the 17 sections and the `utils` folder are the same as 2.2, with the panel split into the dock and layout controllers (677 lines against 1,595). It is a hidden panel on purpose, reached from the home, the open window and the new menu like models and audio |
| ✅ | Particle status icons | `UIParticleStatusIcons` | Covered by the shared data panel: `UIDataDashboardPanel.saveIcon` and the unsaved marker of the menu bar do what the 2.2 tab bar icon did for particles |
| ✅ | UI Creator (3.0-only / evolved) | — / `ui/creator` | Track separately; not a 2.2 port |
| ✅ | Form palette / categories / recent / user cats | `UIFormPalette`, categories | Audited 2026-12-14: sections for models, particles (`ParticleFormSection`), recent, favourites, user categories and extras; user categories reorder by dragging (`FormCategoryDragController`) |
| ✅ | Last-view mosaic preference | `lastViewMosaic` | `BBSSettings.lastViewMosaic` (hidden setting): the home listing and the open window start in the view that was chosen last and write it when it changes (2026-12-14, reviewed in code, not played yet) |

### ✅ Block M — Form editor UX (widgets & overlays)

Form-editor chrome that is easy to forget when only listing form *types*. Many of these are small, claimable UX pieces.

| Status | Feature | 2.2 refs | 3.0 notes |
|--------|---------|----------|-----------|
| ✅ | Form editor shell + undo | `UIFormEditor`, `UIFormUndoHandler`, `UIFormOutliner`, sidebars / body-part / gizmo collaborators | Dual-sidebar + clipboard + R1–R3 peels + form gizmo toolbar (G5) — [`form-editor-dual-sidebar-plan.md`](form-editor-dual-sidebar-plan.md), [`form-editor-shell-refactor-plan.md`](form-editor-shell-refactor-plan.md), [`form-gizmo-toolbar-port-plan.md`](form-gizmo-toolbar-port-plan.md), [`../architecture/form-shell.md`](../architecture/form-shell.md) |
| ✅ | Dual sidebars (left outliner / right inspector) + body-part clipboard icons | `UIFormEditor` left `forms` + header ADD/COPY/PASTE/REMOVE | Done; body-part props on left split; IK/Physics tabs gated (`BBSFeatures`) |
| ✅ | Body-part editor / nested edit | `UIBodyPartEditor`, `UINestedEdit` | Present |
| ✅ | Animation states overlay + editors | `UIAnimationStatesOverlayPanel`, … | Present |
| ✅ | Crop editor / overlay | `UICropEditor`, `UICropOverlayPanel` | Present |
| ✅ | Setup-face overlay | `UISetupFaceOverlayPanel` | Present |
| ✅ | Structure overlay | `UIStructureOverlayPanel` | Present |
| ✅ | Item stack overlay | `UIItemStackOverlayPanel` | Present |
| ✅ | Unified pick overlay (3.0) | `UIUnifiedPickOverlayPanel` | 3.0 improvement |
| ✅ | Pose editor + actions config | `UIPoseEditor`, `UIActionsConfigEditor` | Present |
| ✅ | Model pose editor | `UIModelPoseEditor` | Present |
| ✅ | Form-editor gizmo toolbar strip + overlay | `FormEditorGizmoToolbar`, `UIFormEditorGizmoToolbarOverlayPanel`, `FormEditorGizmoToolbarButtons`, `UIIconToolbarOrderEditor` | Done (G1–G5) — [`form-gizmo-toolbar-port-plan.md`](form-gizmo-toolbar-port-plan.md); film twin still Block K / G7 |
| ❌ | Favorite category overlays (add / remove) | `UIFavoriteCategoryOverlayPanel`, `UIRemoveFavoriteCategoryOverlayPanel` | Not ported on purpose, as already decided in the favorite model forms row of Block **O**: the user categories of 3.0 cover 2.2's custom favorite categories (name / icon / colour); the star favorites are ported (`FormFavorites`) |
| ✅ | Order categories overlay | `UIOrderCategoriesOverlayPanel` (unused in 2.2), `userCategoryOrderUnlocked` in `UIFormList` | The overlay is not ported, it is unused in 2.2. What 2.2 does is ported: a padlock in the top bar of `UIFormList` (closed by default, per session) unlocks dragging a user category card, `FormCategoryDragController` shows an insertion line before or after the card under the cursor (same folder only) and `UserFormSection.moveUserCategory` saves the new order. A click without dragging still opens the card. Not ported: reordering model categories (2.2 keeps that order in the favorites data); the tooltip key has the 22 languages. In-game check pending |
| ✅ | Creative item selector panel | `UICreativeItemSelectorPanel` | Covered by `UIUnifiedPickOverlayPanel` (search, mod / namespace filter, All / Favorites tabs) |
| ✅ | Player inventory panel (form/item pick) | `UIPlayerInventoryPanel` | Covered by `UIPlayerInventoryGrid` inside the unified picker, for items and blocks (`229012e5e`) |
| ❌ | General section overlay | `UIGeneralSectionOverlayPanel` | Not ported: nothing uses the class in 2.2 |
| ✅ | Form property track sheets | `UIFormPropertyTrackSheets` | Not a user-facing feature of its own: 3.0 builds the same tracks in `ReplayChannelSheetBuilder` (replays) and `UIAnimationStateEditor` (states), bone tracks included. Colour, outline and illusion groupings belong to the modifiers (Blocks **B** / **J**); the block repeat grouping is the next row |
| ✅ | Block-repeat keyframe utils | `UIBlockRepeatKeyframeUtils` | `UIKeyframeTrackLayout` folds the `repeat_x` / `repeat_y` / `repeat_z` tracks of a block form (also of a body part) into a collapsible "Repeat" group inside its track family, with the X / Y / Z title, icon and axis colour of 2.2 (`BlockRepeatTracks`); the fold is remembered like any other group. 2.2's hidden center tracks do not apply (3.0 has `repeat_symmetric_*`, not animatable). The group title reuses the existing "Repeat / grid" and X / Y / Z keys, so no new text. In-game check pending |
| ✅ | Form section expand helper | `UIFormSectionExpand` | Covered by the persistent expansion of every `UISection` (`5f4b5f6`) |
| ✅ | Bone categories manager | `BoneCategoriesManager` | Ported behind the same setting as 2.2 (`categories_panel_enabled`, model blocks settings, off by default): `BoneCategoriesManager` keeps the categories per pose group in `bone_categories.json` and `UIPoseBoneCategories`, under the search of the bones in `UIPoseEditor`, lists them with a context menu to add, rename and remove a category, view its bones (focus one or take it out) and add or remove the bones that are selected. Done differently from 2.2 on purpose: picking a category selects its bones in the list, which 3.0 already edits as a multi selection, so fix, colour and transform apply to the whole category without the per control `applyCategory` of 2.2. Texts in the 22 languages (Azerbaijani and Hebrew written here, to be reviewed). In-game check pending |
| ✅ | Presets grid overlay | `UIPresetsGridOverlayPanel` | Ported behind the same setting (`presets_grid_panel`, in the replays settings, off by default): `UIPresetsGridOverlayPanel` + `UIPresetGridCell` open from `UICopyPasteController.openPresets` instead of `UIPresetsOverlayPanel`. Grid of cells with folders, search, pages, four cell sizes (3x3 to 6x6, `PresetGridLayout`), save, open folder, a toggle for the flags of the tracks a preset carries (transform, pose, pose to limbs, `PresetTrackerMask`) and a first click that marks a preset and a second that applies it. Cells reuse the 3D preview of the presets overlay (`UIPreset3DPreview`, `PresetInspector`): the first frame is shown and an animated preset plays while the cursor is over its cell; presets with no 3D preview show their kind. Not ported: the preview fork of 2.2 (`IPresetPreview`), 3.0 has its own. The 22 languages are in; Azerbaijani and Hebrew were written here because 2.2 has no text for them (to be reviewed). In-game check pending |
| ✅ | Preset / copy-paste / data context menus | `UIPresetContextMenu`, `UICopyPasteController`, `UIDataContextMenu` | `UIPresetContextMenu`, `UICopyPasteController`, `UIDataContextMenu` and the presets overlay have all the 2.2 actions and more (`1d8c4ae49`, `d206cf6c6`); the only 2.2-only branch is the grid overlay (row above) |
| ✅ | Form list / palette discoverability | `UIFormList`, `UIFormPalette` | Search, nested categories, drag and drop of forms and favorites (`04ad35378`, `5347db901`) and reordering user categories (order categories row) are in |
| ✅ | Centered block repeat in converted 2.2 films | `repeat_center_x/y/z` on `BlockForm` | `BlockRepeatMigrator` maps the form values and the replay tracks (also on body parts) to `repeat_symmetric_x/y/z`; checked as plain Java, not with a real film. With an even count 2.2 starts the grid half a block off the symmetric center of 3.0 |
| ✅ | Model editor inside the form editor | `UIFormModelEditor` (button in `UIFormEditor`) | Done with what 3.0 has: a model icon in the form editor strip (enabled when the edited form has a model) opens `UIFormModelSettings` over the editor: the general, equipment and animations sections of the dashboard panel plus its preview, undo and save (saved when it is closed, when another form is picked and from its save icon). The sections talk to the editor through `IModelSettingsHost`, which the dashboard panel and the form editor view both implement (`FormEditorModelSettingsController`). Left out on purpose: the geometry editor stays in the dashboard panel (it needs the dock, its own viewport and save); the IK panel is not ported (see the IK row of Block **I**); the PhysBones, Constraints and look at / sneak / hands sections belong to Block **I** and will be added to this view when they land there. In-game check pending |

### ✅ Block N — Replay recording & replay UX

Replay shell, recording and quick-access overlays are in 3.0; all tested in game.

| Status | Feature | 2.2 refs | 3.0 notes |
|--------|---------|----------|-----------|
| ✅ | Replays editor shell + list + properties | `UIReplaysEditor`, `UIReplayList`, `UIReplayPropertiesPanel` | Present (3.0 split further) |
| ✅ | Replays overlay panel | `UIReplaysOverlayPanel` | Present |
| ✅ | Record overlay (start recording) | `UIRecordOverlayPanel` | Present |
| ✅ | Animation → pose overlay | `UIAnimationToPoseOverlayPanel` | Present |
| ✅ | Keyframe sheet filter overlay | `UIKeyframeSheetFilterOverlayPanel` | Present |
| ✅ | Process replays (batch) | 3.0 `UIProcessReplaysPanel`, `ReplayBatchProcessor` | Present (3.0 peel) |
| ✅ | Replay category bar / list actions | 3.0 collaborators | Present |
| ✅ | **Quick replay** overlay (pick replay while playing) | `UIQuickReplayOverlayPanel` | Ported (`UIQuickReplayOverlayPanel`, key `open_quick_replays` on `]` like 2.2, `ClientKeyActions.openQuickReplays`): a 240 px list of the replays of the film (form icon and name) opens over the game without pausing it, with the cursor centered; the wheel moves the marked replay, a click or the same key picks it, Escape closes. It picks from the film of the editor, or the one being recorded when there is no film open; picking opens that replay in the replay editor. Not ported: 2.2's global `selectedReplay` (it also fed the recording hotkey) and the lookup through the films that are playing; tested in game |
| ✅ | Mob-capture record overlay | `UIMobCaptureRecordOverlayPanel` | Ported as `UIMobCaptureOverlayPanel` (Entities and Conditions tabs, restyled after 2.2, opened with the record-replay key when `mob_capture_on_alt` is on, with the player options and the vanilla playback marks) — phases MC5, MC8 and MC9 of [mob-capture-blueprint.md](../architecture/mob-capture-blueprint.md); tested in game |
| ✅ | Rename keyframe sheet overlay | `UIRenameSheetOverlayPanel` | Name and color per replay, from the context menu and the toolbar (TB11 of [timeline-toolbars-blueprint.md](../architecture/timeline-toolbars-blueprint.md)); tested in game |
| ✅ | Replay preset preview widget | `UIReplayPresetPreview` | Covered by the preset visualizer of the presets overlay (`UIPresetVisualizerPane` with `UIPreset3DPreview` and `KeyframePresetPlayer`, `1d8c4ae49`): it plays a preset on the form of the replay in a 3D preview with the track clips, a scrubber and a camera reset, which is what 2.2's widget (a form renderer that applied the preset animated) did; parity checked in game |
| ✅ | Film pose gizmo drag | `FilmPoseGizmoDrag` | Equivalent in 3.0: `FilmGizmoDrag` (`ui/film/controller`), used by `FilmPickingController`; parity checked in game |
| ✅ | Recording auto-capture mobs / projectiles | `recordingAutoCaptureMobs`, `recordingAutoCaptureProjectiles`, `recordingAutoCaptureMobActions` | Ported: capture by interaction, deaths, projectiles, hits and conversions, players, mounts, snow golem trail, vanilla playback and mob sounds (MC1–MC10, MS1–MS4 of [mob-capture-blueprint.md](../architecture/mob-capture-blueprint.md)); leads are recorded as Leash modifiers ([rope-modifiers-blueprint.md](../architecture/rope-modifiers-blueprint.md)); tested in game |
| ✅ | Mob capture on Alt / conditions / summary | `recordingMobCaptureOnAlt`, `recordingMobCaptureConditions*` | Ported: settings, saved conditions, summary and the overlay that uses them (MC1 and MC5 of [mob-capture-blueprint.md](../architecture/mob-capture-blueprint.md)); tested in game |
| ✅ | Recording pose / transform overlays | 2.2 `recordingPoseTransformOverlays` / 3.0 `recordingPoseOverlays` | Parity checked (see Block O): 3.0 splits the one 2.2 setting into `transform_overlays` and `pose_overlays`, both 0–42 |
| ✅ | Recording camera preview future frames | `recordingCameraPreviewFutureCount` | Ported (`recording.camera_preview_future_count`, 1–8, 3 by default, Recording › Camera): besides the current camera (white), the viewport shows the cameras that come next, the first in green and the rest in orange, each more transparent (`CameraPreviewTimeline`; which ticks come next is pure logic in `CameraPreviewTicks`: the next camera clips when none plays, the next keyframes of a keyframe clip, the next points of a path clip, the next clips after any other). It is drawn in the film editor and in the playback of a film in the world, and the existing `camera_preview` switch hides all of it. Unlike 2.2, the upcoming keyframes are the nearest ones across all channels (2.2 took the first it found per channel); tested in game |
| ✅ | Replay HUD chrome (see also Block O) | `editorReplayHud*` | Ported, see the Replay HUD row of Block O |
| ✅ | Replay editor title limit | `editorReplayEditorTitleLimit` | Not ported on purpose: in 2.2 it only shortens the names of replay **groups** in the replay list (`UIReplayList`, when `isGroup` is set), and 3.0 has no replay groups (see the replay context options row of Block O), so there is nothing to shorten |

### ✅ Block O — Film / editor UX settings & guides (draw order modifier paused)

Small toggles and visual aids from 2.2 `BBSSettings` that affect day-to-day film UX (not just “big features”). Statuses from a **settings-field diff** (2.2-only vs 3.0).

| Status | Feature | 2.2 refs | 3.0 notes |
|--------|---------|----------|-----------|
| ✅ | Onion skin settings value | `ValueOnionSkin` / `editorOnionSkin` | Parity checked: `ValueOnionSkin` has the same seven fields as 2.2 (`enabled`, `pre_frames`, `pre_color`, `post_frames`, `post_color`, `all`, `group`) |
| ✅ | Rule of thirds / center lines / crosshair | `editorRuleOfThirds`, `editorCenterLines`, `editorCrosshair` | Present |
| ✅ | Guides color | `editorGuidesColor` | Present |
| ✅ | Safe margins + color | `editorSafeMargins`, `editorSafeMarginsColor` | Ported (`safe_margins`, `safe_margins_color`, Editor › Preview): action safe (90 %) and title safe (80 %) frames over the viewport, hidden with the other guides by the hide-overlays button; in-game verification pending |
| ✅ | Film overlay visible toggle | `editorFilmOverlayVisible` | `editor.film_overlay_visible`, toggled by the hide button (TB10) |
| ✅ | Snap to markers | `editorSnapToMarkers` | Present |
| ✅ | Clip preview | `editorClipPreview` | Present |
| ✅ | Clip type labels | `editorClipTypeLabels` | Ported (`appearance.clip_type_labels`, off by default, next to `clip_auto_name`): a titled clip shows `Type - Title` in the timeline (`UIClips.getClipDisplayName`); untitled clips keep the auto name; in-game verification pending |
| ✅ | Horizontal clip editor | `editorHorizontalClipEditor` | Present |
| ✅ | Global clip panels | `editorGlobalClipPanels` | Covered by the always-on global mode: 3.0 saves the open / closed state of every `UISection` in `ValueEditorLayout`, under a path that includes the owner class (`UISectionIdentity`), so the sections of a clip panel are remembered per clip type across films, which is what 2.2 does with the setting on (its default). Not ported on purpose: 2.2's off mode, which kept those states inside each film (`projectData`); it would need `UISection`, used all over the app, to take a second store |
| ✅ | Embedded keyframe side panel | `editorEmbeddedKeyframeSidePanel` | Replaced by the dock: the keyframe inspector of an embedded editor is a dock panel (`showEditPanel`), so there is no setting for it; 3.0 has no stacked / side layout toggle for the same reason |
| ✅ | Timeline toolbar enable flag | `editorTimelineToolbar` | Setting and warning, applied to every timeline toolbar (TB1–TB5); in-game verification pending |
| ✅ | Anchored replays panel + height | `editorAnchoredReplaysPanel*` | Replaced by the shared film dock: Actors is the dockable `replaysList` panel (drag, split, stack, hide), so there is no separate anchored-panel setting |
| ✅ | Separate replay properties panel | `editorSeparateReplayPropertiesPanel` | Properties is its own dock panel by default; opt-in `editor.merge_replay_properties` merges it into Actors (list on top, persisted divider, position restored on unmerge) — [replay-panels-merge-blueprint.md](../architecture/replay-panels-merge-blueprint.md) (M0–M5; in-game check by the developer) |
| ✅ | Replay HUD (enable / position / display name) | `editorReplayHud*` | Ported (`ReplayHudRenderer`, settings `replay_hud`, `replay_hud_position`, `replay_hud_display_name` in Replays › Actors, key `toggle_replay_hud` on P): card with the form and name of the replay open in the film editor, drawn over the game while the editor is closed. The replay comes from the open film instead of a static `selectedReplay`; in-game verification pending |
| ✅ | Replay context options bitmask | `replayContextOptions` | Ported (`replays.compacted_options`, Default / Separated / Compacted, Replays › Actors): Default is the menu as it was; Separated puts a thin line before each group (creation, clipboard, selection tools, duplicate / remove; `ContextAction.separatorBefore`, drawn by `UIActionList` without an extra row); Compacted folds process, offset time, random textures and paste keyframes into a "More options..." entry that opens them in a submenu. 2.2's "copy keyframes" and "random skins" entries and its replay groups have no counterpart in the 3.0 menu, so they are not part of it; in-game verification pending |
| ✅ | Command editor size / auto-wrap | `editorCommandWidth/Height/AutoWrap` | Ported as behaviour, not as settings: 2.2 declares the three fields but never registers them (always null, so its code runs on the defaults: width 140, wrapping on, height growing with the wrapped lines), so they were never visible there. `UICommandActionClip` in 3.0 is now the same wrapping multi-line editor (it was a one-line textbox); in-game verification pending |
| ✅ | Orbit restrict-to-viewport / smooth transition | `editorOrbitRestrictToViewport`, `editorOrbitSmoothTransition*` | Ported (`orbit_restrict_to_viewport`, `orbit_smooth_transition`, `orbit_transition_duration`, Editor › Camera). Restrict: a mouse orbit only starts inside the 3D viewport (film orbit controller and the dashboard orbit of the film panel) and the orbit keys only act there. Smooth: switching replay in orbit mode glides the camera from where it was to the new orbit pose over the set duration (`OrbitFilmCameraController.animateFrom`); the target is the live pose, so it follows the actor. In-game verification pending |
| ✅ | Orbit without flight / fisheye widen FOV | `editorOrbitWithoutFlight`, `editorFisheyeWidenFov` | Orbit without flight is `orbit_movement_requires_flight` with the opposite sign (2.2 off by default, 3.0 on by default). Fisheye done: `editorFisheyeWidenFov` is registered in 2.2 but never read, and its FOV overscan is switched off there (`resetFisheyeFovOverscan`), so it was not ported; what 2.2 actually does is ported instead: the `lens.distance_factor` track (camera dolly along the look that counters the fit zoom of a positive fisheye, `LensFraming`; also mapped by the 2.2 → 3.0 converter) and the 2.2 sharpen (only for a positive fisheye, strongest at the center, inside the lens mask). The warp, radius X/Y and hardness were already identical; in-game verification pending |
| ✅ | Horizontal flight | `editorHorizontalFlight` | Present |
| ✅ | Free-look flight | `editorFlightFreeLook` | `editorFlightFreeLook` (`flight_free_look`) reimplemented (`711253408`) |
| ✅ | Camera preview player sync | `editorCameraPreviewPlayerSync` | Covered by `editor.player_follows_camera` ("Player follows camera", same context-menu entry on the teleport button of the preview): the player is teleported to the camera every tick while a film is open, the camera is not being controlled and the POV is the camera one, as in 2.2; in-game verification pending |
| ✅ | Replay sprint particles / step sound | `editorReplaySprintParticles`, `editorReplayStepSound` | `replaySprintParticles` (now on by default, `ebe66f2d`) and `replayStepSound` |
| ✅ | Actor pause UX (swipe loop / animations / run-in-place) | `editorActorPaused*` | `replayActorPauseAnimations`, `replayActorPausedRunInPlace`, `replayActorPausedSwipeLoop`; scrubbing the timeline in either direction swings the limbs again (stub scrub displacement, as in 2.2) |
| ✅ | Actor damage flash / animation prefs | `actorDamageFlash`, `actorDamageAnimation` | `replayActorDamageFlash`, `replayActorDamageAnimation` |
| ✅ | Eating arm animation pref | `eatingArmAnimation` | `eatingArmAnimation` |
| ✅ | Replay death timeline sync | `replayDeathTimelineSync` | `replaySyncDeathTimeline` (`sync_death_timeline`) |
| ✅ | Mute render audio clips / simplify animations | `editorMuteRenderAudioClips`, `editorSimplifyAnimations` | Mute: `mute_render_audio_clips` (Editor › Playback, off by default) keeps the film's audio clips from playing in the game in real time while a video renders (read when the recording starts, `VideoRecorder.isMutingClipAudio`, `AudioClientClip.manageSounds`); the audio of the video itself is mixed apart and is not affected; in-game verification pending. Simplify animations: already covered by `appearance.ui_animations` ("Animated interface", on by default, the opposite of 2.2's switch): `UIAnimation`, `UIAppearance` and the 19 places that ask `UIAnimations.isEnabled()` snap to the end state when it is off, which is what 2.2 did site by site in `UIToggle`, `UIOverlay`, `UISection`, `Scroll` and `UIFormList`; nothing to port |
| ✅ | Periodic save / minutes backup | `editorPeriodicSave`, `editorMinutesBackup` | Present |
| ✅ | Import mode / time mode | `editorImportMode`, `editorTimeMode` | Time mode is covered by `editor.display_time` (same three modes, `TimeUtilsClient`). Import mode ported (`editor.import_mode`, Safe by default, Editor › Layout): Safe is the 3.0 import as it was (assets under `imported_projects/<id>`, references rewritten, nothing existing touched); Original keeps the asset paths of the project and replaces files that are already there, backing them up so a failed import puts them back (`ProjectImport.install(..., original)`). Unlike 2.2 the film itself always gets a new id, so an import never overwrites a film; in-game verification pending |
| ✅ | UI layout preferences value | `ValueUILayoutPreferences` / `uiLayoutPreferences` | Parity checked: `ValueEditorLayout` covers what the 2.2 value saved: panels and splitters (form editor tree width, inspector width and outliner split under `splits`), section expansion, label widths and the dock layouts; the floating / collapsed film panels and the keyframe sidebar width have no 3.0 counterpart because the dock replaces them |
| ✅ | Dock layout persistence | `ValueEditorLayout` | Parity checked: 3.0 persists docks, splits, bindings, presets and the lock state, more than 2.2 |
| ✅ | Keystroke / cursor / mouse-button OSD | `enableKeystrokeRendering`, `enableCursorRendering`, `enableMouseButtonRendering` | Present (+ offset/mode) |
| ✅ | Chroma sky global settings | `chromaSky*` | Core, terrain, clouds and billboard were present; `chroma_sky.model_blocks` ported ("Render model blocks", off by default): when terrain is hidden it keeps every model block drawn and overrides the per-block toggle (`BBSRendering.shouldHideChromaBlockEntity`, `BlockEntityRenderDispatcherMixin`). 2.2's extra rule that the model / trigger editors keep the world visible behind their UI was not ported; in-game verification pending |
| ✅ | Favorite model forms + favorite form categories | `favoriteModelForms`, `favoriteFormCategoriesData` | Star set ported (`FormFavorites`, setting `favorite_model_forms` keyed by the lower-case model id, as 2.2's legacy key so its favorites carry over): "Add to / Remove from favorites" in the context menu of a model form, a star on the tile, and a Favorites card (`FavoriteFormSection`, after Recent, hidden while empty) that lists the starred model forms live from the model categories. 2.2's custom favorite categories (name / icon / colour) were not ported on purpose: the user categories of 3.0 cover them; in-game verification pending. Audited 2026-12-14: nothing left over, the custom favorite categories are excluded by decision |
| ✅ | Favorite / recent colors | `favoriteColors` (+ 3.0 `recentColors`) | `favoriteColors` (`ValueColors`) present; 3.0 added recent colors |
| ✅ | Model editor hover colors / alt-hover multi-color | `modelEditorHover*`, `modelEditorAltHover*` | Ported 2026-12-14 (compiled, not played yet). 3.0 already had `model_picking_color` (colour with its own alpha, used by the form editor and the film viewport) in place of the 2.2 pair hover colour + opacity, so that part needed nothing. Added what 2.2 had beyond it: `model_alt_picking_color` (colour and alpha of the highlight under Alt, default 50% yellow) and `model_alt_picking_multiple_colors` (default on, the behaviour 3.0 already had): each replay takes the favourite colour its index falls on, or a random colour kept until Alt is released when no favourites are saved. Differences: the separate Alt opacity setting is folded into the alpha of the colour, and the settings live in the Gizmos category beside the other picking colours; the comment of `model_picking_color` no longer mentions Alt. Translations for the 22 languages written by hand (not natively reviewed)
| ✅ | Gizmo visual prefs unique to 2.2 (style, rings, guides, constant size, flip axes, trackball, hitbox, translate speed, default mode, …) | many `gizmo*` | Parity checked by key: of the 2.2 gizmo settings only three have another name in 3.0: `gizmo_constant_size` and `gizmo_constant_size_min` are `gizmo_keep_screen_size` and `gizmo_keep_screen_size_min`, and `gizmo_trackball` is covered by `gizmo_show_sphere` and `gizmo_trackball_scale`; 3.0 adds opacity, plane size, hover tolerance, per-handle visibility and `screen_clip_gizmo` |
| ✅ | Preview equipment in editors | `previewEquipment` | Ported (`appearance.preview_equipment`, on by default, next to `model_preview_mode`): off hides the armor, held items and other worn pieces of model forms in the form editor previews (`UIFormRenderer`, `UIPickableFormRenderer`) while the world and F7 still draw them. The flag is `FormRenderingContext.renderEquipment`, carried through `ModelFormWorldDraw` and `ModelFormDrawPipeline`; in-game verification pending |
| ✅ | Freeze models pref | `freezeModels` | Present |
| ✅ | Optimized morph menu | `optimizedMorphMenu` | Covered for model forms by `appearance.model_preview_mode` = Optimized (cached PNG thumbnails at a fixed angle, `ModelPreviewCache` / `PersistentModelPreviewCache`, used by `FormUtilsClient.renderUI` in the form picker). Not ported: 2.2's `FormUIPreviewCache` (453 lines, an FBO cache with LRU for every form type, with the selected form live and the hovered one at the cursor angle), so in 3.0 the non-model forms (particles, billboards, extruded, …) are still drawn live each frame in the picker and the selected / hovered model form is not kept live in Optimized mode; worth doing only if the picker is slow with many non-model forms. Decision 2026-12-14: left as it is; the cache for the other form types is only worth it if the picker proves slow |
| ✅ | Morphing auto-morph | `morphingAutoMorph` | Ported (`appearance.auto_morph`, Models subcategory): on, picking a form in the morphing tab morphs you into it at once; off, picking only selects it and a Morph button (added to the bar while it is off) applies it. Unlike 2.2 the default is on, because the redesigned 3.0 panel always behaved that way and had no Morph button; in-game verification pending |
| ✅ | Realtime / auto keyframes | `realtimeKeyframes`, `autoKeyframes` | Auto keyframes are covered by `gizmos.pose_pre_keyframes` (selecting a bone previews a blinking keyframe at the current frame that is saved when the pose changes: `UIPosePendingKeyframe`), the 3.0 form of 2.2's provisional transparent keyframe. Realtime keyframes ported (`editor.realtime_keyframes`, off by default, Editor › Playback): moving the pose values of a keyframe while the cursor is on another tick makes a keyframe at the cursor from the pose interpolated there and keeps editing that one (`UIPoseKeyframeFactory.UIPoseTransforms.checkRealtimeKeyframe`); in-game verification pending |
| ✅ | Auto spectator in editors | `autoSpectatorInEditors` | `autoSpectatorInEditors` + `EditorSpectatorHelper` |
| ✅ | Default interpolations (camera / path / model / keyframe shape) | `default*Interpolation`, `defaultKeyframeShape` | Covered with 3.0's own design: `keyframe_default_shape` and `keyframe_default_interpolation` (+ its enable toggle) were already there and apply to the replay (world) tracks; new `keyframe_default_model_interpolation` is used for the tracks of form properties (`KeyframeChannel.isModel`, parent `FormProperties`) when the toggle is on, and new `path_default_interpolation` (Hermite by default) starts a new Path clip's point and angle interpolation. 2.2's `default_camera_keyframe_interpolation` was declared but never read, so it was not ported. Unlike 2.2 the defaults apply to keys inserted from the keyframe editors, not to every insert in code; in-game verification pending |
| ✅ | Keyframe preview color / opacity | `keyframePreviewColor`, `keyframePreviewOpacity` | Ported (`appearance.keyframe_preview_color`, white by default, and `appearance.keyframe_preview_opacity`, 0.5 by default so the look does not change; Appearance › Timeline): they tint the white ghost keyframe of Ctrl, the insert mode and the column mode, in the dope sheet and in the graph (`BBSSettings.keyframePreviewHighlight`; the blink of ±0.1 stays on top of the opacity). The yellow ghosts (neighbor, placement) keep their color. Not ported: 2.2 draws the ghost with the default keyframe shape, 3.0 keeps its square; in-game verification pending |
| ✅ | Replay FP bobbing prefs | `replayFpBobbing*` | Parity checked by key: `replay_fp_bobbing_intensity` and `replay_fp_bobbing_frequency` exist in 3.0 (Replays › Effects), none of the 2.2 keys is missing |
| ✅ | Replay marked-bones-only | `replayMarkedBonesOnly` | Ported (`replays.replay_marked_bones_only`, off by default, Replays › Actors), on top of the existing bone marks (`ValueBoneMarks`, set from the pose editor): with it on, the viewport only highlights and picks a bone of a model form that is marked in its pose group (`MarkedBonePicking`, used by the hover of `FilmPickingController` and the click of `ReplayViewportInput`); a model with no marked bone keeps every bone pickable, Alt (entity picking) and Shift (one-off) skip the filter. Limit: 2.2 also left the unmarked bones out of the picking pass so they did not hide a marked one behind them (`StencilMap.allowedBones`, four renderers); here an unmarked bone in front still takes the pick and nothing is selected, which was left out to avoid touching the model renderers; in-game verification pending |
| ✅ | Pose bones filter marked | `poseBonesFilterMarked` | Persistent marked-bone filtering with `ValueBoneMarks` and `UIPoseBoneFilter` (`f359e4bf`) |
| ✅ | Disable pivot transform | `disablePivotTransform` | Ported (`gizmos.disable_pivot_transform`, off by default, Gizmos › Axes): the transform editors built on `UIPropTransform` (form, pose and keyframe transforms) hide the pivot row and their full reset leaves the pivot values alone (`UITransform.isPivotLocked`), as 2.2's `UITransform` does. 2.2's description also mentions a pivot gizmo mode, but its code has none and 3.0 has no such mode, so nothing else was needed. Limits: read when the editor is built, so an editor already open keeps its row until it is reopened, and the color mask, overlay grid and model geometry transforms (other `UITransform` subclasses) are not affected; in-game verification pending |
| ✅ | Recording auto-capture (mobs / projectiles / conditions) | `recordingAutoCapture*`, `recordingMobCapture*` | Same rows as the ones of Block N: ported and tracked there |
| ✅ | Recording camera preview future count | `recordingCameraPreviewFutureCount` | Same row as the one of Block N: Ported and ported there |
| ✅ | Recording pose transform overlays (2.2 naming) | `recordingPoseTransformOverlays` | Parity checked: 3.0 splits the one 2.2 setting into `transform_overlays` and `pose_overlays`, both with the same 0–42 range |
| ✅ | Shader / opacity / gamma world prefs | `shaderShadow*`, `worldGamma*`, `worldSunPathRotation`, `*OpacityFix` | Audited by key: gamma done (`world_gamma_override` and `world_gamma_percent` in Appearance, saved; the World › Gamma menu of the menu bar writes them and the override is applied at start and when they change, `WorldControlHelper.applyGammaSettings`; in-game verification pending); sun path rotation done (`world_sun_path_rotation` in Appearance, saved, -180..180; `WorldControlHelper.setSunPathRotation` / `getSunPathRotation` use it, and the Curves clip overrides it while playing; the Curves clip already had the `sun_rotation` and `sun_path_rotation` tracks, and now also gets 2.2's `brightness` track by default; in-game verification pending); still missing in 3.0 `lod_shader_reload_fix`; `shader_shadow_opacity` was dropped on purpose (inert in 2.2); the Iris improvements group is in (not yet verified in game). Audit 2026-12-14: the only 2.2 setting without an equivalent is `lod_shader_reload_fix`, which reloaded the Iris shaders when the film editor opened or closed while Distant Horizons, Voxy or Bobby was active. **Decision 2026-12-14: not ported.** Tried in game with Distant Horizons and a shader pack: the shaders already reload by themselves on entering and leaving the film editor, and 3.0 has no code of its own for it (`reloadShaders` only runs when the shadow dither setting changes), so the cause is outside BBS (most likely recent Distant Horizons versions reload the shaders themselves). To be reopened only if the x-ray artifacts show up with another version of Iris or of the LOD mod; then the work is the detection of the mods (`isExternalLODRenderingActive`), the setting and the hook in the film panel |
| ✅ | Global assets path / enable | `globalAssetsEnabled`, `globalAssetsPath` | Covered by the shared library, with a different design on purpose: `storage.library.path` (`StorageConnection`, instance-local `storage.json`) picks one root and `LibraryPaths` derives its `assets()` and `settings()` from it, with a manifest, atomic locking and per-value local overrides (`PreferenceStore`) — [shared-library-plan.md](shared-library-plan.md), verified in the client there. Not ported on purpose: 2.2's two settings (a second mechanism for the same job, with the save / load patches that kept the flag alive), the live switch without restart (the plan rules out live library switching), the silent fallback to local on a bad root (3.0 aborts the connection on purpose) and the auto-detection of a `bbs/` folder |
| ✅ | UI font / font size / link UI scale | `uiFont`, `uiFontSize`, `linkUiScaleToGame` | Font and size ported on top of the 3.0 font manager (`appearance.ui_font`, `appearance.ui_font_size`): the whole UI is drawn with the font picked in the settings (button that opens the existing font picker: fonts folder or built-in ones; empty = the game's font), and external fonts are rasterized at the chosen size (`BBSFontManager.getTextRenderer(id, scale)`, used by `Batcher2D.getDefaultTextRenderer`). Limits: the size does not apply to the game's own font nor to built-in fonts, and 2.2's RTL shaping (`RtlFontManager`, Arabic) is not part of it. Not ported: `link_ui_scale_to_game` and the independent BBS GUI scale (`BbsGuiScale`): 3.0 sets the game's GUI scale while the screen is open and restores it on close (`UIScreenScale`), which is 2.2's linked mode; the independent scale would change the framebuffer and mouse coordinates of the whole UI; in-game verification pending. Audit 2026-12-14: the linked GUI scale is what 3.0 already does and the independent one is left out on purpose; what is not covered is the right-to-left text, which is the row below |
| ✅ | Presets grid prefs | `presetsGrid*` | `presets_grid_panel`, `presets_grid_trackers` and `presets_grid_cell_size` are in `BBSSettings` with the same keys as 2.2 (the earlier "missing" was stale; see the presets grid row of Block M) |
| ✅ | Model-block panel layout / categories / animation distance | `modelBlockPanelLayout`, `modelBlockCategoriesPanelEnabled`, `modelBlockAnimationStateDistance` | Ported (see Block F) |
| ✅ | Structure picker reach prefs | `structurePickerReach*` | See Block **A** |
| ✅ | Block picker default mode | `blockPickerDefaultMode` | See Block **A** |
| ✅ | Discord presence settings | `discordPresence`, `discordApplicationId` | See Block **G**: both settings are in, `discord_presence` off by default |
| ✅ | In-memory clipboard / save-as-compatible | `usingInMemoryClipboard`, `saveAsCompatible` | In-memory clipboard ported (`editor.using_in_memory_clipboard`, off by default, Editor › Layout): with it on, data copied with a verification key (clips, keyframes, forms, …: `Window.setClipboard(MapType, key)`) stays in the session and is never written to the system clipboard, and `Window.getClipboardMap(key)` only reads that copy; with it off the behavior is as before (the system clipboard). Like 2.2, plain lists and text (`getClipboardList`, transform copies) still use the system clipboard; in-game verification pending. Save-as-compatible is back since 2027-01-01 (`compatibility.save_as_compatible`, off by default), but for 3.0 and not for 2.2: the Limit Rotation constraints are saved also as the limits of 3.0 (`CompatibleLimits`, [constraint-modifiers-blueprint.md](../architecture/constraint-modifiers-blueprint.md) section 11); in-game verification pending. What the one of 2.2 did is not ported on purpose: it rewrites films on save so older builds (2.2) can open them (opacity mirrored into the color alpha, legacy paint / glow / light tracks, integer keyframes, form lighting as the old world-influence float, unknown keyframe types dropped); 3.0 is a rewrite with its own formats and the migration only goes from 2.2 to 3.0, so down-converting on save is out of scope (the shared library plan also rules out converting data down for older versions) |
| ✅ | Texture picker item size / default path | `texturePickerItemSize`, `textureDefaultPath` | Item size is covered by the texture browser of the picker: `TextureBrowserPreferences` saves the cell size, the view mode and the sort per folder, which is more than 2.2's single global size, so no setting was added. Default path ported (`appearance.texture_default_path`, Appearance › Models, empty by default): when the picker opens with no texture it starts in that folder (`UITexturePicker.getDefaultFolder`; if the value is a texture its folder is used, and a folder that no longer exists falls back to the root of the assets). With the setting empty it opens at the root as before; 2.2's "last visited path" fallback was not ported; in-game verification pending |
| ✅ | Soft transparency backfaces / noshading opaque | `softTransparencyBackfaces`, `noshadingOpaqueForms` | Present (settings group "Iris improvements"; not yet verified in game) — see [soft-transparency-iris-improvements-blueprint.md](../architecture/soft-transparency-iris-improvements-blueprint.md) |
| ✅ | Armor opacity toggles (form and per limb, animatable) and soft armor | `armorOpacity` on `ModelForm` and `PoseTransform`, `SoftArmorPolicy` | Present (default off: armor stays opaque; not yet verified in game) — see [procedural-poses-and-soft-armor-blueprint.md](../architecture/procedural-poses-and-soft-armor-blueprint.md) |
| ⏸ | Draw Order modifier (manual sort-order bias for soft parts) | planned modifier capability + `ModelFormSoftDraw` / `SoftArmorDeferred` consumers | Blueprint only; waits for the modifiers branch merge — see [draw-order-modifier-blueprint.md](../architecture/draw-order-modifier-blueprint.md). Paused on purpose (decision 2026-12-14): it is still to be decided whether it goes in now or in a later version |
| ✅ | Leash and Fishing line modifiers (new in 3.0, not in 2.2) and their capture | `bbs:leash`, `bbs:fishing_line` | LS0 and RP1–RP8 of [rope-modifiers-blueprint.md](../architecture/rope-modifiers-blueprint.md); render layers on ropes (RP6) tested in game |
| ⏳ | Smear Frames modifier (new in 3.0.1, not in 2.2) | `bbs:smear_frames` | Simple mode on every form with a body, and on the copies of a Trail and an Array; Curved on the models made of limbs and on what they wear and hold (SF0–SF7b of [smear-frames-and-motion-lines-blueprint.md](../architecture/smear-frames-and-motion-lines-blueprint.md)); Curved is next; not yet verified in game |
| ⏳ | Motion Lines modifier (new in 3.0.1, not in 2.2) | `bbs:motion_lines` | Lines behind what moves fast, on every form with a body, by form and by limb, with render layers, shadows and copies (ML1 to ML4, done, of [smear-frames-and-motion-lines-blueprint.md](../architecture/smear-frames-and-motion-lines-blueprint.md)); not yet verified in game |
| ✅| Replay groups (folders with their own tracks, only the tracks common to all members) | `Replay.isGroup`, `Replay.group`, group tracks of `UIReplaysEditor` | Phases RG0–RG6 all done (data, list, render, tracks, copy and 2.2 import, capture of mobs into groups; in-game check pending); prerequisite of the mob capture overlay; phases RG0–RG6 in [replay-groups-blueprint.md](../architecture/replay-groups-blueprint.md) (RG0 written and signed off) |
| ✅ | Right-to-left text (Arabic, Persian, Urdu) | `text/RtlTextEngine`, `ArabicShaper`, `RtlAwtTextRenderer`, `RtlFontManager` (about 1,200 lines) + bundled `vazirmatn-regular.ttf` | Ported 2026-12-14 (reviewed in code, not played yet): `ArabicShaper` and `RtlVisualOrder` in `text` (pure Java: contextual forms, lam-alef ligatures, bidi order), `RtlTextEngine` (the languages `fa_ir`, `ar_ar`, `ur_pk`, and the shaped fallback), `RtlAwtTextRenderer` (Java2D `TextLayout` baked into dynamic textures, cached, with `§` colour codes, sharp at the GUI scale) and `RtlFontManager`, with the bundled `vazirmatn-regular.ttf`. Hooked in `FontRenderer` (width, height, wrap, limit to width) and in `Batcher2D.text`; the font size follows `ui_font_size`. Differences: the alpha of a label is applied when it is drawn, not baked, and the font chosen in `ui_font` does not apply to these languages (the bundled one always draws them). Not covered: Hebrew, whose letters need no shaping but do need the order, and the bundled font has no Hebrew glyphs |
| ✅ | Record mob sounds (new in 3.0, not in 2.2) | option `record_sounds` of the mob capture | Done (MS1–MS4; detection, clip creation and playback tested in game): sound clips on the replay of a captured mob when it makes a sound, except footsteps; phases MS1–MS4 in [mob-capture-blueprint.md](../architecture/mob-capture-blueprint.md#10-mob-sounds-phases-ms1ms4) |
| 🟨 | NBT and tracked-data tracks of captured mobs (new in 3.0, not in 2.2) | `film.capture.nbt`, `MobNbtCapture`, `NbtTrackMenus` | Phases MD0–MD9 and TP of [mob-data-tracks-blueprint.md](../architecture/mob-data-tracks-blueprint.md) implemented; not verified in game (checklist in its section 34) |
| ✅ | Outline modifier (form and limb scope) replacing the outline properties of model forms, with migration | `IOutlineModifier`, `OutlineTable`, `ModelOutlineRenderer` consuming it | Blueprint; O0 ✅ (findings), O1 ✅ (domain and type), O2 ✅ (form scope drawn, panel), O3 ✅ (limb masks), O4 ✅ (migration, properties removed), O5 ✅ (closure) — see [outline-modifier-blueprint.md](../architecture/outline-modifier-blueprint.md) |
| ✅ | Soft transparency for BOBJ (emoticon) models: form sorting and per-bone alpha by weights | `BobjSoftDraw`, `BOBJVertexAlpha`, `BOBJModelVAO` alpha attribute | Present (B0–B4: form sorted in the soft queue, per-bone alpha through the weights; not yet verified in game) — see [bobj-soft-transparency-blueprint.md](../architecture/bobj-soft-transparency-blueprint.md) |
| ✅ | Fluid realistic model interaction | `fluidRealisticModelInteraction` | Ported 2026-12-14 (compiled, not played yet), decision of the developer: option 1, current pose only. New `FluidBoneContacts` (`forms/renderers/fluid`) and the setting `fluid_realistic_model_interaction` (Replays, off by default). In a film, an actor with bones no longer makes the ripples of its box: the world positions of its bones plus the centre of each cube of a model (not the triangles of meshes or the vertices of BOBJ, which 2.2 sampled and cost the most) are followed from frame to frame and each one that crosses the surface makes a ripple. At most 48 points per actor (an even share when there are more), 16 actors, 24 new ripples per frame and 128 kept; the ripples stay 70 ticks, as the box ones do. The history only follows the order of playing: scrubbing back or jumping more than 40 ticks starts it again. Actors without bones keep the box, and the setting off keeps the 3.0 behaviour. Strings in the 22 languages written by hand (not natively reviewed). Not covered: the live world entities, which keep their box
| ✅ | Pick limb texture | `pickLimbTexture` | Not ported on purpose: in 2.2 it is only a visibility switch (on by default) that hides the bone texture button of the pose editor and the texture button of the model form panel. In 3.0 the bone texture is `UIBoneTexture`, a control of the dynamic layout of the pose editor and of the pose keyframe editor (it hides itself for mobs and for models without bones), and the model texture button is always visible, so a switch would add no feature and, as in 2.2, would leave no way to change the model texture from those panels |
| ✅ | Model PBR panel controls | `modelPbrPanelControls` | Not ported on purpose: in 2.2 it only shows or hides the normal / specular intensity controls in the form panels (off by default; the tracks are always there). In 3.0 the model form panel always shows them (`UIModelMaterials`, with the per-material list) and the tracks exist (`ModelMaterialTracks`), so a switch would only hide a central part of the materials section. 3.0's billboard, extruded and mob forms have no PBR intensity values at all, which is a separate gap (next row), not something this setting covers |
| ✅ | PBR intensity on billboard / extruded / mob forms | `pbrNormalIntensity`, `pbrSpecularIntensity` on `BillboardForm`, `ExtrudedForm`, `MobForm` | Ported: `pbr_normal_intensity` and `pbr_specular_intensity` (same ids and 0–4 range as 2.2, so the data and tracks of a 2.2 film load) are on `BillboardForm` (so `VideoForm` too), `ExtrudedForm` and `MobForm`, with a Normal / Specular trackpad pair in their panels (always shown, with the existing labels) and tracks titled by `ModelMaterialTracks`. They are applied the way a model form applies its materials, as uniforms (`MaterialUniformScope`) in the program that draws: `TexturedQuadPass.drawQuad`, `ExtrudedFormRenderer.drawModel` and, for a mob, every program its layers end up with (`MobPbrIntensity`, set in the layer hook of `MobEffectDraw.setupLayerHijack` and given back when the draw ends). It only has an effect under a shader pack that reads `_n` / `_s`. Limits: the glint and shell passes and the picking draw do not take it; a layer whose program the pack swaps after the hook would not get it; in-game verification pending with a pack |
| ✅ | Background brightness / colored background | `backgroundBrightness`, `coloredBackground` | Colored background is covered by `appearance.colored_ui` (same meaning: surfaces tinted with the primary color or neutral gray). Brightness ported (`appearance.background_brightness`, 0.5–1.5, 1 by default, Appearance › Theme): it moves the surfaces toward black or white (`Colors.shade`, same maths as 2.2's `applyBackgroundBrightness`) in the theme surfaces (`chromeSurface`, `baseSurface`, `raisedSurface`, `deepSurface`, `sunkenSurface`), in the colored / neutral tones (`surfaceDark`, `surfaceLight`, `surfaceRecessed`) and in the three neutral tones that chrome uses directly (the `SURFACE_*` constants are now private, read through `neutralDarkest()`, `neutralDark()` and `neutralLight()` so they follow the slider); dividers and outlines keep their tone (`outlineFor` still steps from the surface). Limit: colors that some panel hardcodes outside these accessors do not follow the slider; in-game verification pending |
| ✅ | Hide setting descriptions | `hideSettingDescriptions` | Not ported on purpose: 2.2 shows each setting's description as visible text under its title and the setting switches back to a compact row, while the 3.0 settings row (`UIValueFactory.column`) is always compact and the description only appears as a hover tooltip (`commetTooltip`), so there is nothing to hide. If visible descriptions are ever wanted, they would be an opt-in "Show descriptions" setting, not this one |
| ✅ | Audio waveform visible (2.2 single flag) | `audioWaveformVisible` | Parity checked: 3.0 splits it into `waveform_visible_preview` and `waveform_visible_keyframes` (plus `waveform_preview_combined`) |

---

## 5. Suggested ordered phases

| Phase | Focus | Blocks |
|-------|--------|--------|
| **P0** | Keep foundations green | Shell rows in L / film core |
| **P1** | **Modifiers / variables API** (registry, stack, timelines, scopes) | **J** (core first; types can follow) |
| **P2** | Film chrome parity (toolbars / gizmo bar) | **K** (parallel with late P1) |
| **P3** | Film / editor UX settings & guides | **O** |
| **P4** | Replay recording UX (quick replay, mob capture) | **N** |
| **P5** | Form editor UX widgets | **M** |
| **P6** | Integrations (low coupling) | **G** |
| **P7** | World tools | **A** |
| **P8** | Model-block property parity | **F** |
| **P9** | HUD clips + VideoForm | **C**, part of **D** |
| **P10** | FluidForm / LightForm | **D** |
| **P11** | **VFX modifier types** (paint / glow / color / outline / illusion) + color-masks pipeline | **B** (requires **J**) |
| **P12** | Action clip gaps | **E** |
| **P13** | Model suite + IK / LookAt / PhysBone | **I** |
| **P14** | Productivity (render queue, cross-world, world props) | **H** |
| **P15** | Shell extras (document tabs, news, supporters, particles discoverability) | **L** |

> **Note:** First-party modifier *types* under **B** can start as soon as **J** core (registry + stack + one timeline path) is usable; do not wait for every **J** row.

---

## 6. Camera / clip registry quick map

| Clip family | Status |
|-------------|--------|
| Idle / Dolly / Path / Keyframe | ✅ |
| Translate / Angle / Drag / Shake / Math / Look / Orbit / Remapper / DollyZoom / Entity | ✅ |
| Tracker (static placement, plus the 2.2 keyframe mode: animated offset, angle, fov, target and attachment, and camera-to-offset editing) | ✅ |
| Audio / Subtitle / Curve / Image / Video | ✅ |
| EffectsClip (3.0) | ✅ |
| Hotbar / HUD | ✅ (`4e94f1c`, `ee270b1`) |
| BossBar | ✅ ([clip documentation](../BOSS_BAR_CLIP.md)) |
| ScreenNode | ❌ |
| Discrete Color / Vignette / Letterbox / Grain / Eye / Cinematic | ✅ (covered by EffectsClip, by design) |

---

## 7. Maintenance

- Flip icons in the same PR as the code.
- New 2.2 discoveries → new row under the right block (do not silently drop).
- Exclusion changes → update §2 and any ❌ rows.
- After a subsystem lands, optionally add an architecture deep-dive when asked.
- Re-run settings-field / UI-class diffs when claiming **O**, **M**, or **N** — those surfaces drift.
- When claiming **J** or **B**, sync ownership notes in `master_color_masks_plan.md` / modifiers docs so they do not contradict this roadmap.

---

## 8. Quick start

1. Read FEATURE-RULES + `code-organization.md`.
2. Claim a §4 block.
3. Use 2.2 only as behaviour reference.
4. Update this file’s icons with the PR.

---

## 9. Second-pass findings worth calling out

These were easy to bury inside larger groups; they are now first-class rows:

| Finding | Why it matters | Block |
|---------|----------------|-------|
| Configurable viewport / gizmo / **timeline** toolbars | Day-to-day film productivity; 3.0 strip is fixed | **K** |
| **Quick replay** overlay | Fast in-playout replay switching | **N** |
| **Document tabs** bar | Multi-document chrome across editors | **L** |
| World properties / World dropdown | Lighting/time/weather without leaving BBS | **H** |
| Favorite form categories + order overlays | Form palette UX | **M** |
| Form color / paint / outline / illusions | Land as **modifier types** (not old form UI); stack + limb targets | **J** → **B** |
| Color-masks render order (2.2 remake plan) | Keep pipeline guidance; rewrite ownership/UI for modifiers | **B** + `master_color_masks_plan.md` |
| Safe margins, replay HUD, actor-pause prefs | Small settings with big UX impact | **O** |
| Mob-capture recording overlays + auto-capture prefs | Replay acquisition workflow | **N** |
| News / supporters / title films / addons | Shell marketing & community chrome | **L** |
| Particle status icons + discoverability | Particles exist but are hard to find | **L** |

## 10. Restored progress ledger (2026-10-06)

This ledger restores the previously requested progress audit using commit evidence. Rows describe the capability actually implemented; missing legacy settings, toolbar variants and unrelated features remain open above. The Git history and available stash do not contain the earlier uncommitted roadmap edits, so this is a reconstruction rather than an exact recovered blob.

| Status | Landed capability | Evidence | Block / scope |
|--------|-------------------|----------|---------------|
| ✅ | Vanilla player action/pose tracks, categorized editable actions and elytra rendering | `f950bd6` | N / replay and morph |
| ✅ | Actor playback of vanilla actions | `4fde5c2` | H / N |
| ✅ | Semantic track categories/colors, body-part hierarchy and model labels | `13beb04` | M / N |
| ✅ | Replay position/rotation editing with current-frame gizmo keyframes | `7d212f7` | N |
| ✅ | Blinking deferred pose pre-keyframes and default-enabled preference | `9210bbb` | M / O |
| ✅ | Addon API v2 and reusable addon template | `11c8a15` | Addon infrastructure; separate from L's addons overlay |
| ✅ | CML fork identifier for portable addons | `deccded` | Addon infrastructure |
| ✅ | Film model picking without viewport truncation | `0fedc02` | K / N |
| ✅ | Actor synchronization, lifecycle and item interactions | `079aec8` | H / N |
| ✅ | First-person hand/item and external camera bobbing | `d58b3fc` | N; legacy preference parity remains partial |
| ✅ | Expanded recorded actions, projectile launches, pickup/inventory state and action menu organization | `747fa9b` | E / N; does not complete Close container or Mob death clip rows |
| ✅ | Sodium 0.8 / Iris 1.8.14 adapter compatibility on Minecraft 1.21.1 | `1e01d21` | Rendering adapter compatibility |
| ✅ | Actor model shadows in shader passes | `5dcb313` | H / rendering adapters |
| ✅ | Localized UI Creator labels | `25c595c` | L / localization |
| ✅ | Animated Hotbar/HUD clip and compact inventory properties | `4e94f1c` | C |
| ✅ | Shared transform editor and improved clip property layouts | `ee270b1` | C / K; [clip property architecture](../CLIP_PROPERTIES.md) |
| ✅ | Persistent expansion preferences for every `UISection`, including body parts | `5f4b5f6` | M / O; [section preference architecture](../UI_SECTION_PREFERENCES.md) |

| ✅ | Authored BossBar/HUD clip, reusable HUD layout/content bindings and scoped renderer | Current implementation; [BossBar documentation](../BOSS_BAR_CLIP.md) | C |

**BossBar delivered:** Block C now includes its model, renderer, editor, localization and client verification. See [BossBar clip plan](bossbar-clip-plan.md). Remaining unrelated Block C clips stay pending.

## 11. Progress since the 2026-10-06 ledger (audited 2026-11-05)

| Status | Landed capability | Evidence | Block / scope |
|--------|-------------------|----------|---------------|
| ✅ | Native model settings editor, geometry editor with bones, UV workspace and drag-and-drop hierarchy | `71cd678e`, `8da57800`, `ee8c7fbc`, `13f7d62c` | I |
| ✅ | IK and physics tabs restored in the form editor; IK controls for player models | `d3e16a2a`, `598f3234` | I / M |
| ✅ | A color for each IK target and any bone as a controller, for every model form; in-game check pending | [rig-controls-blueprint.md](../architecture/rig-controls-blueprint.md) | I / M |
| ✅ | IK bones and presets (`ik`, `ik_legs`) for the four emoticons, from the `dev` branch of BBS FS; in-game check pending | [rig-controls-blueprint.md](../architecture/rig-controls-blueprint.md) | I / M |
| ✅ | On-demand home news, unread indicator and one-time priority announcements | `f78df066`, `1669e532`, `0f8f9aaf` | L |
| ✅ | Transient document tabs and native addon menus | `2e0b4640` | L |
| ✅ | Opt-in merged Actors + Properties panel with remembered placement, live toggle and persisted divider | M0–M5 in [replay-panels-merge-blueprint.md](../architecture/replay-panels-merge-blueprint.md) | O / N |
| ✅ | Atomic film saves and deferred (off-render-thread) writes with ordered, flushed writer | `CompressedDataStorage`, `DeferredWriter` | H / shell |
| ✅ | Film editor fixes: no entrance fade on tab switches, dock drop onto a panel's own stack, scrub limb swing in both directions, timeline tick labels on a fixed grid, tab tooltips only when the name is cut | session fixes (2026-11) | K / N |
| ✅ | Tracker clip keyframe mode ported from 2.2: nine animatable channels with per-component fallback to the static values, blending between targets and attachments, the shared `TrackerFrame` (forward placement and its inverse), the keyframe editor with actor and bone pickers, and flying or orbiting the camera to author the offset and angle (or keyframes at the playhead). In-game verification pending | `TrackerClip`, `TrackerClientClip`, `TrackerFrame`, `UITrackerClip`, `UITracker*KeyframeFactory` | C / K |
