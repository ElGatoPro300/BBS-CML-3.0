package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.holes.HoleTextures;
import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.cubic.render.vao.DeformedVaos;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAOData;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.forms.renderers.utils.FlatMesh;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.geometry.GeometryStream;
import mchorse.bbs_mod.modifiers.geometry.ShapedStack;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.DeformedMesh;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryDriver;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryMesh;
import mchorse.bbs_mod.modifiers.geometry.mesh.HolePicture;
import mchorse.bbs_mod.modifiers.geometry.mesh.HolePictures;
import mchorse.bbs_mod.modifiers.geometry.mesh.HoledFaces;
import mchorse.bbs_mod.modifiers.geometry.mesh.ShellSpace;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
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
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.IntSupplier;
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
        final OutlineRecordedHull hull;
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
        /* The same faces for the geometry modifiers to move their points */
        private GeometryMesh faces;
        private final HolePictures pictures = new HolePictures();
        /** The image that the UV of the mesh read. */
        private IntSupplier image = OutlineRecordedHulls::atlas;

        private Handle(OutlineRecordedHull hull, OutlineFlatQuad flat)
        {
            this.hull = hull;
            this.flat = flat;
        }

        Shell shell(float width)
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
                /* The faces and the walls */
                vao.setPieces(new int[] {0, this.hull.firstWall()}, new int[] {this.hull.firstWall(), total - this.hull.firstWall()}, new float[6]);
                vao.setData(new ModelVAOData(positions, this.hull.inward(), new float[0], this.hull.texCoords()));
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
    record Shell(ModelVAO vao, float[] positions)
    {}

    /** @return what the geometry modifiers do to the points of a form that is drawn now, in the space of its hull, or {@code null} for nothing */
    static BoneDeform deformOf(MatrixStack stack)
    {
        GeometryStream stream = FormUtilsClient.getProvider().getStream();

        return stream == null ? null : stream.within(stack.peek().getPositionMatrix());
    }

    /** What is drawn of the hull at the width of a layer: with its points moved as the ones of the form are, if they are. */
    record Drawn(ModelVAO vao, float[] positions, int count)
    {
        /** @param stack the stack of the form */
        static Drawn of(Handle handle, OutlineGeometryLayer layer, MatrixStack stack)
        {
            Shell shell = handle.shell(layer.inflate());
            boolean walls = layer.style().walls();
            BoneDeform deform = deformOf(stack);

            if (deform == null)
            {
                return new Drawn(shell.vao(), shell.positions(), walls ? handle.hull.vertexCount() : handle.hull.firstWall());
            }

            ModelVAO vao = DeformedVaos.of(shell.vao(), PieceReach.FORM, deform, new ShellSpace(handle.hull.box(), layer.inflate() / 16F));

            return new Drawn(vao, vao.getPositions(), walls ? vao.getVertexCount() : vao.getPieceEnd(0));
        }
    }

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

    /** The same for a mesh with an image of its own, and not with the one of the blocks. */
    public static Handle own(OutlineRecordedMesh mesh, IntSupplier image)
    {
        Handle handle = own(mesh);

        handle.image = image;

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
        Drawn shell = Drawn.of(handle, layer, stack);
        int bound = RenderSystem.getShaderTexture(0);
        int cull = GL11.glGetInteger(GL11.GL_CULL_FACE_MODE);
        boolean culling = GL11.glIsEnabled(GL11.GL_CULL_FACE);

        RenderSystem.setShaderTexture(0, layer.style().alphaMask() ? handle.image.getAsInt() : MinecraftClient.getInstance().getTextureManager().getTexture(OutlineGeometryPaint.WHITE).getGlId());
        RenderSystem.enableCull();
        GL11.glCullFace(GL11.GL_FRONT);

        try
        {
            ModelVAORenderer.renderRange(BBSShaders.getOutlineMask(), shell.vao(), around(handle, stack, layer), 1F, 1F, 1F, 1F, LightmapTextureManager.MAX_LIGHT_COORDINATE, OutlineImmediateLayers.OVERLAY, 0, shell.count());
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

    /** @return a stack in the plane of a sprite, which knows what a geometry modifier does to all of it alike */
    private static MatrixStack planeOf(OutlineFlatQuad flat, MatrixStack stack)
    {
        Matrix4f plane = new Matrix4f().set(flat.plane());
        MatrixStack placed = ShapedStack.copyOf(stack);

        placed.peek().getPositionMatrix().mul(plane);
        placed.peek().getNormalMatrix().mul(new Matrix3f(plane));

        return placed;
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
        MatrixStack drawStack = planeOf(flat, stack);

        OutlineFlatContour.captureShells(form, drawStack, FlatMesh.of(drawStack, flat.quadXY(), uv, null), image, true);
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
        boolean solid = writeDepth && !bodyHidden && opacity >= OPAQUE && !handle.hull.isSeeThrough();
        /* An outline around every cube needs the depth of the form, which the mask brings when the form left none in the frame, and nothing else */
        boolean depth = !solid && layers.stream().anyMatch((layer) -> OutlineGeometryPaint.overBody(layer.style()) > 0F);
        boolean cut = !solid || layers.stream().anyMatch((layer) -> OutlineGeometryPaint.overBody(layer.style()) < 1F);
        int whole = cut ? OutlineGroupShells.premask(depth) : 0;
        int mask = whole != 0 ? whole : bodyHidden || opacity < OPAQUE || handle.hull.isSeeThrough() ? maskOf(handle, stack, depth) : 0;
        int cull = GL11.glGetInteger(GL11.GL_CULL_FACE_MODE);
        Matrix4f base = new Matrix4f(stack.peek().getPositionMatrix());
        int atlas = handle.image.getAsInt();

        GL11.glCullFace(GL11.GL_FRONT);

        try
        {
            OutlineImmediateLayers.Painted shells = (program, pack, layer) ->
            {
                OutlineLayerPaint paint = new OutlineLayerPaint(program, pack, bounds, true, null, null, mask, light, null, atlas, base, false);

                try (OutlineMobEffects.Scope effects = OutlineMobEffects.open(program, steps, grown(bounds, layer.inflate()), stack))
                {
                    paint.drawLayer(around(handle, stack, layer), shellDraw(handle, paint, layer, stack), true, layer.style(), layer.inflate(), opacity);
                }
            };
            List<OutlineGeometryLayer> sorted = mask == 0 ? List.of() : layers.stream().filter((layer) -> OutlineGeometryPaint.fades(layer.style()) || !solid && OutlineGeometryPaint.overBody(layer.style()) > 0F).toList();

            if (!sorted.isEmpty())
            {
                OutlineImmediateLayers.depthOnly(() -> OutlineImmediateLayers.runPainted(sorted, true, shells));
            }

            OutlineImmediateLayers.runPainted(layers, opacity, writeDepth, shells);

            OutlineRecordedHullEffects.glow(handle, layers, bounds, stack, opacity, mask, base, atlas);
            OutlineRecordedHullEffects.restricted(handle, layers, formPlan, bounds, stack, opacity, mask, base, atlas);

            if (FlatShellRoutes.dropsFaint(opacity))
            {
                /* The faces of the outline are gone under a pack at this opacity: the glint over them goes too */
            }
            else if (!OutlineRecordedHullEffects.deferGlint(handle, layers, glint, stack, opacity, light, mask, atlas))
            {
                OutlineRecordedHullEffects.glint(handle, layers, glint, stack, opacity, light, mask, atlas);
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
    public static void drawIntoMask(Handle handle, MatrixStack stack)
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
            MatrixStack drawStack = planeOf(flat, stack);

            OutlineFlatPass.drawIntoMask(drawStack, FlatMesh.of(drawStack, flat.quadXY(), union != null ? union.uvXY() : flat.uvXY(), null), union != null ? union.image().id : atlas());

            return;
        }

        if (handle.hull != null)
        {
            OutlineMobMask.Part moved = movedMaskOf(handle, stack);

            if (moved != null)
            {
                OutlineMobMask.drawInto(List.of(moved));

                return;
            }

            OutlineMobMask.Mesh mesh = maskMeshOf(handle);

            if (mesh != null)
            {
                OutlineMobMask.drawInto(mesh, handle.hull.isSeeThrough() ? 0 : handle.image.getAsInt(), new Matrix4f(stack.peek().getPositionMatrix()));
            }
        }
    }

    /** @return the box of the form grown by the width of a layer (in blocks), where the masks of the effects are measured for it */
    private static ColorBounds grown(ColorBounds bounds, float inflate)
    {
        double by = inflate / 16D;

        return new ColorBounds(bounds.minX() - by, bounds.minY() - by, bounds.minZ() - by, bounds.maxX() + by, bounds.maxY() + by, bounds.maxZ() + by);
    }

    /** The stack the hull of a layer is drawn with: as far from the form as without the geometry modifiers. */
    static MatrixStack around(Handle handle, MatrixStack stack, OutlineGeometryLayer layer)
    {
        return ShapedStack.around(stack, handle.hull.box(), layer.inflate() / 16F);
    }

    /** The geometry of a layer for the painter: the hull at the width of the layer, with the colors or the coordinate of the gradient the painter asks the vertices to carry. */
    static OutlineLayerPaint.ShellDraw shellDraw(Handle handle, OutlineLayerPaint paint, OutlineGeometryLayer layer, MatrixStack stack)
    {
        Drawn shell = Drawn.of(handle, layer, stack);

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
                ModelVAORenderer.renderRange(program, shell.vao(), matrices, r, g, b, a, light, overlay, 0, shell.count());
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
     * @param depth whether the mask keeps the depth of the form too (see {@link OutlineBodyMask#depthOf})
     * @return the texture of the silhouette of the form, which hides the faces of the outline that are behind it, or 0 when it could not be made
     */
    static int maskOf(Handle handle, MatrixStack stack, boolean depth)
    {
        OutlineMobMask.Part moved = movedMaskOf(handle, stack);

        if (moved != null)
        {
            return OutlineMobMask.render(List.of(moved), depth);
        }

        OutlineMobMask.Mesh mesh = maskMeshOf(handle);

        if (mesh == null)
        {
            return 0;
        }

        /* A form that is see-through (leaves, glass) has the silhouette of its boxes: the texels that let the background be seen are not holes in it, or the far faces of the hull would show there */
        return OutlineMobMask.render(mesh, handle.hull.isSeeThrough() ? 0 : handle.image.getAsInt(), stack.peek().getPositionMatrix(), depth);
    }

    /** @return the faces of the form where the geometry modifiers leave them now, or {@code null} when they do not move them */
    private static OutlineMobMask.Part movedMaskOf(Handle handle, MatrixStack stack)
    {
        BoneDeform deform = deformOf(stack);
        OutlineRecordedHull hull = handle.hull;

        if (deform == null)
        {
            return null;
        }

        if (handle.faces == null)
        {
            int count = hull.meshVertices();

            handle.faces = GeometryMesh.ofTriangles(
                PieceReach.FORM, Arrays.copyOf(hull.restPositions(), count * 3), Arrays.copyOf(hull.normals(), count * 3), Arrays.copyOf(hull.texCoords(), count * 2),
                List.of(new int[] {0, count}), Arrays.copyOf(hull.restPositions(), count * 3)
            );
        }

        HoledFaces holed = HoledFaces.of(deform);
        HolePicture picture = holed.order() == null || !Holes.areSupportedByBlocks() ? null : handle.pictures.get(holed.order().key(), (last) -> handle.faces.picture(holed.order(), new Matrix4f(), last));
        DeformedMesh mesh = GeometryDriver.run(handle.faces, holed.shape());
        ShellHoles holes = picture == null ? null : new ShellHoles(mesh.places().on(picture), new Holes(HoleTextures.of(picture), holed.order().amounts(picture.box())));
        Vector3f position = new Vector3f();
        float[] drawn = mesh.positions();

        for (int i = 0; i < drawn.length; i += 3)
        {
            stack.peek().getPositionMatrix().transformPosition(position.set(drawn[i], drawn[i + 1], drawn[i + 2]));
            drawn[i] = position.x;
            drawn[i + 1] = position.y;
            drawn[i + 2] = position.z;
        }

        return new OutlineMobMask.Part(hull.isSeeThrough() ? 0 : handle.image.getAsInt(), drawn, mesh.uvs(), new int[mesh.corners()], mesh.corners(), holes);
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

        MatrixStack drawStack = planeOf(flat, stack);
        FlatMesh surface = FlatMesh.of(drawStack, flat.quadXY(), uv, null);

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
            OutlineGradientAnchor.with(anchor, () -> OutlineFlatPass.drawLayers(layers, drawStack, surface, image, true, light, opacity, false, null, null, steps, true));

            /* The glint of the modifiers over the outline of the sprite, as the flat forms give it */
            if (glint != null && !glint.isEmpty() && !FlatShellRoutes.dropsFaint(opacity))
            {
                /* The glint is hidden where the outline is: by the silhouette of the group of forms the sprite belongs to (0 for a form alone) */
                OutlineFlatWalls.glint(glint, layers, drawStack, surface, image, true, opacity, light, null);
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
