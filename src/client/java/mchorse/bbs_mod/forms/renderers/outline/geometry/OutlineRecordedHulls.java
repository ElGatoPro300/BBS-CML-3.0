package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAOData;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.effects.color.render.ModelSurfaceColorPass;
import mchorse.bbs_mod.effects.color.render.PackBodyMask;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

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
import java.util.function.Predicate;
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
        /* The union of the frames of an animated sprite (see OutlineAnimatedSprites), resolved the first time the flat sprite is drawn */
        private OutlineAnimatedSprites.Union union;
        private boolean resolved;
        /** The image of a sprite of its own, whatever it is (see {@link OutlineAnimatedSprites#ofAny}), for the shells of the flat pass. */
        private OutlineAnimatedSprites.Union unionAny;
        private boolean resolvedAny;
        /* The faces of the silhouette of the form, kept on the GPU the first time it is asked for (see maskOf) */
        private OutlineMobMask.Mesh mask;
        private boolean masked;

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

            if (this.mask != null)
            {
                this.mask.delete();
                this.mask = null;
            }

            this.masked = false;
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
     * @param formOpacity the opacity of the form before the Color Alpha modifiers, which the hull of each group of shells (render layers) takes its alphas from
     * @param light      the light the form is drawn with
     * @param writeDepth whether the hull writes depth (a draw replayed from a queue leaves it to the queue)
     * @param picking    whether the draw is a picking pass: nothing is drawn
     */
    public static void draw(Form form, Object key, Supplier<OutlineRecordedMesh> source, boolean sprites, ColorBounds bounds, MatrixStack stack, float opacity, float formOpacity, int light, boolean writeDepth, boolean picking)
    {
        drawGroups(form, bounds, stack, opacity, formOpacity, light, writeDepth, picking, () -> entryOf(key, source, sprites));
    }

    /** Draws the hull of the form once for each group of shells the render layers separate (once, when they do not), each with the effects and the opacity that reach it. */
    private static void drawGroups(Form form, ColorBounds bounds, MatrixStack stack, float opacity, float formOpacity, int light, boolean writeDepth, boolean picking, Supplier<Handle> handle)
    {
        /* A body that is not opaque hides nothing (a translucent one lets the far faces of the hull be seen, a hidden one has none), whatever the opacity of the shells (a Color Alpha in their own render
         * layer leaves them opaque): the silhouette of the form hides them, as for a body that is only translucent */
        boolean bodyHidden = opacity < OPAQUE;

        ShellGroupPasses.each(form, picking ? ColorPassPlan.EMPTY : VanillaFormColorPass.wholePlanOf(form), formOpacity, opacity, picking ? null : GlintModifierPlans.tableOf(form), (pass) ->
        {
            List<OutlineGeometryLayer> layers = OutlineImmediateLayers.layersOf(form, picking);

            if (layers.isEmpty() || pass.opacity() <= 0F)
            {
                return;
            }

            /* The program of a shader pack discards what has less than about a sixth of opacity (measured in game with Complementary), so a hull that fades under that vanished at once: it is drawn after the
             * frame, with the program of the mod, which has no such test (see ModelFormDrawPipeline). It loses the bloom of the pack only in that last stretch of the fade */
            if (!picking && pass.opacity() < FAINT && FlatShellRoutes.faintAfterFrame() && VanillaFormColorPass.usesPack() && OutlineAfterComposite.usesPackProgram() && deferFaint(handle, layers, form, bounds, stack, pass, light, picking, bodyHidden))
            {
                return;
            }

            drawHandle(handle.get(), layers, form, bounds, stack, pass.opacity(), light, writeDepth, picking, pass.plan(), pass.glint(), bodyHidden);
        });
    }

    /** The opacity under which the program of a shader pack drops what it draws (the alpha test of its entity programs, measured in game: a form is gone under about 0.157). */
    private static final float FAINT = 0.17F;

    /** @return whether the draw of the hull was queued for after the frame (with the program of the mod, nothing of the pack) instead of being made now */
    private static boolean deferFaint(Supplier<Handle> handle, List<OutlineGeometryLayer> layers, Form form, ColorBounds bounds, MatrixStack stack, ShellGroupPasses.Pass pass, int light, boolean picking, boolean bodyHidden)
    {
        if (pass.opacity() <= 0F || BBSModClient.getSoftTransparency().getQueue().isFlushing() || BBSModClient.getSoftTransparency().getPostComposite().isFlushing())
        {
            return false;
        }

        MatrixStack kept = SoftFlatDraw.copyOf(stack);
        Handle made = handle.get();

        return SoftFlatDraw.deferPostComposite(false, false, true, () -> SoftFlatDraw.eyeDistanceSq(kept), () -> VanillaFormColorPass.forcingNativePrograms(() -> OutlineAfterComposite.run(() ->
            drawHandle(made, layers, form, bounds, kept, pass.opacity(), light, false, picking, pass.plan(), pass.glint(), bodyHidden))));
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
    public static void draw(Form form, Handle handle, ColorBounds bounds, MatrixStack stack, float opacity, float formOpacity, int light, boolean writeDepth, boolean picking)
    {
        drawGroups(form, bounds, stack, opacity, formOpacity, light, writeDepth, picking, () -> handle);
    }

    /**
     * The contour of a form drawn through a key (a block, an item). It is asked by the renderer of the form when it submits the draw, before it is queued or drawn: a draw that is replayed from a
     * queue runs after the scope of the outline is closed.
     */
    public static void capture(Form form, Object key, Supplier<OutlineRecordedMesh> source, boolean sprites, MatrixStack stack, boolean picking)
    {
        captureContour(form, () -> entryOf(key, source, sprites), stack, picking);
    }

    /** The same for a hull that the form keeps itself (see {@link #own}). */
    public static void capture(Form form, Handle handle, MatrixStack stack, boolean picking)
    {
        captureContour(form, () -> handle, stack, picking);
    }

    /**
     * The hull of the form in the silhouette of the Visual outlines that reach the render layers of each group of shells, by the same rule as every effect: the outermost layer of the group,
     * drawn with the mask program with the front faces culled, as the hull is drawn (the far side, whose rim peeks out past the form). A sprite takes the flat way.
     */
    private static void captureContour(Form form, Supplier<Handle> source, MatrixStack stack, boolean picking)
    {
        if (picking || BBSRendering.isIrisShadowPass())
        {
            return;
        }

        OutlineGeometryTable shells = OutlineGeometryModifiers.wholeTableOf(form);

        if (shells == null || shells.isEmpty())
        {
            return;
        }

        Handle handle = source.get();

        if (handle.flat != null)
        {
            captureSprite(form, handle, stack);

            return;
        }

        if (handle.hull == null)
        {
            return;
        }

        ModelOutlineRenderer.get().captureShellDraws(shells, (membership) ->
        {
            OutlineGeometryLayer layer = OutlineFlatContour.outermost(form, membership);

            return layer == null || layer.inflate() <= 0F ? null : () -> drawMask(handle, stack, layer);
        });
    }

    /** One draw of the hull of a layer into the mask of the contour, cut to the texels of the atlas when the layer asks for the transparency. */
    private static void drawMask(Handle handle, MatrixStack stack, OutlineGeometryLayer layer)
    {
        Shell shell = handle.shell(layer.inflate());
        int count = layer.style().walls() ? handle.hull.vertexCount() : handle.hull.firstWall();
        int bound = RenderSystem.getShaderTexture(0);
        int cull = GL11.glGetInteger(GL11.GL_CULL_FACE_MODE);
        boolean culling = GL11.glIsEnabled(GL11.GL_CULL_FACE);

        RenderSystem.setShaderTexture(0, layer.style().alphaMask() ? atlas() : MinecraftClient.getInstance().getTextureManager().getTexture(OutlineGeometryPaint.WHITE).getGlId());
        RenderSystem.enableCull();
        GL11.glCullFace(GL11.GL_FRONT);

        try
        {
            ModelVAORenderer.renderRange(BBSShaders.getOutlineMask(), shell.vao(), stack, 1F, 1F, 1F, 1F, LightmapTextureManager.MAX_LIGHT_COORDINATE, OutlineImmediateLayers.OVERLAY, 0, count);
        }
        finally
        {
            GL11.glCullFace(cull);

            if (!culling)
            {
                RenderSystem.disableCull();
            }

            RenderSystem.setShaderTexture(0, bound);
        }
    }

    /** The ring of a sprite in the plane of the sprite, as the flat forms give it to the contour. */
    private static void captureSprite(Form form, Handle handle, MatrixStack stack)
    {
        OutlineFlatQuad flat = handle.flat;

        if (!handle.resolved)
        {
            handle.union = OutlineAnimatedSprites.of(flat.uvXY());
            handle.resolved = true;
        }

        OutlineAnimatedSprites.Union union = handle.union;
        OutlineFlatImage image = union != null ? union.image() : OutlineFlatImage.of(atlas());
        float[] uv = union != null ? union.uvXY() : flat.uvXY();
        Matrix4f plane = new Matrix4f().set(flat.plane());
        MatrixStack drawStack = new MatrixStack();

        drawStack.peek().getPositionMatrix().set(stack.peek().getPositionMatrix()).mul(plane);
        drawStack.peek().getNormalMatrix().set(stack.peek().getNormalMatrix()).mul(new Matrix3f(plane));

        OutlineFlatContour.captureShells(form, drawStack, flat.quadXY(), uv, image, true);
    }

    /** @return the GL id of the atlas of the blocks and the items, which the UV of the recorded meshes read */
    private static int atlas()
    {
        return MinecraftClient.getInstance().getTextureManager().getTexture(SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE).getGlId();
    }

    private static void drawHandle(Handle handle, List<OutlineGeometryLayer> own, Form form, ColorBounds bounds, MatrixStack stack, float opacity, int light, boolean writeDepth, boolean picking, ColorPassPlan formPlan, GlintTable glint, boolean bodyHidden)
    {
        /* The hull is the owner of its group (it leaves its box and its matrix for the parts that draw after it) or a part of one (it takes where its gradients are laid) */
        OutlineGradientAnchor anchor = picking || handle.hull == null ? null : OutlineGroupShells.anchorFor(form, () -> bounds, stack.peek().getPositionMatrix());

        OutlineGradientAnchor.with(anchor, () -> drawHandleNow(handle, own, form, bounds, stack, opacity, light, writeDepth, picking, formPlan, glint, bodyHidden));
    }

    private static void drawHandleNow(Handle handle, List<OutlineGeometryLayer> own, Form form, ColorBounds bounds, MatrixStack stack, float opacity, int light, boolean writeDepth, boolean picking, ColorPassPlan formPlan, GlintTable glint, boolean bodyHidden)
    {
        if (handle.flat != null)
        {
            drawFlat(handle, own, form, glint, formPlan, stack, opacity, light);

            return;
        }

        if (handle.hull == null)
        {
            return;
        }

        /* The color modifiers of the form: the glow that reaches the whole form is added to the glow of every layer (the outline is as bright as the form), and the tint, the paint and the
         * grade with their masks are run by the program of the outline, measured in the box of the form (as the shells of a mob and the sheets of the flat forms take them) */
        List<OutlineGeometryLayer> layers = OutlineFlatPass.withFormGlow(own, formPlan);
        ColorPassPlan steps = formPlan.isEmpty() ? ColorPassPlan.EMPTY : formPlan.forLimb(null).visibleIn(bounds).shaderSteps();

        /* A form that is not opaque does not hide the far faces of its own hull: the silhouette of the form is a mask that does */
        int whole = OutlineGroupShells.premask();
        int mask = whole != 0 ? whole : bodyHidden || opacity < OPAQUE || handle.hull.isSeeThrough() ? maskOf(handle, stack) : 0;
        int cull = GL11.glGetInteger(GL11.GL_CULL_FACE_MODE);
        Matrix4f base = new Matrix4f(stack.peek().getPositionMatrix());
        int atlas = atlas();

        GL11.glCullFace(GL11.GL_FRONT);

        try
        {
            OutlineImmediateLayers.runPainted(layers, writeDepth, (program, pack, layer) ->
            {
                OutlineLayerPaint paint = new OutlineLayerPaint(program, pack, bounds, true, null, null, mask, light, null, atlas, base, false);

                try (OutlineMobEffects.Scope effects = OutlineMobEffects.open(program, steps, grown(bounds, layer.inflate()), stack))
                {
                    paint.drawLayer(stack, shellDraw(handle, paint, layer), true, layer.style(), layer.inflate(), opacity);
                }
            });

            glow(handle, layers, bounds, stack, opacity, mask, base, atlas);
            restricted(handle, layers, formPlan, bounds, stack, opacity, mask, base, atlas);
            if (FlatShellRoutes.dropsFaint(opacity))
            {
                /* The faces of the outline are gone under a pack at this opacity: the glint over them goes too */
            }
            else if (!deferGlint(handle, layers, glint, stack, opacity, light, mask, atlas))
            {
                glint(handle, layers, glint, stack, opacity, light, mask, writeDepth, atlas);
            }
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

    /**
     * Draws the hull of a form (or the image of a sprite), flat, into the silhouette of a group that is being made (see {@link OutlineGroupShells}). The picking draw of an item, a block or a
     * structure is not trusted for it, since with a shader pack it did not reach the mask.
     */
    public static void drawIntoMask(Object key, Supplier<OutlineRecordedMesh> source, boolean sprites, MatrixStack stack)
    {
        drawIntoMask(entryOf(key, source, sprites), stack);
    }

    /** The same for a hull the form keeps itself (see {@link #own}). */
    static void drawIntoMask(Handle handle, MatrixStack stack)
    {
        if (handle.flat != null)
        {
            OutlineFlatQuad flat = handle.flat;

            if (!handle.resolvedAny)
            {
                handle.unionAny = OutlineAnimatedSprites.ofAny(flat.uvXY());
                handle.resolvedAny = true;
            }

            OutlineAnimatedSprites.Union union = handle.unionAny;
            MatrixStack drawStack = new MatrixStack();

            drawStack.peek().getPositionMatrix().set(stack.peek().getPositionMatrix()).mul(new Matrix4f().set(flat.plane()));
            OutlineFlatPass.drawIntoMask(drawStack, flat.quadXY(), union != null ? union.uvXY() : flat.uvXY(), union != null ? union.image().id : atlas());

            return;
        }

        if (handle.hull != null)
        {
            OutlineMobMask.Mesh mesh = maskMeshOf(handle);

            if (mesh != null)
            {
                OutlineMobMask.drawInto(mesh, handle.hull.isSeeThrough() ? 0 : atlas(), new Matrix4f(stack.peek().getPositionMatrix()));
            }
        }
    }

    /** @return the box of the form grown by the width of a layer (in blocks), where the masks of the effects are measured for it */
    private static ColorBounds grown(ColorBounds bounds, float inflate)
    {
        double by = inflate / 16D;

        return new ColorBounds(bounds.minX() - by, bounds.minY() - by, bounds.minZ() - by, bounds.maxX() + by, bounds.maxY() + by, bounds.maxZ() + by);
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
     * The halo of the outline: every distinct intensity, radius and tint of glow that some layer asks for (the one of the layer, and the one of the color modifiers of the form that reaches
     * the whole form, which {@code OutlineFlatPass#withFormGlow} summed into it) is one capture of the glow of the mod (a halo target, blurred and added after the shader pack), with only the
     * layers that ask for it, each in its own color and cut to the texels of the atlas when the layer asks for the transparency; with the bloom of a pack the positive glow is the emission of
     * the layer, drawn with it. Not the emission of the form.
     */
    private static void glow(Handle handle, List<OutlineGeometryLayer> layers, ColorBounds bounds, MatrixStack stack, float opacity, int mask, Matrix4f base, int atlas)
    {
        boolean packEmission = OutlineGeometryRenderer.packEmission();
        Set<List<Object>> keys = new LinkedHashSet<>();

        for (OutlineGeometryLayer layer : layers)
        {
            OutlineGeometryStyle style = layer.style();

            if (style.glow() != 0F && layer.inflate() > 0F && !(packEmission && style.glow() > 0F))
            {
                keys.add(List.of(style.glow(), haloOf(style, mask), style.glowTint()));
            }
        }

        for (List<Object> key : keys)
        {
            float intensity = (Float) key.get(0);
            float radius = (Float) key.get(1);
            int tint = (Integer) key.get(2);
            ColorPassPlan.Step step = new ColorPassPlan.Step(ColorPassPlan.Kind.GLOW, 1F, 1F, 1F, intensity, radius, ColorPassPlan.TintMode.MULTIPLY, List.of());

            pass(handle, layers, ColorPassPlan.of(step), (style) -> style.glow() == intensity && haloOf(style, mask) == radius && style.glowTint() == tint, false, bounds, stack, opacity, mask, base, atlas);
        }
    }

    /**
     * @return the radius of the halo of a layer: its own, or 0 (no halo, only the brighter redraw) when the layer is cut to the texels over a form with a silhouette mask. The halo is a capture
     *         that is blurred and added after the frame, and the blur spills past the texels over the holes of the leaves, where nothing hides it (the depth the composite compares it with
     *         is the scene's, and a hole wrote none); with a pack the positive glow is the emission of the layer, cut, and there is no halo. The toggle off keeps the halo.
     */
    private static float haloOf(OutlineGeometryStyle style, int mask)
    {
        return mask != 0 && style.alphaMask() ? 0F : style.glowRadius();
    }

    /**
     * The glows and the luminous paints of the color modifiers that a mask or a limb restricts, over the layers of the outline: each step of the plan is one pass of the modifier with the
     * program of the effect, which holds its masks (measured in the box of the form), and the layers are drawn in it at full light. The glow that reaches the whole form is already in the
     * glow of the layers ({@code OutlineFlatPass#withFormGlow}); under a pack a luminous paint would be lit again by it, and the forms draw theirs after the frame.
     */
    private static void restricted(Handle handle, List<OutlineGeometryLayer> layers, ColorPassPlan plan, ColorBounds bounds, MatrixStack stack, float opacity, int mask, Matrix4f base, int atlas)
    {
        if (plan == null || plan.isEmpty() || layers.isEmpty())
        {
            return;
        }

        boolean pack = BBSRendering.useIrisWorldEntityShader(true);

        for (ColorPassPlan.Step step : plan.steps())
        {
            boolean glow = step.kind() == ColorPassPlan.Kind.GLOW && !(step.d() > 0F && step.masks().isEmpty() && step.limbs().isEmpty());

            if (!(glow || step.kind() == ColorPassPlan.Kind.LUMINOUS) || !step.reaches(null) || step.d() == 0F || pack && step.kind() == ColorPassPlan.Kind.LUMINOUS)
            {
                continue;
            }

            pass(handle, layers, ColorPassPlan.of(step), (style) -> true, true, bounds, stack, opacity, mask, base, atlas);
        }
    }

    /**
     * One pass of an effect that redraws the form: the program the effect chooses (the vanilla one of a pack, or the plain one of the mod), with the color and the light it gives, and the
     * layers the predicate accepts drawn in it in the glow mode.
     *
     * @param effect whether the pass is the redraw of an effect of the form: its color is the one of the effect, with no tint of the glow of the layer
     */
    private static void pass(Handle handle, List<OutlineGeometryLayer> layers, ColorPassPlan plan, Predicate<OutlineGeometryStyle> only, boolean effect, ColorBounds bounds, MatrixStack stack, float opacity, int mask, Matrix4f base, int atlas)
    {
        boolean pack = BBSRendering.useIrisWorldEntityShader(true);
        Supplier<ShaderProgram> programs = pack ? GameRenderer::getRenderTypeEntityTranslucentCullProgram : VanillaFormColorPass.PLAIN;

        ModelSurfaceColorPass.renderAddedPasses(plan, bounds, stack, programs, new Color().set(1F, 1F, 1F, opacity), (selected, shade, lit) ->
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

            /* The redraw of an effect (the halo capture, the brighter redraw of a glow, a luminous paint) runs in the state the pass of the effect left, which does not say the depth test is on:
             * drawn by hand over the frame, the hull came out over the walls and the blocks in front of the form. It is on, less or equal (the depth of the hull came from other programs) */
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);

            /* The redraw is the same geometry the color pass wrote the depth of, with another program, which rounds a vertex differently: tested less or equal against it, stripes of the redraw
             * failed (z-fighting) and showed the color under it, on the trunk too, where nothing is transparent. A pull toward the camera, as the glint of the own program has, makes it pass */
            boolean offset = GL11.glIsEnabled(GL11.GL_POLYGON_OFFSET_FILL);

            RenderSystem.enablePolygonOffset();
            RenderSystem.polygonOffset(-1F, -128F);

            if (hidden != null)
            {
                RenderSystem.setShaderTexture(3, mask);
                hidden.set(1);
            }

            try
            {
                for (OutlineGeometryLayer layer : layers)
                {
                    if (layer.inflate() > 0F && only.test(layer.style()))
                    {
                        OutlineLayerPaint paint = new OutlineLayerPaint(shader, true, bounds, true, shade, OutlineGeometryRenderer.Redraw.GLOW, mask, lit, null, atlas, base, false);

                        paint = effect ? paint.asEffect() : paint;
                        paint.drawLayer(stack, shellDraw(handle, paint, layer), true, layer.style(), layer.inflate(), opacity);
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

                if (!offset)
                {
                    RenderSystem.disablePolygonOffset();
                }

                RenderSystem.polygonOffset(0F, 0F);
                GL11.glCullFace(cull);
                RenderSystem.setShaderTexture(0, bound);
                saved.restore();
            }
        });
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

        /* The mask of the glint program of a pack samples the texture with the filter of the atlas, which has mipmaps: at a distance the texels a leaf leaves transparent average with the opaque
         * ones and none is below the threshold, so the glint was not cut. The silhouette of the atlas (white with its alpha, one level, nearest) is the mask instead, as for the color */
        int silhouette = anyMask ? OutlineSilhouette.ofGame(atlas) : 0;
        int texture = anyMask ? (silhouette != 0 ? silhouette : atlas) : 0;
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

    /**
     * The glint over the hull of a form behind a mask, under a shader pack whose program cannot hide it (without a program that can it is left out, since a glint on faces that are not seen
     * is worse than none): it goes after the frame, with the own program of the glint, which reads the mask, as the colour of the shells of a translucent model does. The mask is made again
     * there (the target it lives in is not kept until then).
     *
     * @return whether it was queued; otherwise the caller draws it now
     */
    private static boolean deferGlint(Handle handle, List<OutlineGeometryLayer> layers, GlintTable table, MatrixStack stack, float opacity, int light, int mask, int atlas)
    {
        if (table == null || table.isEmpty() || mask == 0 || !VanillaFormColorPass.usesPack() || PackBodyMask.supports(GameRenderer.getRenderTypeEntityTranslucentCullProgram()))
        {
            return false;
        }

        if (BBSModClient.getSoftTransparency().getQueue().isFlushing() || BBSModClient.getSoftTransparency().getPostComposite().isFlushing())
        {
            return false;
        }

        MatrixStack kept = SoftFlatDraw.copyOf(stack);
        OutlineGroupShells.Frame group = OutlineGroupShells.current();

        return SoftFlatDraw.deferPostComposite(false, false, true, () -> SoftFlatDraw.eyeDistanceSq(kept), () -> VanillaFormColorPass.forcingNativePrograms(() -> GlintModelPass.forcingOwnProgram(() ->
        {
            /* The silhouette of the group of forms the hull belongs to, if it has one, hides the glint as it hid the outline; the one of the hull alone otherwise */
            int[] whole = {0};

            OutlineGroupShells.within(group, () -> whole[0] = OutlineGroupShells.premask());

            int again = whole[0] != 0 ? whole[0] : maskOf(handle, kept);

            try
            {
                glint(handle, layers, table, kept, opacity, light, again, false, atlas);
            }
            finally
            {
                if (again != 0)
                {
                    RenderSystem.setShaderTexture(3, 0);
                }
            }
        })));
    }

    /** @return the texture of the silhouette of the form, which hides the faces of the outline that are behind it, or 0 when it could not be made */
    private static int maskOf(Handle handle, MatrixStack stack)
    {
        OutlineMobMask.Mesh mesh = maskMeshOf(handle);

        if (mesh == null)
        {
            return 0;
        }

        /* A form that is see-through (leaves, glass) has the silhouette of its boxes: the texels that let the background be seen are not holes in it, or the far faces of the hull would show there */
        return OutlineMobMask.render(mesh, handle.hull.isSeeThrough() ? 0 : atlas(), stack.peek().getPositionMatrix());
    }

    /** @return the faces of the form kept on the GPU, in the space of the mesh, or {@code null} when it has none */
    private static OutlineMobMask.Mesh maskMeshOf(Handle handle)
    {
        OutlineRecordedHull hull = handle.hull;

        /* The faces are kept on the GPU in the space of the mesh and drawn with the matrix of the form: the mask costs a draw a frame, not a transform and an upload of every vertex (a
         * structure near the limit of faces had both each frame) */
        if (!handle.masked)
        {
            int count = hull.meshVertices();

            handle.mask = OutlineMobMask.keep(new OutlineMobMask.Part(0, hull.restPositions(), Arrays.copyOf(hull.texCoords(), count * 2), new int[count], count));
            handle.masked = true;
        }

        return handle.mask;
    }

    /** A sprite: the flat pass draws its shell, cut to the silhouette of the texels, in the plane of the sprite. */
    private static void drawFlat(Handle handle, List<OutlineGeometryLayer> own, Form form, GlintTable glint, ColorPassPlan formPlan, MatrixStack stack, float opacity, int light)
    {
        OutlineFlatQuad flat = handle.flat;

        if (!handle.resolvedAny)
        {
            handle.unionAny = OutlineAnimatedSprites.ofAny(flat.uvXY());
            handle.resolvedAny = true;
        }

        /* A sprite is cut from an image of its own (the union of its frames when it is animated), not from the atlas: the field of its silhouette is then made at the size of the sprite */
        OutlineAnimatedSprites.Union union = handle.unionAny;
        OutlineFlatImage image = union != null ? union.image() : OutlineFlatImage.of(atlas());
        float[] uv = union != null ? union.uvXY() : flat.uvXY();

        if (image == null)
        {
            return;
        }

        Matrix4f plane = new Matrix4f().set(flat.plane());
        MatrixStack drawStack = new MatrixStack();

        drawStack.peek().getPositionMatrix().set(stack.peek().getPositionMatrix()).mul(plane);
        drawStack.peek().getNormalMatrix().set(stack.peek().getNormalMatrix()).mul(new Matrix3f(plane));
        /* The color modifiers of the form, as the flat forms give them to their outline: the glow that reaches the whole form is in the glow of the layers, and the tint, paint and grade with
         * their masks run in the program of the outline, measured in the rectangle of the sprite */
        List<OutlineGeometryLayer> layers = OutlineFlatPass.withFormGlow(own, formPlan);
        ColorPassPlan steps = formPlan.isEmpty() ? ColorPassPlan.EMPTY : formPlan.forLimb(null).visibleIn(VanillaFormColorPass.quadBounds(flat.quadXY())).shaderSteps();

        /* The sprite is the owner of its group (it leaves its box and its matrix for the parts that draw after it) or a part of one (it takes where its gradients are laid): the gradient of a flat
         * outline is measured in the rectangle of the sprite, whose matrix is the one of the plane */
        OutlineGradientAnchor anchor = OutlineGroupShells.anchorFor(form, () -> OutlineFlatPass.gradientBounds(flat.quadXY(), 0F), drawStack.peek().getPositionMatrix());


        /* The sheet is made from the exact shape of the sprite with the option on or off (the option decides the walls): the field of the silhouette of the old way is made for a whole image, and a
         * sprite of a few texels does not give the outline a width it can show */
        OutlineFlatWalls.withSheetsOnly(() ->
        {
            OutlineGradientAnchor.with(anchor, () -> OutlineFlatPass.drawLayers(layers, drawStack, flat.quadXY(), uv, image, true, light, opacity, false, null, null, steps, true));

            /* The glint of the modifiers over the outline of the sprite, as the flat forms give it */
            if (glint != null && !glint.isEmpty() && !FlatShellRoutes.dropsFaint(opacity))
            {
                /* The glint is hidden where the outline is: by the silhouette of the group of forms the sprite belongs to (0 for a form alone) */
                GlintModelPass.withBodyMask(OutlineGroupShells.premask(), () -> OutlineFlatWalls.glint(glint, layers, drawStack, flat.quadXY(), uv, image, true, opacity, light, null));
            }
        });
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
        OutlineAnimatedSprites.release();

        for (Handle handle : OWNED)
        {
            handle.delete();
        }
    }
}
