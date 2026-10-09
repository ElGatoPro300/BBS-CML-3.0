# UI drawing parity on Minecraft 1.21.11

The deferred GUI port removed the welcome card's inherited opacity and left both circular shadow methods empty. Rectangular shadows also changed from interpolated geometry to concentric borders. The framework files exist across master, 1.20.1, 1.20.4 and 1.21.4, but file parity does not establish behavioral parity.

Restore these contracts in the 1.21.11 adapter without changing other branches or Minecraft's GUI pipelines:

- `Batcher2D`: a scoped, multiplicative opacity applied when submitting geometry, textures and text. Preserve the existing RGB-only shorthand for text/textures before applying inherited opacity; suppress fully faded submissions rather than promoting them back to opaque.
- `GuiShadowMesh`: rectangle and circular shadow geometry submitted through the existing deferred quad mesh. Geometry, bounds and clipping share the existing `GuiQuadMesh` path.
- `UIWelcomeOverlayPanel`: one card rendering helper for entry, exit and steady state. Balance matrix and opacity scopes even if a child fails to render.

No serialized settings or UI labels change. The public drawing methods retain their signatures; `Batcher2D.opacity(float)` returns a closeable scope that restores the previous multiplier. Nested scopes multiply. Geometry capture must not mutate caller-owned meshes.

Risks: deferred draw ordering, transformed bounds, very low text alpha and scissor intersections. Verify intermediate welcome frames and exit completion, nested opacity, shadow shapes, transformed clipping and overlays in an isolated client, with shaders enabled and disabled. Compilation alone cannot certify visual parity of the full engine. CML 2.2 code is not used as an implementation source.

## Validation

`gradlew build` passed. An isolated client with a copied test world exercised welcome reveal/exit, overlay closing, vertical scrolling, icons and text. Captures were inspected with shaders disabled and with Complementary Reimagined 5.9.3 enabled under Iris. Pixel checks confirmed opacity values of 255, 127, 63, 0 and 255 across nested scopes and restoration; both circular shadow variants, rectangular shadow interpolation and transformed scissor boundaries passed. No new OpenGL error appeared in those UI runs.

This verifies the drawing contracts changed here, not every widget or every shader pack. Other version branches and tracked Gradle configuration remain unchanged.
