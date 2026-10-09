# Sky curves and celestial alignment (1.21.1)

Approved scope: synchronize rotated celestial geometry, shader atmosphere and lighting; complete the chroma sky group without changing existing film channel IDs.

The domain uses typed Boolean, Color and Double keyframe channels. The rendering adapter resolves overrides from the active camera context without mutating global settings. UICurveClip groups the five chroma channels with existing localized settings labels.

Iris adapters register a frame uniform and transform only recognized solar vector constructors after preprocessing. The AST pass must be idempotent, preserve other shader expressions and leave unsupported sources unchanged. Vanilla, BSL and Complementary require runtime verification. Minecraft clouds and shader-generated clouds are separate rendering paths.

Affected boundaries: CurveClip/ValueChannels (typed data), BBSRendering (override resolution), chroma render hooks (consumers), UICurveClip (presentation), Iris solar transformer and mixins (engine adapter). Legacy 2.2 is a behavioral reference only. No Gradle changes or changes to screen clips.

Validation: build, typed channel round trip, AST matching/idempotence, isolated client shader reload and solar alignment captures. Shader-specific procedural clouds are outside the vanilla cloud toggle contract.

## Legacy vanilla curve audit

| CML 2 behavior | CML 3 status |
| --- | --- |
| Brightness | Existing brightness channel |
| Time of day | Existing sun_rotation channel |
| Weather | Existing weather channel |
| Celestial path yaw | Existing sun_path_rotation, now also applied to recognized pack solar vectors |
| Chroma sky | Enabled, color, terrain, Minecraft clouds and billboard distance channels |
| Shader shadow opacity | Pack-dependent feature pending separate recovery |

The legacy global model-block chroma setting is separate from the five-field sky track and is not introduced by this change.

## Rendering boundaries

ChromaSkyRenderer owns the fallback plane, cancels the active model-view matrix, and derives its dimensions from the active projection, including film FOV and aspect ratio. BBSModClient only invokes the adapter. Enabled chroma and a positive distance render the plane independently of terrain visibility; nearer terrain remains visible through depth testing.

Solar integration currently recognizes BSL v10 and Complementary Reimagined r5.8.1 solar constructors. Other packs keep their original sources; this does not establish universal shader support.

## Verification (2026-10-07)

- Full Gradle build passed; focused solar AST checks passed.
- Isolated Minecraft 1.21.1 client: vanilla, BSL 10.1.3 and Complementary Reimagined 5.8.1, solar yaw 0/60/120 and -135/0/135 degrees, no shader compilation or GL errors.
- Complementary cloud-free captures show a complete solar disk and aligned atmospheric glow at positive and negative yaw.
- Chroma overrides and Boolean serialization verified without mutating the global enabled setting; the five-channel UI group retains its collapse state on refresh.
- Camera-facing chroma plane covers the complete preview with the active projection.
- Localization parity passed; new cloud labels resolved on runtime switching across all 22 locale files.
- Existing brightness, weather, time-of-day and celestial-yaw channels remain available; shader shadow opacity remains deferred.

## Follow-up: combined film regression

User captures show diagonal clipping with an image/HUD combination, repeated replay rendering with hidden terrain, and a missing image when terrain is enabled. Previous isolated sky tests did not cover this combination.

Confirmed code defects: the hidden-terrain hook submitted BBS replays for every terrain layer, and RenderPassState restored an old element-buffer binding even when Minecraft had updated the VAO's cached sequential index-buffer selection inside the scope. Replay submission now occurs only for the solid layer; the VAO-owned element binding is preserved. The user clarified that the missing image was the chroma fallback plane. Its terrain restriction has been removed, and the setting description updated in all 22 locales.

Follow-up verification: full Gradle build and localization parity passed. A live Minecraft buffer check alternated QUADS and TRIANGLES across RenderPassState and verified the bound element buffer against Minecraft's cached sequential buffer. An isolated film combined three replays, glow, a rotated four-color image and a hotbar. Vanilla, BSL 10.1.3 and Complementary Reimagined 5.8.1 were checked with chroma off, chroma with hidden terrain, and chroma with visible terrain. Captures show intact image corners, three replays and the chroma plane in both terrain states. A further Complementary capture shows the complete sun with the image and HUD active. No GL errors occurred in the nine rendering checks.

Runtime language switching also resolved the updated billboard description against each of the 22 source translations, with no English fallback substitutions.
