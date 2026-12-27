package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.effects.color.render.ColorElementPlans;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.geometry.GeometryStream;
import mchorse.bbs_mod.modifiers.geometry.ShapedStack;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;
import mchorse.bbs_mod.rendering.soft.SoftClass;
import mchorse.bbs_mod.rendering.soft.SoftOpacityPolicy;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;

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
        MatrixStack root = ShapedStack.copyOf(stack);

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
        MatrixStack root = ShapedStack.copyOf(stack);

        GroupPass first = passes.get(0);

        active = new Scope(previous, first.set(), first.opacity(), toForm, light, root, first.glint(), first.plan(), bounds);
        active.others = List.copyOf(passes.subList(1, passes.size()));
        active.membership = first.membership();
        active.form = picking ? null : form;

        return active;
    }

    /** Runs a draw that shows nothing, so its cuboids are of no outline: they would be there twice. */
    public static void without(Runnable draw)
    {
        Scope previous = active;
        Scope previousMask = maskScope;

        active = null;
        maskScope = null;

        try
        {
            draw.run();
        }
        finally
        {
            active = previous;
            maskScope = previousMask;
        }
    }

    /**
     * Called when a part of a mob draws one of its cuboids: keeps it, once, for the form that is being drawn.
     *
     * @param layer the layer the cuboid is drawn into, which tells the texture it is drawn with
     * @param bone  the bone of the mob the cuboid belongs to, which tells the layers of the Limb scope that reach it ({@code null} for a part that is no bone)
     * @param stream what is done to the points of the cuboid, or {@code null} for nothing
     */
    public static void collect(ModelPart.Cuboid cuboid, MatrixStack.Entry entry, RenderLayer layer, String bone, Matrix4f stretch, GeometryStream stream)
    {
        if (active != null)
        {
            active.add(cuboid, entry.getPositionMatrix(), layer, bone, stretch, stream);
        }

        if (maskScope != null)
        {
            maskScope.add(cuboid, entry.getPositionMatrix(), layer, bone, stretch, stream);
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
        MatrixStack root = ShapedStack.copyOf(stack);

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
        final Matrix4f toForm;
        /** The box of every corner of every cuboid in the space of the form, or {@code null} until it is needed. */
        private float[] formBox;

        /** Where the gradient and the Rainbow are measured, and whether the draw is replayed from a queue (it leaves depth to the queue). */
        OutlineImmediateLayers.Space space;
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
        ColorPassPlan plan;
        final ColorBounds mobBounds;
        /** The groups of shells after the first one, when the render layers give them other effects or opacity: each is drawn with its own (see {@link #draw}). */
        private List<GroupPass> others = List.of();
        /** Whether the body of the mob is opaque: only then the shells are queued apart (a translucent mob is queued with its own shells, see {@link #close}). */
        private boolean bodyOpaque;
        /** Whether the draw that runs is the replay of a faint group after the frame (see {@link #routeGroups}). */
        boolean faintReplay;
        /** The groups of shells already queued by {@link #routeGroups}. */
        private final Set<OutlineMobLayers> routed = Collections.newSetFromMap(new IdentityHashMap<>());
        /** The render layers the shells of the group that is drawn belong to, or {@code null} when the scope does not tell them apart: the contour of a Visual outline takes them by it. */
        RenderLayerSet membership;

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

        private void add(ModelPart.Cuboid cuboid, Matrix4f matrix, RenderLayer layer, String bone, Matrix4f stretch, GeometryStream stream)
        {
            if (this.seen.put(cuboid, Boolean.TRUE) == null)
            {
                this.cuboids.add(OutlineMobCuboid.of(cuboid, new Matrix4f(matrix), layer, bone, stretch == null ? ShapedStack.stretchOf(this.root) : stretch, stream == null ? null : stream.within(matrix)));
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
            OutlineMobLayersDraw.captureContours(this);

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
        void eachGroup(Runnable action)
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
            /* A mob of a group is hidden by the silhouette of the whole, a mob alone by its own; the outlines that go around every cube are hidden by the depth only, and no mask is made for them */
            boolean solid = !replay && this.bodyOpaque && SoftOpacityPolicy.classify(this.leastOpacity()) == SoftClass.OPAQUE;

            /* A body that is not opaque left no depth in the frame for them: the mask brings it */
            if (!solid || this.layers.stream().anyMatch((layer) -> OutlineGeometryPaint.overBody(layer.style()) < 1F))
            {
                boolean depth = !solid && this.showsOverBody();
                int whole = OutlineGroupShells.premask(depth);

                this.bodyMask = whole != 0 ? whole : this.renderMask(depth);
            }

            this.findFieldCuboids();

            try
            {
                List<OutlineGeometryLayer> sorted = this.layers.stream().filter((layer) -> OutlineGeometryPaint.fades(layer.style()) || !solid && OutlineGeometryPaint.overBody(layer.style()) > 0F).toList();

                if (!sorted.isEmpty())
                {
                    OutlineImmediateLayers.depthOnly(() -> OutlineImmediateLayers.run(sorted, this.opacity, true, space, (program, grow, color, layer) -> OutlineMobLayersDraw.drawLayer(this, program, grow, color, layer)));
                }

                OutlineImmediateLayers.run(this.layers, this.opacity, !replay, space, (program, grow, color, layer) -> OutlineMobLayersDraw.drawLayer(this, program, grow, color, layer));

                OutlineMobLayersDraw.drawFlat(this);
                OutlineMobGlow.glow(this);
                OutlineMobGlow.redraws(this);
                OutlineMobGlow.glintOrDefer(this);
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

        /** @return whether some layer goes around every cube, or its inner lines are fading */
        boolean showsOverBody()
        {
            return this.layers.stream().anyMatch((layer) -> OutlineGeometryPaint.overBody(layer.style()) > 0F);
        }

        /** @return how the body cuts a layer */
        OutlineCut cutOf(OutlineGeometryStyle style)
        {
            return OutlineCut.of(this.bodyMask, OutlineGeometryPaint.overBody(style));
        }

        /** @param depth whether the depth of the body is needed too (see {@link OutlineBodyMask#depthOf}) */
        int renderMask(boolean depth)
        {
            return OutlineMobMask.render(this.maskParts(), depth);
        }

        private List<OutlineMobMask.Part> maskParts()
        {
            return OutlineMobLayersDraw.maskParts(this);
        }

        float opacityOf(OutlineMobCuboid cuboid)
        {
            if (this.boneOpacity == null || cuboid.bone == null)
            {
                return this.opacity;
            }

            Float bone = this.boneOpacity.apply(cuboid.bone, this.plan);

            return bone == null ? this.opacity : bone;
        }

        private float leastOpacity()
        {
            float least = this.opacity;

            for (OutlineMobCuboid cuboid : this.cuboids)
            {
                least = Math.min(least, this.opacityOf(cuboid));
            }

            return least;
        }

        void findFieldCuboids()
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
                    this.viaField.add(cuboid);
                    this.geometry.add(cuboid);
                }
            }
        }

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

        ColorBounds bounds(float grow)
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

        Mesh build(List<OutlineMobCuboid> cuboids, float grow, Map<OutlineMobCuboid, boolean[]> keep, boolean inFormToo, boolean luminous)
        {
            return this.build(cuboids, grow, keep, inFormToo, luminous, true);
        }

        /** @param apart as in {@link OutlineMobMesh#build} */
        Mesh build(List<OutlineMobCuboid> cuboids, float grow, Map<OutlineMobCuboid, boolean[]> keep, boolean inFormToo, boolean luminous, boolean apart)
        {
            return OutlineMobMesh.build(this.toForm, cuboids, grow, keep, inFormToo, luminous, apart);
        }

        record Batch(int texture, float alpha, ColorPassPlan steps)
        {
            Batch(int texture, float alpha)
            {
                this(texture, alpha, ColorPassPlan.EMPTY);
            }
        }

        /** @param holes what is left out of it when it is drawn, or {@code null} */
        record Mesh(float[] drawn, float[] uvs, float[] normals, int[] faceOf, float[] inForm, int at, ShellHoles holes)
        {
            Mesh(float[] drawn, float[] uvs, float[] normals, int[] faceOf, float[] inForm, int at)
            {
                this(drawn, uvs, normals, faceOf, inForm, at, null);
            }
        }
    }
}
