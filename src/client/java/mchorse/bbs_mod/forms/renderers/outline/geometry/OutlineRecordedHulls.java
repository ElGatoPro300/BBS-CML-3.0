package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAOData;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.effects.color.render.ModelSurfaceColorPass;
import mchorse.bbs_mod.effects.color.render.PackBodyMask;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Supplier;

/**
 * The Outline (Geometry) of the forms that the game draws through a vertex consumer and that do not move (a block, an item). What the game draws is recorded once into a
 * {@link OutlineRecordedMesh} by the form that owns it (see {@link OutlineBlockHulls} and {@link OutlineItemHulls}), in the space of the form, and kept by the key the form gives (a
 * block state, a model of an item and how it is held): a limited number of them are, and the VAO of each width of each. The hull of the triangles ({@link OutlineRecordedHull}) is drawn, from the
 * outermost layer to the innermost, after the form, as the one of a BOBJ mesh is: with the front faces culled, so what is seen is the far side and its rim peeks out past the form. A mesh
 * that is a flat sprite (a generated item, when the form asks for it) is outlined by the flat pass instead, from the silhouette of the sprite ({@link OutlineFlatQuad}). Picking and the
 * shadow map draw nothing. Render thread only.
 */
public final class OutlineRecordedHulls
{
    /** The block states kept and the widths kept for each. */
    private static final int MAX_STATES = 128;
    private static final int MAX_WIDTHS = 4;
    private static final float STEP = 64F;
    /** The opacity from which a form hides the far faces of its own hull by itself (the policy of the soft queue: it writes depth). */
    private static final float OPAQUE = 0.999F;

    private static final Map<Object, Handle> ENTRIES = new LinkedHashMap<>(16, 0.75F, true);
    /** The hulls that the forms keep themselves (see {@link #own}), so a resource reload frees their VAOs too. */
    private static final Set<Handle> OWNED = Collections.newSetFromMap(new WeakHashMap<>());

    private OutlineRecordedHulls()
    {}

    /** The hull of a state (or none, when the block draws nothing) and its VAO for each width. */
    public static final class Handle
    {
        /** The hull, or {@code null} for a flat sprite or for a form that draws nothing. */
        private final OutlineRecordedHull hull;
        private final OutlineFlatQuad flat;
        private final LinkedHashMap<Integer, Shell> shells = new LinkedHashMap<>(4, 0.75F, true);
        /** The side each vertex is on (the order of the faces of a cube), from the dominant axis of its normal: the Faces mode paints by it. */
        private byte[] sides;

        private Handle(OutlineRecordedHull hull, OutlineFlatQuad flat)
        {
            this.hull = hull;
            this.flat = flat;
        }

        private Shell shell(float width)
        {
            int key = Math.round(width * STEP);
            Shell shell = this.shells.get(key);

            if (shell == null)
            {
                int total = this.hull.vertexCount();

                if (this.sides == null)
                {
                    this.sides = OutlineFaceSelection.sidesOf(this.hull.normals());
                }

                ModelVAO vao = new ModelVAO(new ModelVAOData(this.hull.restPositions().clone(), this.hull.normals().clone(), new float[total * 4], this.hull.texCoords().clone()));
                float[] positions = this.hull.extrude(key / STEP / 16F);

                vao.updateGeometry(positions, this.hull.inward());
                vao.setSides(this.sides);
                shell = new Shell(vao, positions);
                this.shells.put(key, shell);
                this.trim(shell);
            }

            return shell;
        }

        private void trim(Shell keep)
        {
            Iterator<Shell> iterator = this.shells.values().iterator();

            while (this.shells.size() > MAX_WIDTHS && iterator.hasNext())
            {
                Shell eldest = iterator.next();

                if (eldest == keep)
                {
                    break;
                }

                iterator.remove();
                eldest.vao.delete();
            }
        }

        /** Frees the VAOs; they are made again if the hull is drawn again. */
        public void delete()
        {
            for (Shell shell : this.shells.values())
            {
                shell.vao.delete();
            }

            this.shells.clear();
        }
    }

    /** The hull at one width: its VAO and the positions it was given, which the colors of a gradient are measured at. */
    private record Shell(ModelVAO vao, float[] positions)
    {}

    /**
     * Draws the outline of a form, after it.
     *
     * @param key        what the mesh is kept by (it needs {@code equals} and {@code hashCode}): the same key must be the same mesh
     * @param source     records what the form draws (called once for a key), in the space of the stack
     * @param sprites    whether a mesh that is a flat sprite (a generated item) is outlined by the flat pass, from the silhouette of its texels
     * @param bounds     the box of the form in the space of the mesh, where the gradient and the rainbow are measured
     * @param stack      the stack the form is drawn with
     * @param opacity    the opacity the form is drawn with
     * @param light      the light the form is drawn with
     * @param writeDepth whether the hull writes depth (a draw replayed from a queue leaves it to the queue)
     * @param picking    whether the draw is a picking pass: nothing is drawn
     */
    public static void draw(Form form, Object key, Supplier<OutlineRecordedMesh> source, boolean sprites, ColorBounds bounds, MatrixStack stack, float opacity, int light, boolean writeDepth, boolean picking)
    {
        List<OutlineGeometryLayer> layers = OutlineImmediateLayers.layersOf(form, picking);

        if (layers.isEmpty() || opacity <= 0F)
        {
            return;
        }

        drawHandle(entryOf(key, source, sprites), layers, form, bounds, stack, opacity, light, writeDepth, picking);
    }

    /**
     * A hull that the form keeps itself, for a mesh too big to share the cache with the others (a structure): the form frees it with {@link Handle#delete} when it is not needed.
     *
     * @return the hull of the mesh, which is not a flat sprite
     */
    public static Handle own(OutlineRecordedMesh mesh)
    {
        Handle handle = new Handle(new OutlineRecordedHull(mesh), null);

        OWNED.add(handle);

        return handle;
    }

    /** Draws the outline of a form from a hull that it keeps (see {@link #own}), after the form; the arguments are those of the other {@code draw}. */
    public static void draw(Form form, Handle handle, ColorBounds bounds, MatrixStack stack, float opacity, int light, boolean writeDepth, boolean picking)
    {
        List<OutlineGeometryLayer> layers = OutlineImmediateLayers.layersOf(form, picking);

        if (layers.isEmpty() || opacity <= 0F)
        {
            return;
        }

        drawHandle(handle, layers, form, bounds, stack, opacity, light, writeDepth, picking);
    }

    /** @return the GL id of the atlas of the blocks and the items, which the UV of the recorded meshes read */
    private static int atlas()
    {
        return MinecraftClient.getInstance().getTextureManager().getTexture(SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE).getGlId();
    }

    private static void drawHandle(Handle handle, List<OutlineGeometryLayer> layers, Form form, ColorBounds bounds, MatrixStack stack, float opacity, int light, boolean writeDepth, boolean picking)
    {
        GlintTable glint = picking ? null : GlintModifierPlans.tableOf(form);

        if (handle.flat != null)
        {
            drawFlat(handle.flat, layers, glint, stack, opacity, light);

            return;
        }

        if (handle.hull == null)
        {
            return;
        }

        /* A form that is not opaque does not hide the far faces of its own hull: the silhouette of the form is a mask that does */
        int mask = opacity < OPAQUE || handle.hull.isSeeThrough() ? maskOf(handle, stack) : 0;
        int cull = GL11.glGetInteger(GL11.GL_CULL_FACE_MODE);
        Matrix4f base = new Matrix4f(stack.peek().getPositionMatrix());
        int atlas = atlas();

        GL11.glCullFace(GL11.GL_FRONT);

        try
        {
            OutlineImmediateLayers.runPainted(layers, writeDepth, (program, pack, layer) ->
            {
                OutlineLayerPaint paint = new OutlineLayerPaint(program, pack, bounds, true, null, null, mask, light, null, atlas, base);

                paint.drawLayer(stack, shellDraw(handle, paint, layer), true, layer.style(), layer.inflate(), opacity);
            });

            glow(handle, layers, bounds, stack, opacity, light, mask, base);
            glint(handle, layers, glint, stack, opacity, light, mask, writeDepth, atlas);
        }
        finally
        {
            GL11.glCullFace(cull);

            if (mask != 0)
            {
                RenderSystem.setShaderTexture(3, 0);
            }
        }
    }

    /** The geometry of a layer for the painter: the hull at the width of the layer, with the colors or the coordinate of the gradient the painter asks the vertices to carry. */
    private static OutlineLayerPaint.ShellDraw shellDraw(Handle handle, OutlineLayerPaint paint, OutlineGeometryLayer layer)
    {
        Shell shell = handle.shell(layer.inflate());
        int count = layer.style().walls() ? handle.hull.vertexCount() : handle.hull.firstWall();

        return (program, matrices, r, g, b, a, light, overlay, faces) ->
        {
            OutlineGradientPaint.Vertices painted = faces == null ? paint.vertices() : null;
            boolean byUv = painted != null && painted.byTexture();

            if (faces != null)
            {
                shell.vao().useFaceColors(faces);
            }
            else if (byUv)
            {
                shell.vao().useVertexUv(OutlineGradientPaint.vertexUv(painted, shell.positions()));
            }
            else if (painted != null)
            {
                shell.vao().useVertexColors(OutlineGradientPaint.vertexColors(painted, shell.positions()));
            }

            try
            {
                ModelVAORenderer.renderRange(program, shell.vao(), matrices, r, g, b, a, light, overlay, 0, count);
            }
            finally
            {
                if (byUv)
                {
                    shell.vao().clearVertexUv();
                }
                else if (faces != null || painted != null)
                {
                    shell.vao().clearFaceColors();
                }
            }
        };
    }

    /**
     * The halo of the outline: every distinct intensity, radius and tint of glow that some layer asks for is one capture of the glow of the mod (a halo target, blurred and added after the shader
     * pack), with only the layers that ask for it, each in its own color; with the bloom of a pack the positive glow is the emission of the layer, drawn with it. Not the emission of the form.
     */
    private static void glow(Handle handle, List<OutlineGeometryLayer> layers, ColorBounds bounds, MatrixStack stack, float opacity, int light, int mask, Matrix4f base)
    {
        boolean packEmission = OutlineGeometryRenderer.packEmission();
        Set<List<Object>> keys = new LinkedHashSet<>();

        for (OutlineGeometryLayer layer : layers)
        {
            OutlineGeometryStyle style = layer.style();

            if (style.glow() != 0F && layer.inflate() > 0F && !(packEmission && style.glow() > 0F))
            {
                keys.add(List.of(style.glow(), style.glowRadius(), style.glowTint()));
            }
        }

        boolean pack = BBSRendering.useIrisWorldEntityShader(true);

        for (List<Object> key : keys)
        {
            float intensity = (Float) key.get(0);
            float radius = (Float) key.get(1);
            int tint = (Integer) key.get(2);
            ColorPassPlan.Step step = new ColorPassPlan.Step(ColorPassPlan.Kind.GLOW, 1F, 1F, 1F, intensity, radius, ColorPassPlan.TintMode.MULTIPLY, List.of());

            Supplier<ShaderProgram> programs = pack ? GameRenderer::getRenderTypeEntityTranslucentCullProgram : VanillaFormColorPass.PLAIN;

            ModelSurfaceColorPass.renderAddedPasses(ColorPassPlan.of(step), bounds, stack, programs, new Color().set(1F, 1F, 1F, opacity), (selected, shade, lit) ->
            {
                ShaderProgram shader = selected.get();

                if (shader == null)
                {
                    return;
                }

                OutlineGlState saved = OutlineGlState.capture();
                int bound = RenderSystem.getShaderTexture(0);
                int cull = GL11.glGetInteger(GL11.GL_CULL_FACE_MODE);
                GlUniform hidden = mask != 0 && !VanillaFormColorPass.usesPack() ? shader.getUniform("UseMask") != null ? shader.getUniform("UseMask") : shader.getUniform("UseBodyMask") : null;
                int previousMask = RenderSystem.getShaderTexture(3);

                RenderSystem.enableCull();
                GL11.glCullFace(GL11.GL_FRONT);

                if (hidden != null)
                {
                    RenderSystem.setShaderTexture(3, mask);
                    hidden.set(1);
                }

                try
                {
                    for (OutlineGeometryLayer layer : layers)
                    {
                        OutlineGeometryStyle style = layer.style();

                        if (style.glow() == intensity && style.glowRadius() == radius && style.glowTint() == tint && layer.inflate() > 0F)
                        {
                            OutlineLayerPaint paint = new OutlineLayerPaint(shader, true, bounds, true, shade, OutlineGeometryRenderer.Redraw.GLOW, mask, lit, null, 0, base);

                            paint.drawLayer(stack, shellDraw(handle, paint, layer), true, style, layer.inflate(), opacity);
                        }
                    }
                }
                finally
                {
                    if (hidden != null)
                    {
                        hidden.set(0);
                        RenderSystem.setShaderTexture(3, previousMask);
                    }

                    GL11.glCullFace(cull);
                    RenderSystem.setShaderTexture(0, bound);
                    saved.restore();
                }
            });
        }
    }

    /**
     * The glint of the modifiers of the form over its outline, as the model form gives it to its shells: the hull again with the program the glint hands it (the own program of the glint,
     * or the one of the game with a shader pack), at the width of each layer, in white with the opacity of the layer, over the same geometry, so the glint covers the outline as part of the
     * form. It tests less or equal (the hull was drawn with other programs, which round a vertex differently), shows the same faces as the color (the far ones, the near ones culled),
     * stays inside the silhouette mask where there is one, and is limited to the opaque texels of the atlas by the layers that ask for the transparency (the toggle of the outline).
     */
    private static void glint(Handle handle, List<OutlineGeometryLayer> layers, GlintTable table, MatrixStack stack, float opacity, int light, int mask, boolean writeDepth, int atlas)
    {
        if (table == null || table.isEmpty())
        {
            return;
        }

        boolean anyMask = false;

        for (OutlineGeometryLayer layer : layers)
        {
            anyMask |= layer.style().alphaMask();
        }

        int texture = anyMask ? atlas : 0;
        int white = MinecraftClient.getInstance().getTextureManager().getTexture(OutlineGeometryPaint.WHITE).getGlId();
        Runnable draw = () -> GlintModelPass.render(table, opacity, GlintFamily.ENTITY, null, stack, texture, light, (selected, tint, lit) ->
        {
            ShaderProgram program = selected.get();

            if (program == null)
            {
                return;
            }

            OutlineGlState saved = OutlineGlState.capture();
            int cull = GL11.glGetInteger(GL11.GL_CULL_FACE_MODE);

            RenderSystem.enableCull();
            GL11.glCullFace(GL11.GL_FRONT);

            /* The layers of the game set the depth test themselves when they start (a render phase); the draw by hand of the hull does not, and the glint of a shader pack came out over
             * everything the hull has in front of it, as if the test were off: it is on, less or equal (the depth the hull wrote came from other programs), and writes nothing */
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(false);

            /* The silhouette of the form hides the glint where it hides the outline: the far faces of the hull are not faces the form shows, and through the texels of a leaf that are transparent
             * the glint was on them. The own program reads the mask by the scope of the pass; the program of a pack, when the patch reached it, by this one (one unit under the mask by alpha).
             * A program that cannot hide them gets no glint over a form that is see-through: a glint on faces that are not seen is worse than none */
            boolean own = program == BBSShaders.getEnchantGlint();

            if (mask != 0 && !own && !PackBodyMask.supports(program))
            {
                saved.restore();
                GL11.glCullFace(cull);

                return;
            }

            PackBodyMask hidden = mask != 0 && !own ? new PackBodyMask(program, mask, 1) : null;

            try
            {
                for (OutlineGeometryLayer layer : layers)
                {
                    float[] flat = OutlineGeometryPaint.flat(layer.style(), opacity);

                    if (flat == null || layer.inflate() <= 0F)
                    {
                        continue;
                    }

                    Shell shell = handle.shell(layer.inflate());
                    int count = layer.style().walls() ? handle.hull.vertexCount() : handle.hull.firstWall();

                    /* The own program limits the glint to the texels of the slot 1; the program of a pack does it by the mask of the glint */
                    RenderSystem.setShaderTexture(1, layer.style().alphaMask() ? atlas : white);
                    ModelVAORenderer.renderRange(program, shell.vao(), stack, tint.r, tint.g, tint.b, flat[3], lit, OutlineImmediateLayers.OVERLAY, 0, count);
                }
            }
            finally
            {
                if (hidden != null)
                {
                    hidden.close();
                }

                GL11.glCullFace(cull);
                saved.restore();
            }
        });

        /* The depth the hull wrote came from other programs (or from none, in a replay of the queue): the glint tests less or equal */
        Runnable behind = () -> GlintModelPass.beforeBody(draw);

        GlintModelPass.withBodyMask(mask, () -> GlintModelPass.withRecordedHull(behind));
    }

    /** @return the texture of the silhouette of the form, which hides the faces of the outline that are behind it, or 0 when it could not be made */
    private static int maskOf(Handle handle, MatrixStack stack)
    {
        OutlineRecordedHull hull = handle.hull;
        int count = hull.meshVertices();
        float[] rest = hull.restPositions();
        float[] uv = hull.texCoords();
        float[] drawn = new float[count * 3];
        Matrix4f matrix = stack.peek().getPositionMatrix();
        Vector3f point = new Vector3f();

        for (int i = 0; i < count; i++)
        {
            matrix.transformPosition(rest[i * 3], rest[i * 3 + 1], rest[i * 3 + 2], point);
            drawn[i * 3] = point.x;
            drawn[i * 3 + 1] = point.y;
            drawn[i * 3 + 2] = point.z;
        }

        /* A form that is see-through (leaves, glass) has the silhouette of its boxes: the texels that let the background be seen are not holes in it, or the far faces of the hull would show there */
        return OutlineMobMask.render(List.of(new OutlineMobMask.Part(handle.hull.isSeeThrough() ? 0 : atlas(), drawn, Arrays.copyOf(uv, count * 2), new int[count], count)));
    }

    /** A sprite: the flat pass draws its shell, cut to the silhouette of the texels, in the plane of the sprite. */
    private static void drawFlat(OutlineFlatQuad flat, List<OutlineGeometryLayer> layers, GlintTable glint, MatrixStack stack, float opacity, int light)
    {
        OutlineFlatImage image = OutlineFlatImage.of(atlas());

        if (image == null)
        {
            return;
        }

        Matrix4f plane = new Matrix4f().set(flat.plane());
        MatrixStack drawStack = new MatrixStack();

        drawStack.peek().getPositionMatrix().set(stack.peek().getPositionMatrix()).mul(plane);
        drawStack.peek().getNormalMatrix().set(stack.peek().getNormalMatrix()).mul(new Matrix3f(plane));
        OutlineFlatPass.drawLayers(layers, drawStack, flat.quadXY(), flat.uvXY(), image, true, light, opacity, false, null, null, ColorPassPlan.EMPTY, true);

        /* The glint of the modifiers over the outline of the sprite, as the flat forms give it */
        if (glint != null && !glint.isEmpty())
        {
            OutlineFlatWalls.glint(glint, layers, drawStack, flat.quadXY(), flat.uvXY(), image, true, opacity, light);
        }
    }

    private static Handle entryOf(Object key, Supplier<OutlineRecordedMesh> source, boolean flat)
    {
        Handle entry = ENTRIES.get(key);

        if (entry == null)
        {
            OutlineRecordedMesh mesh = source.get();
            boolean empty = mesh == null || mesh.isEmpty();
            OutlineFlatQuad sprite = empty || !flat ? null : OutlineFlatQuad.of(mesh);

            entry = new Handle(empty || sprite != null ? null : new OutlineRecordedHull(mesh), sprite);
            ENTRIES.put(key, entry);
            trim(entry);
        }

        return entry;
    }

    private static void trim(Handle keep)
    {
        Iterator<Handle> iterator = ENTRIES.values().iterator();

        while (ENTRIES.size() > MAX_STATES && iterator.hasNext())
        {
            Handle eldest = iterator.next();

            if (eldest == keep)
            {
                break;
            }

            iterator.remove();
            eldest.delete();
        }
    }

    /** Frees every hull (a resource reload or the end of the session); they are made again when a form asks. */
    public static void release()
    {
        for (Handle entry : ENTRIES.values())
        {
            entry.delete();
        }

        ENTRIES.clear();
        OutlineSilhouette.release();

        for (Handle handle : OWNED)
        {
            handle.delete();
        }
    }
}
