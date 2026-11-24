package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.effects.color.render.ColorElementPlans;
import mchorse.bbs_mod.effects.color.render.FlatQuadGlow;
import mchorse.bbs_mod.effects.color.render.ModelSurfaceColorPass;
import mchorse.bbs_mod.effects.color.render.PackBodyMask;
import mchorse.bbs_mod.effects.color.render.PackEmission;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryColorMode;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineTextureMode;
import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradient;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferBuilder.BuiltBuffer;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Supplier;

/**
 * The Outline (Geometry) of a mob. A mob is drawn by the vanilla renderer, so there is no model of cubes to build a shell of
 * once: while the mob of a form is drawn, the cuboids that its parts draw are collected with the matrix they are drawn with, and
 * when the form is done the shell of each one is drawn, from the outermost layer to the innermost, in the space of the draw. The
 * armor and anything else vanilla draws with a model part is collected too, so it is outlined with the mob. The shell is made
 * again every frame (a mob has a few cuboids), there is nothing to cache.
 *
 * <p>The box of a cuboid is read from the vertices of its quads (they include the dilation of the armor and the layers, which the fields {@code minX..maxZ} of the cuboid do not), and so is
 * the UV of each face: each face of the shell has the UV of its own face of the cuboid, corner by corner (as the shells of the model form do), with the texture the layer that drew the cuboid was
 * bound to. The texture gives the transparency (the outline follows the opaque texels) and the modes of the paint. The gradient and the Rainbow are measured over the box of the
 * collected cuboids in the space of the form.</p>
 *
 * <p>The filters are applied over the collected cuboids: the minimum block size and omit inner faces. The sides of the Faces mode are those of the space of the form, by where the
 * normal of the face points (top is up), because the axes of a vanilla cuboid are flipped and turn with every bone.</p>
 *
 * <p>The Limb scope is read through the bone of each cuboid ({@link OutlineMobLayers}): a layer is made over the cuboids of the bones that have it.</p>
 *
 * <p>Limits: under a shader pack the program reads one texture so the Replace mode does not follow the transparency and Add, Screen and Mix are the Multiply one,
 * and the Alpha modifiers of single bones are not in the opacity of the outline (the one of the whole mob is). A mob that is queued (translucent, no shading) is outlined in its
 * queue entry: a replay of the whole mob makes its own shells, and a mob queued in pieces queues its shells behind them; a body that is not opaque has the silhouette of its cuboid boxes
 * as a mask. Render thread only.</p>
 */
public final class OutlineMobShells
{
            /** The half thickness of the shell of a cuboid that is flat on an axis, in blocks. */
    static final float SLAB = 1F / 256F;
    /** The opacity under which the entity program of a shader pack drops what it draws (the alpha test; measured in game with Complementary: a form is gone under about 0.157). */
    static final float FAINT = 0.17F;
    /** The scope that is collecting now, or {@code null}. */
    private static Scope active;
    /** The scope that collects the cuboids of a mob only to draw its faces into the silhouette of a group (see {@link #beginMask}), or {@code null}. */
    private static Scope maskScope;

    private OutlineMobShells()
    {}

    /**
     * Begins collecting the cuboids drawn for a form until the scope is closed, when their shells are drawn.
     *
     * @param opacity the opacity of the form <b>before</b> the Color Alpha modifiers: each group of shells (the ones that belong to the same render layers) takes the alphas that reach it
     * @param stack   the stack the form is drawn with, before the renderer of the mob moves it: its matrix takes the space of the form to the one of the draw, and
     *                the gradient and the Rainbow are measured in the space of the form
     * @param light   the light the mob is drawn with, which a layer that is not luminous is lit by
     * @param formPlan the color plan of the form, whatever render layers each effect reaches: the glow that reaches the whole form is added to the glow of every layer, and the tint, paint and grade (with their masks) the shells take; each group of shells takes the effects that reach it
     * @param bounds   the box of the mob, where the masks that are relative to the form are measured (the one the body of the mob is drawn with)
     * @param glint    the glint of the modifiers of the form, whatever render layers each reaches, which is drawn over the outline too (each group of shells takes the glints that reach it), or {@code null}
     */
    public static Scope begin(Form form, boolean picking, float opacity, MatrixStack stack, int light, ColorPassPlan formPlan, ColorBounds bounds, GlintTable glint)
    {
        Scope previous = active;

        /* The groups of shells the render layers separate: when every effect reaches the body and every group alike (the default) it is one draw, as it always was */
        OutlineGeometryTable table = picking ? null : OutlineGeometryModifiers.wholeTableOf(form);
        float bodyOpacity = ColorElementPlans.bodyOf(formPlan).alphaOfForm(opacity);
        ColorElementPlans elements = ColorElementPlans.of(formPlan, null, table, opacity, bodyOpacity, null);

        /* The contour of a Visual outline takes each group of shells by the render layers it belongs to, so the groups are told apart for it even when the effects are alike */
        boolean byLayers = table != null && table.memberships().size() > 1 && ModelOutlineRenderer.get().isActive();

        if (table != null && !table.isEmpty() && (byLayers || !ShellGroupPasses.isWhole(elements, table, glint)))
        {
            Scope grouped = beginGroups(form, picking, stack, light, formPlan, bounds, glint, elements, previous);

            if (grouped != null)
            {
                grouped.bodyOpaque = bodyOpacity >= 0.999F;

                return grouped;
            }
        }

        opacity = bodyOpacity;

        /* While a scope is inert (picking, the shadow map) nothing is collected, not even for the one around it. The layers are those of the Form scope and of the Limb
         * scope; the glow of a color modifier that reaches the whole form is added to the glow of every layer, so the outline is as bright as the mob */
        OutlineMobLayers layers = OutlineMobLayers.of(form, picking, formPlan);

        Matrix4f toForm = new Matrix4f(stack.peek().getPositionMatrix()).invert();
        MatrixStack root = new MatrixStack();

        root.peek().getPositionMatrix().set(stack.peek().getPositionMatrix());
        root.peek().getNormalMatrix().set(stack.peek().getNormalMatrix());

        Scope scope = new Scope(previous, layers, opacity, toForm, light, root, glint, formPlan, bounds);

        /* A single group of shells is the one of the whole table */
        scope.membership = table != null && table.memberships().size() == 1 ? table.memberships().get(0) : null;
        scope.bodyOpaque = bodyOpacity >= 0.999F;
        scope.form = picking ? null : form;
        active = layers.isEmpty() ? null : scope;

        return scope;
    }

    /** What a group of shells is drawn with: its layers, and the opacity, effects and glints that reach it. */
    private record GroupPass(OutlineMobLayers set, float opacity, GlintTable glint, ColorPassPlan plan, RenderLayerSet membership)
    {}

    /** @return the scope of a form whose groups of shells differ, or {@code null} when none has a layer to draw */
    private static Scope beginGroups(Form form, boolean picking, MatrixStack stack, int light, ColorPassPlan formPlan, ColorBounds bounds, GlintTable glint, ColorElementPlans elements, Scope previous)
    {
        List<GroupPass> passes = new ArrayList<>();

        for (ColorElementPlans.Group group : elements.groups())
        {
            OutlineGeometryModifiers.onlyMembership(group.membership(), () ->
            {
                OutlineMobLayers set = OutlineMobLayers.of(form, picking, group.plan());

                if (!set.isEmpty())
                {
                    passes.add(new GroupPass(set, group.opacity(), glint == null ? null : glint.forElement(group.membership()), group.plan(), group.membership()));
                }
            });
        }

        if (passes.isEmpty())
        {
            return null;
        }

        Matrix4f toForm = new Matrix4f(stack.peek().getPositionMatrix()).invert();
        MatrixStack root = new MatrixStack();

        root.peek().getPositionMatrix().set(stack.peek().getPositionMatrix());
        root.peek().getNormalMatrix().set(stack.peek().getNormalMatrix());

        GroupPass first = passes.get(0);

        active = new Scope(previous, first.set(), first.opacity(), toForm, light, root, first.glint(), first.plan(), bounds);
        active.others = List.copyOf(passes.subList(1, passes.size()));
        active.membership = first.membership();
        active.form = picking ? null : form;

        return active;
    }

    /**
     * Called when a part of a mob draws one of its cuboids: keeps it, once, for the form that is being drawn.
     *
     * @param layer the layer the cuboid is drawn into, which tells the texture it is drawn with
     * @param bone  the bone of the mob the cuboid belongs to, which tells the layers of the Limb scope that reach it ({@code null} for a part that is no bone)
     */
    public static void collect(ModelPart.Cuboid cuboid, MatrixStack.Entry entry, RenderLayer layer, String bone)
    {
        if (active != null)
        {
            active.add(cuboid, entry.getPositionMatrix(), layer, bone);
        }

        if (maskScope != null)
        {
            maskScope.add(cuboid, entry.getPositionMatrix(), layer, bone);
        }
    }

    /**
     * Called when the mob of the scope that is open was queued in pieces (one soft entry for each cuboid): the cuboids were collected while it was recorded, and their
     * shells are queued too, behind the farthest of the pieces, instead of being drawn now (before the body, which comes from the queue).
     *
     * @param distanceSq the squared distance to the eye of the farthest piece
     */
    public static void noteQueued(double distanceSq)
    {
        if (active != null)
        {
            active.queued = true;
            active.queuedDistance = Math.max(active.queuedDistance, distanceSq);
        }
    }

    /**
     * Gives the scope that is open the opacity of each bone: what an Alpha modifier in the Limb scope and the color of the pose do to a bone, which the opacity of the form
     * does not hold. The shells of a bone are drawn with its opacity (the outline of a bone that fades fades with it, and one that is invisible has none).
     *
     * @param opacity the absolute opacity of a bone (the opacity of the form already in it) given the colour plan of the group of shells that is drawn (the alphas
     *                that reach it), or the one of the form for a part that is no bone
     */
    public static void limbOpacity(BiFunction<String, ColorPassPlan, Float> opacity)
    {
        if (active != null)
        {
            active.boneOpacity = opacity;
        }
    }

    /** Called when a layer of the game starts to draw: keeps the texture it is bound to, for the cuboids that were put in it. */
    public static void noteTexture(RenderLayer layer, int texture)
    {
        if (active != null)
        {
            /* The first draw of the layer tells its texture: a glint that draws the same layer again binds the image of the glint. An atlas of the game (a chest, a bed, a sign,
             * a banner) holds the sprite of the model, whose UV the cuboid does not know: such a layer has no texture to follow, and its cuboids are outlined whole */
            active.textures.putIfAbsent(layer, OutlineAtlases.isAtlas(texture) ? 0 : texture);
        }

        if (maskScope != null)
        {
            maskScope.textures.putIfAbsent(layer, OutlineAtlases.isAtlas(texture) ? 0 : texture);
        }
    }

    /**
     * Begins collecting the cuboids of a mob that is drawn as part of the silhouette of a group of forms: when the scope is closed their faces are drawn flat into the mask that is being
     * made. The picking draw of the mob is not trusted for it (with a shader pack it did not reach the mask), and the faces of the cuboids are what the outline of the mob is cut by when it
     * is alone.
     *
     * @param stack the stack the form is drawn with, before the renderer of the mob moves it
     */
    public static Scope beginMask(Form form, MatrixStack stack, int light, ColorBounds bounds)
    {
        Matrix4f toForm = new Matrix4f(stack.peek().getPositionMatrix()).invert();
        MatrixStack root = new MatrixStack();

        root.peek().getPositionMatrix().set(stack.peek().getPositionMatrix());
        root.peek().getNormalMatrix().set(stack.peek().getNormalMatrix());

        Scope scope = new Scope(active, OutlineMobLayers.of(form, true, ColorPassPlan.EMPTY), 1F, toForm, light, root, null, ColorPassPlan.EMPTY, bounds);

        scope.maskOnly = true;
        maskScope = scope;

        return scope;
    }

    public static final class Scope implements AutoCloseable
    {
        private final Scope previous;
        OutlineMobLayers set;
        List<OutlineGeometryLayer> layers;
        float opacity;
        final List<OutlineMobCuboid> cuboids = new ArrayList<>();
        /** Whether the scope only collects the cuboids to draw their faces into the silhouette of a group (see {@link #beginMask}). */
        boolean maskOnly;
        /** The form the scope draws, or {@code null} for an inert draw; and where the gradients it gets from the modifier of its owner are laid (see {@link OutlineGradientAnchor}). */
        Form form;
        private OutlineGradientAnchor anchor;
        /** A cuboid can be drawn more than once for the same form (the silhouette of a queued draw, a group of bones): it counts once. */
        private final Map<ModelPart.Cuboid, Boolean> seen = new IdentityHashMap<>();
        /** The texture each layer of the game was bound to when it drew. */
        final Map<RenderLayer, Integer> textures = new IdentityHashMap<>();

        /** The way from the space of the draw back to the space of the form. */
        private final Matrix4f toForm;
        /** The box of every corner of every cuboid in the space of the form, or {@code null} until it is needed. */
        private float[] formBox;

        /** Where the gradient and the Rainbow are measured, and whether the draw is replayed from a queue (it leaves depth to the queue). */
        private OutlineImmediateLayers.Space space;
        boolean replaying;
        /** The flat cuboids whose outline the pass of the flat forms makes. */
        /** The ones of those whose layers need no texture or glow: their sheet is made from the geometry of the shape (exact corners, no field). */
        final Set<OutlineMobCuboid> geometry = Collections.newSetFromMap(new IdentityHashMap<>());
        final Set<OutlineMobCuboid> viaField = Collections.newSetFromMap(new IdentityHashMap<>());
        /** The opacity of each bone, or {@code null} when every bone has the one of the form. */
        private BiFunction<String, ColorPassPlan, Float> boneOpacity;
        /** Whether the mob was queued in pieces (see {@link #noteQueued}) and how far the farthest piece is. */
        private boolean queued;
        private double queuedDistance;
        /** The texture of the silhouette of the body while the shells are drawn, or 0 (a mob that is not opaque). */
        int bodyMask;
        /** The glint of the modifiers of the form, or {@code null}: it is drawn over the outline too. */
        GlintTable glint;
        /** The light the mob is drawn with. */
        final int light;
        /** The stack of the form, where the masks and the halo of a glow are measured. */
        final MatrixStack root;
        /** The color plan of the form and the box of the mob its masks are measured in. */
        private ColorPassPlan plan;
        private final ColorBounds mobBounds;
        /** The groups of shells after the first one, when the render layers give them other effects or opacity: each is drawn with its own (see {@link #draw}). */
        private List<GroupPass> others = List.of();
        /** Whether the body of the mob is opaque: only then the shells are queued apart (a translucent mob is queued with its own shells, see {@link #close}). */
        private boolean bodyOpaque;
        /** Whether the draw that runs is the replay of a faint group after the frame (see {@link #routeGroups}). */
        private boolean faintReplay;
        /** The groups of shells already queued by {@link #routeGroups}. */
        private final Set<OutlineMobLayers> routed = Collections.newSetFromMap(new IdentityHashMap<>());
        /** The render layers the shells of the group that is drawn belong to, or {@code null} when the scope does not tell them apart: the contour of a Visual outline takes them by it. */
        private RenderLayerSet membership;

        private Scope(Scope previous, OutlineMobLayers set, float opacity, Matrix4f toForm, int light, MatrixStack root, GlintTable glint, ColorPassPlan plan, ColorBounds mobBounds)
        {
            this.previous = previous;
            this.set = set;
            this.layers = set.layers;
            this.opacity = opacity;
            this.toForm = toForm;
            this.light = light;
            this.root = root;
            this.glint = glint;
            this.plan = plan;
            this.mobBounds = mobBounds;
        }

        /** @return whether the scope has layers to draw: it has none while the draw is inert (picking, the shadow map, the preview) or the form has no outline */
        public boolean hasLayers()
        {
            return !this.layers.isEmpty();
        }

        /** @return whether any cuboid was collected: a form that draws none (a block entity with a custom renderer) has nothing for this scope to outline */
        public boolean hasCuboids()
        {
            return !this.cuboids.isEmpty();
        }

        private void add(ModelPart.Cuboid cuboid, Matrix4f matrix, RenderLayer layer, String bone)
        {
            if (this.seen.put(cuboid, Boolean.TRUE) == null)
            {
                this.cuboids.add(OutlineMobCuboid.of(cuboid, new Matrix4f(matrix), layer, bone));
            }
        }

        /** Whether the scope was closed: it is closed once, however many places close it (a draw that failed leaves it to the {@code finally} of the form). */
        private boolean closed;

        @Override
        public void close()
        {
            if (this.closed)
            {
                return;
            }

            this.closed = true;
            active = this.previous;

            /* The mob is the owner of its group (it leaves its box and its matrix for the parts that draw after it) or a part of one (it takes where its gradients are laid) */
            this.anchor = this.form == null || this.maskOnly ? null
                : OutlineGroupShells.anchorFor(this.form, () -> this.cuboids.isEmpty() ? this.mobBounds : this.bounds(0F), this.root.peek().getPositionMatrix());

            if (this.maskOnly)
            {
                maskScope = null;

                if (!this.cuboids.isEmpty())
                {
                    OutlineMobMask.drawInto(this.maskParts());
                }

                return;
            }

            if (this.cuboids.isEmpty() || this.layers.isEmpty())
            {
                return;
            }

            /* The contour is made now, from the cuboids collected: a draw that is queued runs after the scope of the outline closed */
            this.captureContours();

            /* The groups whose shells are faint or translucent are queued apart (see routeGroups) */
            this.routeGroups();

            /* A mob queued in pieces is drawn later, so its shells go to the queue behind the pieces: drawn now they would come before the body and hide it */
            if (this.queued && BBSModClient.getSoftTransparency().getGate().shouldDefer(this.opacity, false, false)
                && SoftFlatDraw.tryDefer(this.opacity, false, false, false, () -> this.queuedDistance + 1.0E-3D, this::draw))
            {
                return;
            }

            this.draw();
        }

        /** Draws the shells of each group (render layers) with the layers, opacity, effects and glints that reach it: the first is what the scope was made with. */
        private void draw()
        {
            this.eachGroup(() ->
            {
                /* A group that was queued at the close does not draw again */
                if (!this.routed.contains(this.set))
                {
                    this.drawGroup();
                }
            });
        }

        /**
         * The shells of a group whose opacity is not the one of an opaque form, taken out of the live draw, as the model form does:
         * <ul>
         *     <li><b>faint</b> (under {@link #FAINT} with a shader pack, whose entity program drops what has so little opacity): after the frame, with the program of the mod, which has no such test, so the
         *     outline fades down to nothing (see {@code ModelFormDrawPipeline#PACK_ALPHA_TEST});</li>
         *     <li><b>translucent</b>: in the soft queue, sorted with the other soft forms and with no depth write, so what is in front of the outline covers it and what is behind is seen through it,
         *     instead of the shells writing depth live (hiding what is behind) or none (painted over by whatever is drawn later).</li>
         * </ul>
         * The faint ones go apart whatever the body is (a mob queued in pieces draws its other shells in its own queue, see {@link #close}, and skips these); the translucent ones only when the body is
         * opaque and the mob is not queued. A draw that is already a replay of a queue does not queue again.
         */
        private void routeGroups()
        {
            /* A draw that is a replay of a queue does not queue again (the scope of a replay never routes) */
            if (BBSRendering.isIrisShadowPass() || BBSModClient.getSoftTransparency().getQueue().isFlushing() || BBSModClient.getSoftTransparency().getPostComposite().isFlushing())
            {
                return;
            }

            this.eachGroup(() ->
            {
                float opacity = this.opacity;

                if (opacity <= 0F || opacity >= 0.999F)
                {
                    return;
                }

                Runnable kept = this.keep(this::drawGroup);
                boolean queuedNow;

                if (opacity < FAINT && FlatShellRoutes.faintAfterFrame() && OutlineAfterComposite.usesPackProgram())
                {
                    /* The brightness of the glow is the emission of the pack in the pass of the pack (only the halo is drawn there): after the frame it is not drawn again as an additive redraw (see glow) */
                    Runnable faint = () ->
                    {
                        this.faintReplay = true;

                        try
                        {
                            kept.run();
                        }
                        finally
                        {
                            this.faintReplay = false;
                        }
                    };

                    queuedNow = SoftFlatDraw.deferPostComposite(false, false, true, () -> SoftFlatDraw.eyeDistanceSq(this.root), () -> VanillaFormColorPass.forcingNativePrograms(() -> GlintModelPass.forcingOwnProgram(() -> OutlineAfterComposite.run(faint))));
                }
                else if (this.bodyOpaque && !this.queued)
                {
                    queuedNow = BBSModClient.getSoftTransparency().getGate().shouldDefer(opacity, false, false) && SoftFlatDraw.tryDefer(opacity, false, false, false, () -> SoftFlatDraw.eyeDistanceSq(this.root), kept);
                }

                else
                {
                    queuedNow = false;
                }

                if (queuedNow)
                {
                    this.routed.add(this.set);
                }
            });
        }

        /** @return the action with what the group that is in the scope now is made of put back when it runs (the scope is reused for the next group, and the draw is later) */
        private Runnable keep(Runnable action)
        {
            OutlineMobLayers keptSet = this.set;
            List<OutlineGeometryLayer> keptLayers = this.layers;
            float keptOpacity = this.opacity;
            GlintTable keptGlint = this.glint;
            ColorPassPlan keptPlan = this.plan;
            RenderLayerSet keptMembership = this.membership;

            return () ->
            {
                OutlineMobLayers nowSet = this.set;
                List<OutlineGeometryLayer> nowLayers = this.layers;
                float nowOpacity = this.opacity;
                GlintTable nowGlint = this.glint;
                ColorPassPlan nowPlan = this.plan;
                RenderLayerSet nowMembership = this.membership;

                this.set = keptSet;
                this.layers = keptLayers;
                this.opacity = keptOpacity;
                this.glint = keptGlint;
                this.plan = keptPlan;
                this.membership = keptMembership;

                try
                {
                    action.run();
                }
                finally
                {
                    this.set = nowSet;
                    this.layers = nowLayers;
                    this.opacity = nowOpacity;
                    this.glint = nowGlint;
                    this.plan = nowPlan;
                    this.membership = nowMembership;
                }
            };
        }

        /** Runs an action for each group of shells, with the layers, opacity, effects and glints of the group in the scope: the first is what the scope was made with. */
        private void eachGroup(Runnable action)
        {
            if (this.others.isEmpty())
            {
                action.run();

                return;
            }

            OutlineMobLayers firstSet = this.set;
            List<OutlineGeometryLayer> firstLayers = this.layers;
            float firstOpacity = this.opacity;
            GlintTable firstGlint = this.glint;
            ColorPassPlan firstPlan = this.plan;
            RenderLayerSet firstMembership = this.membership;

            try
            {
                action.run();

                for (GroupPass other : this.others)
                {
                    this.membership = other.membership();
                    this.set = other.set();
                    this.layers = other.set().layers;
                    this.opacity = other.opacity();
                    this.glint = other.glint();
                    this.plan = other.plan();
                    action.run();
                }
            }
            finally
            {
                this.set = firstSet;
                this.layers = firstLayers;
                this.opacity = firstOpacity;
                this.glint = firstGlint;
                this.plan = firstPlan;
                this.membership = firstMembership;
            }
        }

        /* After the body, in one pass: the color and the depth of the rim together, where the body is not in front of it */
        private void drawGroup()
        {
            OutlineGradientAnchor.with(this.anchor, this::drawGroupNow);
        }

        private void drawGroupNow()
        {
            /* The gradient and the Rainbow are measured over the box of all the cuboids, in the space of the form */
            this.replaying = BBSModClient.getSoftTransparency().getQueue().isFlushing() || BBSModClient.getSoftTransparency().getPostComposite().isFlushing();

            OutlineImmediateLayers.Space space = new OutlineImmediateLayers.Space()
            {
                @Override
                public Matrix4f toForm()
                {
                    return Scope.this.toForm;
                }

                @Override
                public ColorBounds bounds(float grow)
                {
                    return Scope.this.bounds(grow);
                }
            };

            this.space = space;

            /* A draw replayed from a queue leaves depth to the order of the queue */
            boolean replay = BBSModClient.getSoftTransparency().getQueue().isFlushing() || BBSModClient.getSoftTransparency().getPostComposite().isFlushing();

            /* The shells are discarded where the silhouette of the body is: only the silhouette of the whole mob is outlined (what the model form gets by drawing its body
             * over the color of the outline), and a body that is not opaque does not hide the faces behind it */
            /* A mob of a group is hidden by the silhouette of the whole, a mob alone by its own */
            int whole = OutlineGroupShells.premask();

            this.bodyMask = whole != 0 ? whole : this.renderMask();
            this.findFieldCuboids();

            try
            {
                OutlineImmediateLayers.run(this.layers, this.opacity, !replay, space, this::drawLayer);

                this.drawFlat();
                this.glow();
                this.redraws();
                this.glintOrDefer();
            }
            finally
            {
                if (this.bodyMask != 0)
                {
                    RenderSystem.setShaderTexture(3, 0);
                    this.bodyMask = 0;
                }
            }
        }

        /**
         * The shells of the group in the silhouette of the Visual outlines that reach its render layers: the outermost layer, a box around each cuboid of the bones that have it, drawn with the
         * mask program like the shells are (seen from inside) and cut by the silhouette of the body, so only what stands outside of the mob is in it. The flat parts, which the flat pass outlines,
         * are not in it.
         */
        private void captureContours()
        {
            if (!ModelOutlineRenderer.get().isActive() || BBSRendering.isIrisShadowPass())
            {
                return;
            }

            this.eachGroup(() ->
            {
                this.bodyMask = this.renderMask();
                this.findFieldCuboids();

                try
                {
                    this.captureContour();
                }
                finally
                {
                    if (this.bodyMask != 0)
                    {
                        RenderSystem.setShaderTexture(3, 0);
                    }

                    this.bodyMask = 0;
                }
            });
        }

        private void captureContour()
        {
            ModelOutlineRenderer contour = ModelOutlineRenderer.get();

            if (this.membership == null || !contour.isActive() || BBSRendering.isIrisShadowPass())
            {
                return;
            }

            OutlineGeometryLayer outermost = null;

            for (OutlineGeometryLayer layer : this.layers)
            {
                if (outermost == null || layer.inflate() > outermost.inflate())
                {
                    outermost = layer;
                }
            }

            if (outermost == null || outermost.inflate() <= 0F)
            {
                return;
            }

            OutlineGeometryLayer layer = outermost;
            int silhouette = this.bodyMask;

            contour.captureShellGroup(this.membership, () -> contour.withBodyMask(silhouette, () -> this.drawMask(contour, layer)));
        }

        /** One draw of the boxes of a layer into the mask, by texture (the texels cut them to the shape of the cuboid when its UV are complete). */
        private void drawMask(ModelOutlineRenderer contour, OutlineGeometryLayer layer)
        {
            Map<Integer, List<OutlineMobCuboid>> groups = new LinkedHashMap<>();
            List<OutlineMobCuboid> mine = this.cuboidsOf(layer);

            for (OutlineMobCuboid cuboid : mine)
            {
                if (this.opacityOf(cuboid) > 0F)
                {
                    groups.computeIfAbsent(cuboid.uvComplete ? this.textures.getOrDefault(cuboid.layer, 0) : 0, (key) -> new ArrayList<>()).add(cuboid);
                }
            }

            List<OutlineMobCuboid> flats = this.flatOf(layer);
            /* The same faces the shells of the layer keep (minimum block, omit inner faces, walls), over all the cuboids of the layer as they are there */
            Map<OutlineMobCuboid, boolean[]> keep = OutlineMobFilters.select(mine, layer.style(), layer.inflate() / 16F);

            if (groups.isEmpty() && flats.isEmpty())
            {
                return;
            }

            int bound = RenderSystem.getShaderTexture(0);
            int white = MinecraftClient.getInstance().getTextureManager().getTexture(OutlineGeometryPaint.WHITE).getGlId();
            boolean culling = GL11.glIsEnabled(GL11.GL_CULL_FACE);

            /* The shells are inverted boxes: seen from inside, the faces that look at the camera are left out */
            RenderSystem.enableCull();

            try
            {
                for (Map.Entry<Integer, List<OutlineMobCuboid>> group : groups.entrySet())
                {
                    Mesh mesh = this.build(group.getValue(), layer.inflate() / 16F, keep, false, true);

                    RenderSystem.setShaderTexture(0, group.getKey() > 0 ? group.getKey() : white);

                    BuiltBuffer buffer = maskBuffer(mesh);

                    if (buffer != null)
                    {
                        try
                        {
                            contour.drawIntoMask(buffer);
                        }
                        finally
                        {
                            buffer.release();
                        }
                    }
                }

                /* The flat parts, outlined apart by the flat pass: the ring around the shape of each face, as the flat forms give it (seen from both sides) */
                RenderSystem.disableCull();
                this.drawFlatMask(contour, flats, layer.inflate() / 16F);
            }
            finally
            {
                if (culling)
                {
                    RenderSystem.enableCull();
                }
                else
                {
                    RenderSystem.disableCull();
                }

                RenderSystem.setShaderTexture(0, bound);
            }
        }

        private void drawFlatMask(ModelOutlineRenderer contour, List<OutlineMobCuboid> flats, float grow)
        {
            for (OutlineMobCuboid cuboid : flats)
            {
                OutlineFlatImage image = this.opacityOf(cuboid) > 0F ? OutlineFlatImage.of(this.textures.getOrDefault(cuboid.layer, 0)) : null;

                if (image == null)
                {
                    continue;
                }

                for (OutlineMobCuboid.FlatFace face : cuboid.flat)
                {
                    OutlineFlatPass.Prepared prepared = OutlineFlatPass.prepare(null, true, false, true, null, face.quadXY(), face.uvXY(), image, true, grow, 1, false, null);

                    BuiltBuffer buffer = OutlineFlatPass.buffer(this.root, new Matrix4f(cuboid.matrix).mul(face.plane()), prepared.mesh(), null, new float[] {1F, 1F, 1F, 1F}, 0, true);

                    if (buffer != null)
                    {
                        try
                        {
                            contour.drawIntoMask(buffer);
                        }
                        finally
                        {
                            buffer.release();
                        }
                    }
                }
            }
        }

        /** The boxes as a buffer for the mask: the plain UV (the mask program reads no side), white and opaque; {@code null} without a face. */
        private static BuiltBuffer maskBuffer(Mesh mesh)
        {
            BufferBuilder builder = Tessellator.getInstance().getBuffer();

            builder.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);

            for (int i = 0; i < mesh.at(); i++)
            {
                builder.vertex(mesh.drawn()[i * 3], mesh.drawn()[i * 3 + 1], mesh.drawn()[i * 3 + 2])
                    .color(255, 255, 255, 255)
                    .texture(mesh.uvs()[i * 2], mesh.uvs()[i * 2 + 1])
                    .overlay(OverlayTexture.DEFAULT_UV)
                    .light(0)
                    .normal(mesh.normals()[i * 3], mesh.normals()[i * 3 + 1], mesh.normals()[i * 3 + 2])
                    .next();
            }

            return builder.endNullable();
        }

        /**
         * The glint over the shells of the group. Under a shader pack whose program cannot hide it behind the silhouette of the body, it goes after the frame with the own program of the glint
         * (which reads the mask), with what this group is made of kept (the scope is reused for the next group), and the mask made again there.
         */
        private void glintOrDefer()
        {
            if (this.glint == null || !VanillaFormColorPass.usesPack() || this.bodyMask == 0 || this.replaying || PackBodyMask.supports(GameRenderer.getRenderTypeEntityTranslucentCullProgram()))
            {
                OutlineMobGlint.draw(this);

                return;
            }

            OutlineMobLayers keptSet = this.set;
            List<OutlineGeometryLayer> keptLayers = this.layers;
            float keptOpacity = this.opacity;
            GlintTable keptGlint = this.glint;
            ColorPassPlan keptPlan = this.plan;

            boolean queued = SoftFlatDraw.deferPostComposite(false, false, true, () -> SoftFlatDraw.eyeDistanceSq(this.root), () -> VanillaFormColorPass.forcingNativePrograms(() -> GlintModelPass.forcingOwnProgram(() ->
            {
                OutlineMobLayers nowSet = this.set;
                List<OutlineGeometryLayer> nowLayers = this.layers;
                float nowOpacity = this.opacity;
                GlintTable nowGlint = this.glint;
                ColorPassPlan nowPlan = this.plan;
                boolean nowReplaying = this.replaying;

                this.set = keptSet;
                this.layers = keptLayers;
                this.opacity = keptOpacity;
                this.glint = keptGlint;
                this.plan = keptPlan;
                this.replaying = true;
                this.bodyMask = this.renderMask();

                try
                {
                    OutlineMobGlint.draw(this);
                }
                finally
                {
                    if (this.bodyMask != 0)
                    {
                        RenderSystem.setShaderTexture(3, 0);
                    }

                    this.bodyMask = 0;
                    this.set = nowSet;
                    this.layers = nowLayers;
                    this.opacity = nowOpacity;
                    this.glint = nowGlint;
                    this.plan = nowPlan;
                    this.replaying = nowReplaying;
                }
            })));

            if (!queued)
            {
                OutlineMobGlint.draw(this);
            }
        }

        /** @return the texture of the silhouette of the body: the faces of the visible cuboids, with the texture they were drawn with */
        private int renderMask()
        {
            return OutlineMobMask.render(this.maskParts());
        }

        /** @return the faces of the visible cuboids, with the texture they were drawn with, that make the silhouette of the body */
        private List<OutlineMobMask.Part> maskParts()
        {
            Map<Integer, List<OutlineMobCuboid>> groups = new LinkedHashMap<>();

            List<OutlineMobMask.Part> parts = new ArrayList<>();

            for (OutlineMobCuboid cuboid : this.cuboids)
            {
                if (this.opacityOf(cuboid) <= 0F)
                {
                    continue;
                }

                /* A flat part has no complete UV for its box (the quads along its edges have no area): its silhouette is made from its two faces as rectangles, with the texture
                 * they were drawn with, or the mask would cover the whole rectangle (the outline around its shape would be hidden by it, with the glint) */
                int texture = this.textures.getOrDefault(cuboid.layer, 0);

                if (!cuboid.flat.isEmpty() && texture > 0)
                {
                    for (OutlineMobCuboid.FlatFace face : cuboid.flat)
                    {
                        parts.add(this.flatMask(cuboid, face, texture));
                    }

                    continue;
                }

                groups.computeIfAbsent(cuboid.uvComplete ? texture : 0, (key) -> new ArrayList<>()).add(cuboid);
            }

            for (Map.Entry<Integer, List<OutlineMobCuboid>> group : groups.entrySet())
            {
                Mesh faces = this.build(group.getValue(), 0F, new IdentityHashMap<>(), false, true);

                parts.add(new OutlineMobMask.Part(group.getKey(), faces.drawn, faces.uvs, faces.faceOf, faces.at));
            }

            return parts;
        }

        /** The two triangles of a face of a flat part, with its UV, for the silhouette mask. */
        private OutlineMobMask.Part flatMask(OutlineMobCuboid cuboid, OutlineMobCuboid.FlatFace face, int texture)
        {
            Matrix4f matrix = new Matrix4f(cuboid.matrix).mul(face.plane());
            float[] quad = face.quadXY();
            int[] order = {0, 2, 1, 1, 2, 3};
            float[] drawn = new float[order.length * 3];
            float[] uvs = new float[order.length * 2];
            Vector3f position = new Vector3f();

            for (int i = 0; i < order.length; i++)
            {
                matrix.transformPosition(position.set(quad[order[i] * 2], quad[order[i] * 2 + 1], 0F));
                drawn[i * 3] = position.x;
                drawn[i * 3 + 1] = position.y;
                drawn[i * 3 + 2] = position.z;
                uvs[i * 2] = face.uvXY()[order[i] * 2];
                uvs[i * 2 + 1] = face.uvXY()[order[i] * 2 + 1];
            }

            return new OutlineMobMask.Part(texture, drawn, uvs, new int[order.length], order.length);
        }

        /** @return the opacity the shells of a cuboid are drawn with: the one of its bone */
        float opacityOf(OutlineMobCuboid cuboid)
        {
            if (this.boneOpacity == null || cuboid.bone == null)
            {
                return this.opacity;
            }

            Float bone = this.boneOpacity.apply(cuboid.bone, this.plan);

            return bone == null ? this.opacity : bone;
        }

        /** @return the opacity of the most transparent cuboid */
        private float leastOpacity()
        {
            float least = this.opacity;

            for (OutlineMobCuboid cuboid : this.cuboids)
            {
                least = Math.min(least, this.opacityOf(cuboid));
            }

            return least;
        }

        /**
         * The cuboids with no thickness along an axis that have a texture the field of the silhouette can read, and only layers that follow the transparency: their outline is
         * made by the pass of the flat forms (a distance field of the opaque texels, as for a billboard), not by a box, which cannot follow the shape inside its rectangle.
         */
        private void findFieldCuboids()
        {
            this.viaField.clear();
            this.geometry.clear();

            if (!OutlineFlatField.available())
            {
                return;
            }

            for (OutlineMobCuboid cuboid : this.cuboids)
            {
                if (cuboid.flat.isEmpty() || this.textures.getOrDefault(cuboid.layer, 0) <= 0)
                {
                    continue;
                }

                boolean[] reach = this.set.reach(cuboid.bone);
                boolean any = false;
                boolean all = true;

                for (int i = 0; i < reach.length; i++)
                {
                    if (reach[i])
                    {
                        any = true;
                        all &= this.layers.get(i).style().alphaMask();
                    }
                }

                if (any && all)
                {
                    /* Every flat part is outlined from the exact geometry of its shape (the texture modes through the grown image, see drawGeometry) */
                    this.viaField.add(cuboid);
                    this.geometry.add(cuboid);
                }
            }
        }

        /** Draws the outline of the flat cuboids of {@link #findFieldCuboids}: every face as a rectangle, with the layers of its bone. */
        private void drawFlat()
        {
            for (OutlineMobCuboid cuboid : this.viaField)
            {
                float alpha = this.opacityOf(cuboid);
                OutlineFlatImage image = OutlineFlatImage.of(this.textures.getOrDefault(cuboid.layer, 0));

                if (alpha <= 0F || image == null)
                {
                    continue;
                }

                boolean[] reach = this.set.reach(cuboid.bone);
                List<OutlineGeometryLayer> mine = new ArrayList<>();

                for (int i = 0; i < reach.length; i++)
                {
                    if (reach[i])
                    {
                        mine.add(this.layers.get(i));
                    }
                }

                /* The tint, paint and grade of the form take the sheet and the walls of the part as they take its shells (the program of the flat pass is the own one) */
                ColorPassPlan steps = OutlineMobEffects.stepsOf(this.plan, this.mobBounds, cuboid.bone);
                ShaderProgram flatProgram = OutlineAfterComposite.usesPackProgram() ? GameRenderer.getRenderTypeEntityTranslucentCullProgram() : BBSShaders.getOutlineGeometry();

                try (OutlineMobEffects.Scope effects = OutlineMobEffects.open(flatProgram, steps, this.mobBounds, this.root))
                {
                    this.drawFlatCuboid(cuboid, image, mine, alpha);
                }
            }
        }

        /** One flat cuboid: its outline as geometry or through the flat pass, and the walls. */
        private void drawFlatCuboid(OutlineMobCuboid cuboid, OutlineFlatImage image, List<OutlineGeometryLayer> mine, float alpha)
        {
            this.drawGeometry(cuboid, image, mine, alpha);
        }

        /**
         * The outline of a flat part made from the geometry of its shape: the sheet (the area of the silhouette grown by the width, as rectangles on the grid of the texels,
         * with exact corners) and, with the option on, the walls along its boundary, for every layer. A layer with a texture mode takes the colors of the image grown by the
         * width (the field of distances) through the coordinates of the sheet; the edge is the exact one.
         */
        private void drawGeometry(OutlineMobCuboid cuboid, OutlineFlatImage image, List<OutlineGeometryLayer> mine, float alpha)
        {
            boolean pack = OutlineAfterComposite.usesPackProgram();
            boolean hollow = alpha < 0.999F;

            OutlineImmediateLayers.run(mine, alpha, !this.replaying, this.space, (program, grow, color, layer) ->
            {
                OutlineGeometryStyle style = layer.style();
                boolean masked = this.bodyMask != 0;
                /* The silhouette of the whole mob (the body, the other limbs and the part itself) hides the outline, as for the shells of a cuboid: only the edge that is outside
                 * of the mob is seen. The own program reads it by the screen coordinate; a program that sets the texture of the sheet turns it off, so it is set again */
                Runnable remask = () ->
                {
                    if (!pack && masked)
                    {
                        OutlineGeometryPaint.mask(program, true);
                        RenderSystem.setShaderTexture(3, this.bodyMask);
                    }
                };

                if (!pack)
                {
                    OutlineGeometryPaint.noTexture(program);
                    OutlineGeometryPaint.lit(program, !style.luminous());
                    remask.run();
                }

                try
                {
                    boolean faces = style.mode() == OutlineGeometryColorMode.FACES;
                    float[] sideColors = faces && pack ? OutlineGeometryPaint.sides(style, alpha, false) : null;

                    if (faces && pack && sideColors == null)
                    {
                        return;
                    }

                    /* Under a pack whose program takes the emission boost the layer blooms (see drawLayer) */
                    float emission = pack ? OutlineGeometryRenderer.emissionOf(style, alpha) : 0F;
                    boolean boosted = emission > 0F && PackEmission.supports(program);
                    float[] tinted = !boosted ? color : new float[] {color[0] * (style.glowTint() >> 16 & 255) / 255F, color[1] * (style.glowTint() >> 8 & 255) / 255F, color[2] * (style.glowTint() & 255) / 255F, color[3]};

                    boolean textured = style.textureMode() != OutlineTextureMode.REPLACE;
                    int bound = RenderSystem.getShaderTexture(0);

                    /* Under a pack the program reads the color of the vertices only: a gradient or a rainbow goes in as the texture of the gradient and the coordinate along it on
                     * each vertex (linear in the position, so the corners give it exactly), as for the shells (see drawGroup). The Faces mode and a texture mode keep their colors. */
                    OutlineGradient spread = pack ? style.asGradient(OutlineGeometryPaint.clock(style)) : null;
                    boolean gradient = spread != null && spread.isVisible() && sideColors == null && !textured;

                    try (PackEmission boost = boosted ? new PackEmission(program, emission) : null; PackBodyMask hidden = pack && masked && PackBodyMask.supports(program) ? new PackBodyMask(program, this.bodyMask) : null)
                    {
                        for (OutlineMobCuboid.FlatFace face : cuboid.flat)
                        {
                            OutlineMobWalls.Shape shape = OutlineMobWalls.shape(image, face.quadXY(), face.uvXY(), grow, hollow);

                            Matrix4f matrix = new Matrix4f(cuboid.matrix).mul(face.plane());
                            float[] sheetColor = tinted;
                            float[] wallColor = tinted;
                            OutlineMobWalls.Uv along = null;

                            if (gradient)
                            {
                                Vector4f row = OutlineGradientPaint.row(spread, this.bounds(grow), new Matrix4f(this.toForm).mul(matrix));

                                along = OutlineMobWalls.along(row);
                                sheetColor = new float[] {1F, 1F, 1F, color[3]};
                                wallColor = sheetColor;
                                RenderSystem.setShaderTexture(0, OutlineGradientTexture.of(spread));
                            }

                            /* A layer with a texture mode: the sheet is drawn from the exact shape and carries the coordinates of the image grown by the width, which the program
                             * combines with the color (the rectangles are exact, so the edge is sharp; the image gives the colors past its own edge) */
                            OutlineFlatField.Result field = textured ? OutlineFlatPass.silhouetteOf(image, face.quadXY(), face.uvXY(), grow, true, true, hollow) : null;
                            OutlineMobWalls.Uv uv = field == null ? null : OutlineMobWalls.uvOf(face.quadXY(), face.uvXY(), field);

                            if (uv != null)
                            {
                                RenderSystem.setShaderTexture(0, field.texture());

                                if (!pack)
                                {
                                    OutlineGeometryPaint.silhouette(program, style);
                                    remask.run();
                                }
                                else
                                {
                                    /* The program of a pack multiplies the texture by the color of the vertices */
                                    float[] own = OutlineGeometryPaint.flat(style, alpha, true);

                                    if (own == null)
                                    {
                                        continue;
                                    }

                                    sheetColor = boosted ? new float[] {own[0] * (style.glowTint() >> 16 & 255) / 255F, own[1] * (style.glowTint() >> 8 & 255) / 255F, own[2] * (style.glowTint() & 255) / 255F, own[3]} : own;
                                }
                            }

                            OutlineMobWalls.drawSheet(program, matrix, this.toForm, shape.rects(), SLAB, sheetColor, this.light, style.luminous(), faces, sideColors, uv != null ? uv : along);

                            if (uv != null)
                            {
                                RenderSystem.setShaderTexture(0, bound);

                                if (!pack)
                                {
                                    OutlineGeometryPaint.noTexture(program);
                                    remask.run();
                                }
                            }

                            if (style.walls())
                            {
                                OutlineMobWalls.draw(program, matrix, this.toForm, shape.segments(), grow, wallColor, this.light, style.luminous(), faces, sideColors, along);
                            }

                            if (along != null)
                            {
                                RenderSystem.setShaderTexture(0, bound);
                            }
                        }
                    }
                }
                finally
                {
                    if (!pack)
                    {
                        OutlineGeometryPaint.lit(program, false);

                        if (masked)
                        {
                            OutlineGeometryPaint.mask(program, false);
                        }
                    }
                }
            });
        }

        /** @return the cuboids a layer is made over: the ones of the bones that have it (all of them for a layer of the Form scope that every bone has) */
        List<OutlineMobCuboid> cuboidsOf(OutlineGeometryLayer layer)
        {
            int at = -1;

            for (int i = 0; i < this.layers.size(); i++)
            {
                if (this.layers.get(i) == layer)
                {
                    at = i;
                }
            }

            List<OutlineMobCuboid> mine = new ArrayList<>();

            for (OutlineMobCuboid cuboid : this.cuboids)
            {
                if (!this.viaField.contains(cuboid) && (at < 0 || this.set.reach(cuboid.bone)[at]))
                {
                    mine.add(cuboid);
                }
            }

            return mine;
        }

        /** @return the box of the cuboids in the space of the form, grown by the width of the layer */
        private ColorBounds bounds(float grow)
        {
            if (this.formBox == null)
            {
                this.formBox = new float[] {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};

                Vector3f corner = new Vector3f();

                for (OutlineMobCuboid cuboid : this.cuboids)
                {
                    for (int i = 0; i < 8; i++)
                    {
                        corner.set((i & 1) == 0 ? cuboid.box[0] / 16F : cuboid.box[3] / 16F, (i & 2) == 0 ? cuboid.box[1] / 16F : cuboid.box[4] / 16F, (i & 4) == 0 ? cuboid.box[2] / 16F : cuboid.box[5] / 16F);
                        cuboid.matrix.transformPosition(corner);
                        this.toForm.transformPosition(corner);

                        this.formBox[0] = Math.min(this.formBox[0], corner.x);
                        this.formBox[1] = Math.min(this.formBox[1], corner.y);
                        this.formBox[2] = Math.min(this.formBox[2], corner.z);
                        this.formBox[3] = Math.max(this.formBox[3], corner.x);
                        this.formBox[4] = Math.max(this.formBox[4], corner.y);
                        this.formBox[5] = Math.max(this.formBox[5], corner.z);
                    }
                }
            }

            return new ColorBounds(this.formBox[0] - grow, this.formBox[1] - grow, this.formBox[2] - grow, this.formBox[3] + grow, this.formBox[4] + grow, this.formBox[5] + grow);
        }

        /** @return the image the outline of a style reads for a group of cuboids: the one it names, or the texture the layer of the group was drawn with; 0 when there is none */
        private static int imageOf(OutlineGeometryStyle style, int groupTexture)
        {
            if (style.texture() != null)
            {
                Texture named = BBSModClient.getTextures().getTexture(style.texture());

                return named == null ? 0 : named.id;
            }

            return groupTexture;
        }

        private void drawLayer(ShaderProgram program, float grow, float[] color, OutlineGeometryLayer layer)
        {
            /* The cuboids are drawn by groups, one for each texture their layers were bound to and each opacity of their bones */
            Map<Batch, List<OutlineMobCuboid>> groups = new LinkedHashMap<>();
            List<OutlineMobCuboid> mine = this.cuboidsOf(layer);

            if (mine.isEmpty())
            {
                return;
            }

            for (OutlineMobCuboid cuboid : mine)
            {
                float alpha = this.opacityOf(cuboid);

                /* A bone that is invisible has no outline */
                if (alpha > 0F)
                {
                    /* The tint, paint and grade of the form take the shells of the bones they reach (under a pack, in its program, when it is patched to take them) */
                    ColorPassPlan steps = OutlineMobEffects.stepsOf(this.plan, this.mobBounds, cuboid.bone);

                    groups.computeIfAbsent(new Batch(cuboid.uvComplete ? this.textures.getOrDefault(cuboid.layer, 0) : 0, alpha, steps), (key) -> new ArrayList<>()).add(cuboid);
                }
            }

            boolean pack = OutlineAfterComposite.usesPackProgram();
            int white = RenderSystem.getShaderTexture(0);
            Map<OutlineMobCuboid, boolean[]> keep = OutlineMobFilters.select(mine, layer.style(), grow);
            OutlineGeometryStyle style = layer.style();

            /* A layer that is not luminous is lit like the mob: the light it is drawn with and its normals; a luminous one ignores both */
            if (!pack)
            {
                OutlineGeometryPaint.lit(program, !style.luminous());
            }

            /* Under a pack whose program takes the emission boost, the layer blooms in its own color: the boost is its luminous base and its glow, and the tint of the
             * glow tints the layer */
            float emission = pack ? OutlineGeometryRenderer.emissionOf(style, this.opacity) : 0F;
            boolean boosted = emission > 0F && PackEmission.supports(program);

            if (boosted)
            {
                color = new float[] {color[0] * (style.glowTint() >> 16 & 255) / 255F, color[1] * (style.glowTint() >> 8 & 255) / 255F, color[2] * (style.glowTint() & 255) / 255F, color[3]};
            }

            /* The silhouette of the body: the own program reads it by the screen coordinate, the patched program of a pack too */
            if (!pack && this.bodyMask != 0)
            {
                OutlineGeometryPaint.mask(program, true);
                RenderSystem.setShaderTexture(3, this.bodyMask);
            }

            try (PackEmission boost = boosted ? new PackEmission(program, emission) : null; PackBodyMask hidden = pack && this.bodyMask != 0 && PackBodyMask.supports(program) ? new PackBodyMask(program, this.bodyMask) : null)
            {
                for (Map.Entry<Batch, List<OutlineMobCuboid>> group : groups.entrySet())
                {
                    try (OutlineMobEffects.Scope effects = OutlineMobEffects.open(program, group.getKey().steps(), this.mobBounds, this.root))
                    {
                        this.drawGroup(program, pack, grow, color, layer, group.getValue(), imageOf(style, group.getKey().texture()), white, keep, group.getKey().alpha());
                    }
                }
            }
            finally
            {
                RenderSystem.setShaderTexture(0, white);

                if (!pack)
                {
                    OutlineGeometryPaint.noTexture(program);
                    OutlineGeometryPaint.lit(program, false);
                    OutlineGeometryPaint.mask(program, false);
                }
            }
        }

        private void drawGroup(ShaderProgram program, boolean pack, float grow, float[] color, OutlineGeometryLayer layer, List<OutlineMobCuboid> cuboids, int image, int white, Map<OutlineMobCuboid, boolean[]> keep, float alpha)
        {
            OutlineGeometryStyle style = layer.style();

            /* The color of the layer comes with the opacity of the form: the one of these bones is in its place */
            if (this.opacity > 0F && alpha != this.opacity)
            {
                color = new float[] {color[0], color[1], color[2], color[3] * alpha / this.opacity};
            }

            boolean textured = image > 0 && style.textureMode() != OutlineTextureMode.REPLACE;

            /* The texture: the own program combines it by the mode and follows its transparency; the program of a pack multiplies it by the color of the vertices */
            if (!pack)
            {
                OutlineGeometryPaint.texture(program, style, image > 0, false);
                RenderSystem.setShaderTexture(0, image > 0 ? image : white);
            }
            else if (textured)
            {
                RenderSystem.setShaderTexture(0, image);

                color = OutlineGeometryPaint.flat(style, alpha, true);

                if (color == null)
                {
                    return;
                }
            }

            /* The Faces mode through the program of a pack: the color of each side is on the vertices */
            float[] sideColors = pack && style.mode() == OutlineGeometryColorMode.FACES ? OutlineGeometryPaint.sides(style, alpha, textured) : null;

            if (pack && style.mode() == OutlineGeometryColorMode.FACES && sideColors == null)
            {
                return;
            }

            /* Under a pack the program reads only the color of the vertices, so a gradient is given to them: the faces are cut into cells that carry it */
            OutlineGradient spread = pack ? style.asGradient(OutlineGeometryPaint.clock(style)) : null;
            OutlineTextureMode mode = style.textureMode();
            /* The image alone (the Texture mode) shows no color, so no gradient */
            boolean gradient = spread != null && spread.isVisible() && !(textured && mode == OutlineTextureMode.TEXTURE);
            /* The program of a pack reads one texture. With an image and a mode that combines it with the color, the image is drawn in one draw and the color over it in
             * another with the blending of the mode (Multiply by the gradient, Add, Screen and Mix); the program cannot do it in one */
            boolean twoPass = pack && textured && (mode == OutlineTextureMode.ADD || mode == OutlineTextureMode.SCREEN || mode == OutlineTextureMode.MIX || (mode == OutlineTextureMode.MULTIPLY && gradient));
            /* The gradient is the texture: the coordinate along it is linear in the position, so the UV of the corners interpolate it exactly and a face needs no cells */
            boolean byTexture = gradient;
            boolean luminous = style.luminous();
            Mesh mesh = this.build(cuboids, grow, keep, gradient, luminous);
            float[] drawn = mesh.drawn;
            float[] uvs = mesh.uvs;
            float[] inForm = mesh.inForm;
            float[] normals = mesh.normals;
            int[] faceOf = mesh.faceOf;
            int at = mesh.at;
            int light = luminous ? LightmapTextureManager.MAX_LIGHT_COORDINATE : this.light;

            byte[] colors = null;
            float[] gradientUv = null;

            if (sideColors != null)
            {
                colors = new byte[at * 4];

                for (int i = 0; i < at; i++)
                {
                    for (int channel = 0; channel < 4; channel++)
                    {
                        colors[i * 4 + channel] = (byte) channel(sideColors[faceOf[i] * 4 + channel]);
                    }
                }
            }
            else if (gradient)
            {
                /* The positions are in the space of the form already, so the row of the gradient is taken with no matrix between */
                Vector4f row = OutlineGradientPaint.row(spread, this.bounds(grow), new Matrix4f());
                OutlineGradientPaint.Vertices paint = new OutlineGradientPaint.Vertices(spread, row, alpha, 1F, 1F, 1F, false, true);

                gradientUv = OutlineGradientPaint.vertexUv(paint, inForm);
            }

            if (twoPass)
            {
                this.drawTwoPass(program, style, image, white, drawn, uvs, gradientUv, spread, faceOf, at, colors, color, normals, light, alpha);

                return;
            }

            if (gradientUv != null)
            {
                /* No image to show: the gradient is the image */
                System.arraycopy(gradientUv, 0, uvs, 0, at * 2);
                RenderSystem.setShaderTexture(0, OutlineGradientTexture.of(spread));

                color = new float[] {1F, 1F, 1F, alpha};
            }

            submit(program, pack, drawn, uvs, faceOf, at, colors, color, normals, light);
        }

        /**
         * The glow of the layers: every distinct intensity, radius and tint some layer asks for is one pass of the glow of the mod (the halo, captured and added at the end of
         * the frame, and the redraw of the shells at full brightness, or the darkening for a negative intensity), with only the layers that ask for it. With the bloom of a
         * pack the positive glow is the boost of the layer (see {@link #drawLayer}) and only the halo is left to this pass.
         */
        private void glow()
        {
            boolean pack = OutlineAfterComposite.usesPackProgram();
            boolean emitted = pack && PackEmission.supports(GameRenderer.getRenderTypeEntityTranslucentCullProgram());
            Set<List<Object>> keys = new LinkedHashSet<>();

            for (OutlineGeometryLayer layer : this.layers)
            {
                OutlineGeometryStyle style = layer.style();

                if (style.glow() != 0F && layer.inflate() > 0F)
                {
                    keys.add(List.of(style.glow(), style.glowRadius(), style.glowTint()));
                }
            }

            if (keys.isEmpty())
            {
                return;
            }

            OutlineGlState saved = OutlineGlState.capture();

            try
            {
                /* The shells are seen from inside: the faces that look at the camera are left out */
                RenderSystem.enableCull();

                for (List<Object> key : keys)
                {
                    float intensity = (Float) key.get(0);
                    float radius = (Float) key.get(1);
                    int tint = (Integer) key.get(2);
                    ColorPassPlan.Step step = new ColorPassPlan.Step(ColorPassPlan.Kind.GLOW, 1F, 1F, 1F, intensity, radius, ColorPassPlan.TintMode.MULTIPLY, List.of());
                    Supplier<ShaderProgram> program = pack ? GameRenderer::getRenderTypeEntityTranslucentCullProgram : VanillaFormColorPass.PLAIN;

                    ModelSurfaceColorPass.renderAddedPasses(ColorPassPlan.of(step), this.bounds(0F), this.root, program, new Color().set(1F, 1F, 1F, this.opacity), (selected, shade, light) ->
                    {
                        /* The brightness is the boost of the layers under a pack that takes it: only the halo (the capture) is drawn here; the same for the outline of a faint mob drawn after the frame, whose
                         * brightness in the pass is that boost (the redraw, added over a faint outline, made it brighter than in the pass: the step at the threshold) */
                        if ((emitted || this.faintReplay) && intensity > 0F && !FlatQuadGlow.isCapturing())
                        {
                            return;
                        }

                        ShaderProgram shader = selected.get() == null ? BBSShaders.getOutlineGeometry() : selected.get();

                        for (OutlineGeometryLayer layer : this.layers)
                        {
                            OutlineGeometryStyle style = layer.style();

                            if (style.glow() == intensity && style.glowRadius() == radius && style.glowTint() == tint)
                            {
                                this.glowLayer(shader, style, layer.inflate() / 16F, shade, this.cuboidsOf(layer), this.flatOf(layer), false);
                            }
                        }
                    });
                }
            }
            finally
            {
                saved.restore();
            }
        }

        /**
         * The redraws of the effects of the form that are not the glow of the layers: the luminous paints, and the glows that a mask or a limb restricts. Each is a pass of the
         * modifier (the halo and the brighter redraw of a glow, the flat color of a paint) with its own program, which has the masks of the effect set; the shells are drawn in it
         * over the bones the effect reaches, as a model form does with its outline.
         */
        private void redraws()
        {
            boolean pack = OutlineAfterComposite.usesPackProgram();
            Supplier<ShaderProgram> program = pack ? GameRenderer::getRenderTypeEntityTranslucentCullProgram : VanillaFormColorPass.PLAIN;
            OutlineGlState saved = null;

            for (ColorPassPlan.Step step : this.plan.steps())
            {
                boolean glow = step.kind() == ColorPassPlan.Kind.GLOW && !(step.d() > 0F && step.masks().isEmpty() && step.limbs().isEmpty());

                if (!glow && step.kind() != ColorPassPlan.Kind.LUMINOUS)
                {
                    continue;
                }

                saved = saved == null ? OutlineGlState.capture() : saved;

                RenderSystem.enableCull();
                ModelSurfaceColorPass.renderAddedPasses(ColorPassPlan.of(step), this.mobBounds, this.root, program, new Color().set(1F, 1F, 1F, this.opacity), (selected, shade, light) ->
                {
                    ShaderProgram shader = selected.get();

                    if (shader == null)
                    {
                        return;
                    }

                    for (OutlineGeometryLayer layer : this.layers)
                    {
                        List<OutlineMobCuboid> reached = reachedBy(this.cuboidsOf(layer), step);
                        List<OutlineMobCuboid> flat = reachedBy(this.flatOf(layer), step);

                        if (!reached.isEmpty() || !flat.isEmpty())
                        {
                            this.glowLayer(shader, layer.style(), layer.inflate() / 16F, shade, reached, flat, true);
                        }
                    }
                });
            }

            if (saved != null)
            {
                saved.restore();
            }
        }

        /** One layer of a glow: its shells in the color of the layer times the tint of the glow and the brightness of the pass, at full light. */
        private void glowLayer(ShaderProgram program, OutlineGeometryStyle style, float grow, Color shade, List<OutlineMobCuboid> mine, List<OutlineMobCuboid> flat, boolean effect)
        {
            float[] base = OutlineGeometryPaint.flat(style, this.opacity);

            if (base == null)
            {
                return;
            }

            Mesh mesh = this.build(mine, grow, OutlineMobFilters.select(mine, style, grow), false, true);
            /* A redraw of an effect of the form (a luminous paint, a glow with a mask or limbs) is drawn with the program the effect chose, which has its color and masks set */
            float tr = effect ? 1F : (style.glowTint() >> 16 & 255) / 255F;
            float tg = effect ? 1F : (style.glowTint() >> 8 & 255) / 255F;
            float tb = effect ? 1F : (style.glowTint() & 255) / 255F;
            int white = RenderSystem.getShaderTexture(0);

            RenderSystem.setShaderTexture(0, OutlineGeometryPaint.WHITE);

            /* The glow is drawn with the own program (the one of the halo to capture it, which reads the silhouette of the body: the programs of the glow of the mod do not,
             * and the shells of the joints between limbs would show through it) unless a shader pack's program draws the redraw */
            boolean capture = FlatQuadGlow.isCapturing();
            boolean pack = OutlineAfterComposite.usesPackProgram();
            ShaderProgram own = effect ? null : capture ? BBSShaders.getOutlineGeometryCapture() : pack ? null : BBSShaders.getOutlineGeometry();
            boolean viaUniform = own != null || effect && !pack;

            if (own != null)
            {
                program = own;

                GlUniform view = program.getUniform("ViewRotationMat");

                if (view != null)
                {
                    view.set(InverseView.get());
                }

                OutlineGeometryPaint.plain(program);
                OutlineGeometryPaint.noTexture(program);
                OutlineGeometryPaint.lit(program, false);
                OutlineGeometryPaint.capture(program, capture);
            }

            /* A glow asks for a color brighter than a vertex holds: the halo is captured in one draw with the brightness as the color of the program, and the redraw
             * (additive) in a pass for every unit of brightness */
            float factor = FlatQuadGlow.factor(shade);
            int passes = capture ? 1 : FlatQuadGlow.passes(factor);
            float modulator = FlatQuadGlow.modulator(capture, false, factor);
            ShaderProgram used = program;

            if (modulator > 1F)
            {
                RenderSystem.setShaderColor(modulator, modulator, modulator, 1F);
            }

            /* A body that is not opaque: the glow is not drawn where its silhouette is either */
            if (viaUniform && this.bodyMask != 0)
            {
                OutlineGeometryPaint.mask(used, true);
                RenderSystem.setShaderTexture(3, this.bodyMask);
            }

            try (PackBodyMask hidden = own == null && this.bodyMask != 0 && PackBodyMask.supports(used) ? new PackBodyMask(used, this.bodyMask) : null)
            {
                for (int pass = 0; pass < passes; pass++)
                {
                    Color weighted = capture ? FlatQuadGlow.scaled(shade, factor) : FlatQuadGlow.pass(shade, factor, pass);
                    float[] color = {base[0] * tr * weighted.r, base[1] * tg * weighted.g, base[2] * tb * weighted.b, base[3]};

                    submit(used, true, mesh.drawn, mesh.uvs, mesh.faceOf, mesh.at, null, color, mesh.normals, LightmapTextureManager.MAX_LIGHT_COORDINATE);
                    this.glowFlat(used, style, grow, flat, color);
                }
            }
            finally
            {
                if (modulator > 1F)
                {
                    RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
                }

                if (viaUniform)
                {
                    if (own != null)
                    {
                        OutlineGeometryPaint.capture(used, false);
                    }

                    if (this.bodyMask != 0)
                    {
                        OutlineGeometryPaint.mask(used, false);
                    }
                }

                RenderSystem.setShaderTexture(0, white);
            }
        }

        /**
         * The flat parts of a layer for a glow or a redraw: the sheet and the walls drawn from the exact shape of the part (not through the field of distances, whose texture is
         * soft at the edge and showed the glow blurred), in the color of a pass at full light. The walls and the sheet are not in the shells, so without this they did not glow.
         */
        private void glowFlat(ShaderProgram program, OutlineGeometryStyle style, float grow, List<OutlineMobCuboid> flat, float[] color)
        {
            for (OutlineMobCuboid cuboid : flat)
            {
                OutlineFlatImage image = OutlineFlatImage.of(this.textures.getOrDefault(cuboid.layer, 0));
                float alpha = this.opacityOf(cuboid);

                if (image == null || alpha <= 0F)
                {
                    continue;
                }

                for (OutlineMobCuboid.FlatFace face : cuboid.flat)
                {
                    OutlineMobWalls.Shape shape = OutlineMobWalls.shape(image, face.quadXY(), face.uvXY(), grow, alpha < 0.999F);
                    Matrix4f matrix = new Matrix4f(cuboid.matrix).mul(face.plane());

                    OutlineMobWalls.drawSheet(program, matrix, this.toForm, shape.rects(), SLAB, color, LightmapTextureManager.MAX_LIGHT_COORDINATE, true, false, null);

                    if (style.walls())
                    {
                        OutlineMobWalls.draw(program, matrix, this.toForm, shape.segments(), grow, color, LightmapTextureManager.MAX_LIGHT_COORDINATE, true, false, null);
                    }
                }
            }
        }

        /** @return the cuboids of the list that an effect of the form reaches (by their bone) */
        private static List<OutlineMobCuboid> reachedBy(List<OutlineMobCuboid> cuboids, ColorPassPlan.Step step)
        {
            List<OutlineMobCuboid> reached = new ArrayList<>();

            for (OutlineMobCuboid cuboid : cuboids)
            {
                if (step.reaches(cuboid.bone == null ? null : LimbTarget.boneId(cuboid.bone)))
                {
                    reached.add(cuboid);
                }
            }

            return reached;
        }

        /** @return the flat cuboids a layer reaches, whose outline is made apart from the shells (see {@link #findFieldCuboids}) */
        List<OutlineMobCuboid> flatOf(OutlineGeometryLayer layer)
        {
            int at = this.layers.indexOf(layer);
            List<OutlineMobCuboid> mine = new ArrayList<>();

            for (OutlineMobCuboid cuboid : this.cuboids)
            {
                if (this.viaField.contains(cuboid) && (at < 0 || this.set.reach(cuboid.bone)[at]))
                {
                    mine.add(cuboid);
                }
            }

            return mine;
        }

        /** The triangles of the shells of some cuboids: the positions as drawn, their UV, normals (pointing into the box) and sides, and the positions in the space of the form when asked. */
        /** Cuboids drawn together: the texture of their layers and the opacity of their bones. */
        record Batch(int texture, float alpha, ColorPassPlan steps)
        {
            Batch(int texture, float alpha)
            {
                this(texture, alpha, ColorPassPlan.EMPTY);
            }
        }

        record Mesh(float[] drawn, float[] uvs, float[] normals, int[] faceOf, float[] inForm, int at)
        {}

        Mesh build(List<OutlineMobCuboid> cuboids, float grow, Map<OutlineMobCuboid, boolean[]> keep, boolean inFormToo, boolean luminous)
        {
            int perCuboid = OutlineShellBuilder.NORMALS.length * OutlineShellBuilder.TRIANGLES.length;
            float[] drawn = new float[cuboids.size() * perCuboid * 3];
            float[] uvs = new float[cuboids.size() * perCuboid * 2];
            float[] normals = new float[drawn.length];
            float[] inForm = inFormToo ? new float[drawn.length] : null;
            int[] faceOf = new int[cuboids.size() * perCuboid];
            int at = 0;
            Vector3f normal = new Vector3f();
            Vector3f position = new Vector3f();

            for (OutlineMobCuboid cuboid : cuboids)
            {
                /* A cuboid with no thickness along an axis (a tail, a sheet) is a rectangle: the shell is a thin slab around it, as for the flat forms, so it hugs the part and does
                 * not stand a whole width behind it (seen at an angle that drifts away) */
                float gx = cuboid.box[3] - cuboid.box[0] < 1.0E-3F ? Math.min(grow, SLAB) : grow;
                float gy = cuboid.box[4] - cuboid.box[1] < 1.0E-3F ? Math.min(grow, SLAB) : grow;
                float gz = cuboid.box[5] - cuboid.box[2] < 1.0E-3F ? Math.min(grow, SLAB) : grow;
                float[][] bounds = {
                    {cuboid.box[0] / 16F - gx, cuboid.box[1] / 16F - gy, cuboid.box[2] / 16F - gz},
                    {cuboid.box[3] / 16F + gx, cuboid.box[4] / 16F + gy, cuboid.box[5] / 16F + gz}
                };

                /* A mirrored matrix turns the winding the other way: the shell turns with it */
                boolean mirrored = cuboid.matrix.determinant() < 0F;
                boolean[] kept = keep.get(cuboid);

                for (int face = 0; face < OutlineShellBuilder.NORMALS.length; face++)
                {
                    if (kept != null && !kept[face])
                    {
                        continue;
                    }

                    int side = this.sideOf(cuboid, face, normal);
                    float[][] corners = new float[4][5];

                    /* The side that is seen is the inside of the box: its normal points inwards; a luminous layer is lit by nothing */
                    float nx = 0F;
                    float ny = 1F;
                    float nz = 0F;

                    if (!luminous)
                    {
                        normal.set(-OutlineShellBuilder.NORMALS[face][0], -OutlineShellBuilder.NORMALS[face][1], -OutlineShellBuilder.NORMALS[face][2]);
                        cuboid.matrix.transformDirection(normal).normalize();
                        nx = normal.x;
                        ny = normal.y;
                        nz = normal.z;
                    }

                    for (int k = 0; k < 4; k++)
                    {
                        int[] pick = OutlineShellBuilder.CORNERS[face][k];

                        corners[k][0] = bounds[pick[0]][0];
                        corners[k][1] = bounds[pick[1]][1];
                        corners[k][2] = bounds[pick[2]][2];

                        if (cuboid.uv != null)
                        {
                            corners[k][3] = cuboid.uv[face][k][0];
                            corners[k][4] = cuboid.uv[face][k][1];
                        }
                    }

                    for (int t = 0; t < OutlineShellBuilder.TRIANGLES.length; t++)
                    {
                        int corner = OutlineShellBuilder.TRIANGLES[mirrored ? OutlineShellBuilder.TRIANGLES.length - 1 - t : t];
                        float s = corner == 1 || corner == 2 ? 1F : 0F;
                        float v = corner >= 2 ? 1F : 0F;

                        for (int axis = 0; axis < 3; axis++)
                        {
                            position.setComponent(axis, bilerp(corners, axis, s, v));
                        }

                        uvs[at * 2] = bilerp(corners, 3, s, v);
                        uvs[at * 2 + 1] = bilerp(corners, 4, s, v);

                        cuboid.matrix.transformPosition(position);
                        faceOf[at] = side;
                        drawn[at * 3] = position.x;
                        drawn[at * 3 + 1] = position.y;
                        drawn[at * 3 + 2] = position.z;
                        normals[at * 3] = nx;
                        normals[at * 3 + 1] = ny;
                        normals[at * 3 + 2] = nz;

                        if (inFormToo)
                        {
                            this.toForm.transformPosition(position);
                            inForm[at * 3] = position.x;
                            inForm[at * 3 + 1] = position.y;
                            inForm[at * 3 + 2] = position.z;
                        }

                        at += 1;
                    }
                }
            }

            return new Mesh(drawn, uvs, normals, faceOf, inForm, at);
        }

        /**
         * The two draws of a textured layer through the program of a pack, over the same geometry (as the model form does): Multiply is the image, then the gradient
         * multiplying it; Add, Screen and Mix are the color (the gradient, the sides or the solid color), then the image with the blending of the mode. The second draw
         * writes no depth and tests with the first draw's (the same program and the same vertices give the same depth), and the light is the maximum for it.
         */
        private void drawTwoPass(ShaderProgram program, OutlineGeometryStyle style, int image, int white, float[] drawn, float[] imageUv, float[] gradientUv, OutlineGradient spread, int[] faceOf, int at, byte[] sides, float[] solid, float[] normals, int light, float alpha)
        {
            OutlineTextureMode mode = style.textureMode();
            float[] plain = {1F, 1F, 1F, alpha};
            int[] blend = {GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), GL11.glGetInteger(GL14.GL_BLEND_DST_RGB), GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA)};
            float[] blendColor = new float[4];
            boolean mask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);

            GL11.glGetFloatv(0x8005, blendColor);

            try
            {
                if (mode == OutlineTextureMode.MULTIPLY)
                {
                    RenderSystem.setShaderTexture(0, image);
                    submit(program, true, drawn, imageUv, faceOf, at, null, plain, normals, light);

                    RenderSystem.setShaderTexture(0, OutlineGradientTexture.of(spread));
                    RenderSystem.depthMask(false);
                    RenderSystem.blendFuncSeparate(GL11.GL_DST_COLOR, GL11.GL_ZERO, GL11.GL_ZERO, GL11.GL_ONE);
                    submit(program, true, drawn, gradientUv, faceOf, at, null, plain, normals, LightmapTextureManager.MAX_LIGHT_COORDINATE);

                    return;
                }

                /* The color without the texture */
                if (gradientUv != null)
                {
                    RenderSystem.setShaderTexture(0, OutlineGradientTexture.of(spread));
                    submit(program, true, drawn, gradientUv, faceOf, at, null, plain, normals, light);
                }
                else
                {
                    RenderSystem.setShaderTexture(0, white);
                    submit(program, true, drawn, imageUv, faceOf, at, sides, solid, normals, light);
                }

                /* The texture over it, with the blending of the mode */
                RenderSystem.depthMask(false);

                if (mode == OutlineTextureMode.ADD)
                {
                    RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE);
                }
                else if (mode == OutlineTextureMode.SCREEN)
                {
                    RenderSystem.blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_COLOR, GL11.GL_ZERO, GL11.GL_ONE);
                }
                else
                {
                    GL14.glBlendColor(0F, 0F, 0F, style.textureMix());
                    RenderSystem.blendFuncSeparate(GL14.GL_CONSTANT_ALPHA, GL14.GL_ONE_MINUS_CONSTANT_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);
                }

                RenderSystem.setShaderTexture(0, image);
                submit(program, true, drawn, imageUv, faceOf, at, null, plain, normals, LightmapTextureManager.MAX_LIGHT_COORDINATE);
            }
            finally
            {
                RenderSystem.blendFuncSeparate(blend[0], blend[1], blend[2], blend[3]);
                GL14.glBlendColor(blendColor[0], blendColor[1], blendColor[2], blendColor[3]);
                RenderSystem.depthMask(mask);
            }
        }

        /** Draws the triangles: the positions as drawn, their UV, the color of every vertex (or the one color), at the maximum light. */
        private static void submit(ShaderProgram program, boolean pack, float[] drawn, float[] uvs, int[] faceOf, int at, byte[] colors, float[] color, float[] normals, int light)
        {
            BufferBuilder builder = Tessellator.getInstance().getBuffer();

            builder.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);

            for (int i = 0; i < at; i++)
            {
                /* Twice the side is added to the u for the own program, which reads the side from there; the program of a pack reads the plain UV */
                builder.vertex(drawn[i * 3], drawn[i * 3 + 1], drawn[i * 3 + 2])
                    .color(colors == null ? channel(color[0]) : colors[i * 4] & 255, colors == null ? channel(color[1]) : colors[i * 4 + 1] & 255,
                        colors == null ? channel(color[2]) : colors[i * 4 + 2] & 255, colors == null ? channel(color[3]) : colors[i * 4 + 3] & 255)
                    .texture(uvs[i * 2] + (pack ? 0F : 2F * faceOf[i]), uvs[i * 2 + 1])
                    .overlay(OverlayTexture.DEFAULT_UV)
                    .light(light)
                    .normal(normals[i * 3], normals[i * 3 + 1], normals[i * 3 + 2])
                    .next();
            }

            BuiltBuffer built = builder.endNullable();

            if (built != null)
            {
                RenderSystem.setShader(() -> program);

                /* A layer that is lit reads the lightmap in its program (the texture of the second slot, which the game sets up when its manager is turned on) */
                LightmapTextureManager manager = MinecraftClient.getInstance().gameRenderer.getLightmapTextureManager();
                boolean lit = light != LightmapTextureManager.MAX_LIGHT_COORDINATE;

                if (lit)
                {
                    manager.enable();
                }

                try
                {
                    BufferRenderer.drawWithGlobalProgram(built);
                }
                finally
                {
                    if (lit)
                    {
                        manager.disable();
                    }
                }
            }
        }

        /**
         * The side of the Faces mode a face of the shell is, by where its normal points in the space of the form: top is up, bottom down, and front, right, back
         * and left the horizontal ones as the cubic models name them (front is the negative Z). The axes of a vanilla cuboid are flipped and turn with every
         * bone, so the sides of a mob are fixed to the form and do not turn with its limbs.
         */
        private int sideOf(OutlineMobCuboid cuboid, int face, Vector3f normal)
        {
            return this.sideOf(cuboid.matrix, face, normal);
        }

        private int sideOf(Matrix4f matrix, int face, Vector3f normal)
        {
            normal.set(OutlineShellBuilder.NORMALS[face][0], OutlineShellBuilder.NORMALS[face][1], OutlineShellBuilder.NORMALS[face][2]);
            matrix.transformDirection(normal);
            this.toForm.transformDirection(normal);

            float x = Math.abs(normal.x);
            float y = Math.abs(normal.y);
            float z = Math.abs(normal.z);

            if (x >= y && x >= z)
            {
                return normal.x > 0F ? 1 : 3;
            }

            return y >= z ? (normal.y > 0F ? 4 : 5) : (normal.z > 0F ? 2 : 0);
        }

        /** The value of a channel of the four corners of a face (around it) at {@code s}, {@code t} between them. */
        private static float bilerp(float[][] corners, int channel, float s, float t)
        {
            float bottom = corners[0][channel] + (corners[1][channel] - corners[0][channel]) * s;
            float top = corners[3][channel] + (corners[2][channel] - corners[3][channel]) * s;

            return bottom + (top - bottom) * t;
        }

        private static int channel(float value)
        {
            return Math.max(0, Math.min(255, (int) (value * 255F + 0.5F)));
        }
    }
}
