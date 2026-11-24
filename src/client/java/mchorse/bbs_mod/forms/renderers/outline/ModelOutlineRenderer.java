package mchorse.bbs_mod.forms.renderers.outline;

import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.RenderClock;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.render.vao.BOBJModelVAO;
import mchorse.bbs_mod.effects.color.render.ColorElementPlans;
import mchorse.bbs_mod.effects.color.render.ColorModifierPlans;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.model.ModelPoseSnapshot;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGeometryModifiers;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGeometryRenderer;
import mchorse.bbs_mod.models.scene.MaterialDrawSettings;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.outline.OutlinePart;
import mchorse.bbs_mod.modifiers.outline.OutlineScreenGradient;
import mchorse.bbs_mod.modifiers.outline.OutlineStyle;
import mchorse.bbs_mod.modifiers.outline.OutlineTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerReach;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder.BuiltBuffer;
import net.minecraft.client.util.math.MatrixStack;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.IntSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** GameRenderer-owned lifetime; a scope carries the root's style through all attached forms. */
public final class ModelOutlineRenderer implements AutoCloseable
{
    public interface Host
    {
        ModelOutlineRenderer bbs$getModelOutlines();
    }

    /** The mask views of the world, one per layer of outlines (see {@code OutlineTable}); they are kept from frame to frame. */
    private final List<OutlineView> worldViews = new ArrayList<>();
    private final Deque<OutlineView> previews = new ArrayDeque<>();
    private final OutlineLayerCapture layers = new OutlineLayerCapture();
    private final long epoch = System.nanoTime();
    private Group active;
    private boolean worldFrame;
    private boolean capturing;
    /** How much of the opacity of the styles the draw that is running shows: a translucent bone of a mob (1 for the rest) */
    private float opacity = 1F;
    /** While a mob is drawn bone by bone: the limb of the group being drawn ({@code null}: the rest of the mob) */
    private String routedLimb;
    private boolean routed;
    /** The render layers of the shells whose layers of the game are being drawn (see {@link #withShellScope}), or {@code null}. */
    private RenderLayerSet shellScope;
    private int targetDepth;

    public static ModelOutlineRenderer get()
    {
        return ((Host) MinecraftClient.getInstance().gameRenderer).bbs$getModelOutlines();
    }

    public void beginWorld()
    {
        for (OutlineView view : this.worldViews)
        {
            view.reset();
        }

        this.active = null;
        this.worldFrame = true;
    }

    public void finishWorld()
    {
        this.worldFrame = false;

        /* In the order of the layers: each is composited over the previous one */
        for (OutlineView view : this.worldViews)
        {
            view.finish(this.seconds());
        }
    }

    public Scope begin(Form form, boolean ui, boolean picking)
    {
        return this.begin(form, ui, picking, 1F);
    }

    /** @param opacity the opacity the form is drawn with (a fading Trail copy): the outline fades with it and a hidden form has none */
    public Scope begin(Form form, boolean ui, boolean picking, float opacity)
    {
        Group previous = this.active;
        boolean offscreen = BBSRendering.isRenderingOffscreen();

        if (picking || BBSRendering.isIrisShadowPass())
        {
            this.active = null;

            return new Scope(previous, null);
        }

        /* Outline modifiers on this form: they take over the forms below it, even inside an outlined root (nearest owner wins) */
        OutlineTable table = OutlineModifiers.tableOf(form);
        boolean nested = previous != null && previous.offscreen == offscreen;

        if (nested && table == null)
        {
            return new Scope(previous, null);
        }

        this.active = null;

        /* The opacity of each element is applied when it is captured (see Group#elements): here only a form that is not drawn at all has no outline */
        List<Entry> entries = table != null && opacity > 0F ? entriesOf(table, 1F) : List.of();

        if (entries.isEmpty())
        {
            return new Scope(previous, null);
        }

        boolean inWorld = this.worldFrame && !ui && !offscreen && this.targetDepth == 0;

        /* The views of the layers: a form inside an outlined root adds its layers to the views of the root */
        List<OutlineView> views = nested ? previous.views : inWorld ? this.worldViews : new ArrayList<>();

        for (Entry entry : entries)
        {
            entry.view = this.viewAt(views, entry.layer);

            /* A body part that the modifier of its owner reaches is outlined with the entry of the owner (same id, same view): the contour is drawn between different ids, and the base
             * and its part are one silhouette. A part that has a modifier of its own keeps an entry of its own */
            Entry shared = nested && entry.source != null && !entry.source.isEmpty() ? previous.entryOf(entry.source) : null;

            if (shared != null)
            {
                entry.view = shared.view;
                entry.id = shared.id;
            }
        }

        ModelInstance owner = form instanceof ModelForm model ? ModelFormRenderer.getModel(model) : null;

        this.active = new Group(views, owner, offscreen, inWorld, entries, elementOpacities(form, opacity));

        /* The scope that made the views of a preview composites and returns them; the world finishes its own */
        return new Scope(previous, nested || inWorld ? null : views);
    }

    /** The view of a layer, made (or taken from the pool of the previews) when the layers reach that far for the first time. */
    private OutlineView viewAt(List<OutlineView> views, int layer)
    {
        while (views.size() <= layer)
        {
            OutlineView view = views == this.worldViews ? null : this.previews.pollFirst();

            views.add(view != null ? view : new OutlineView());
        }

        return views.get(layer);
    }

    /**
     * The opacity each element of the form is drawn with: the one the form has (the context, the color of the form) after the Color Alpha modifiers that reach the element by render
     * layer. The contour of an outline follows the opacity of the elements it reaches, as everything else does, and a hidden element has none.
     */
    private static ElementOpacities elementOpacities(Form form, float contextOpacity)
    {
        ColorPassPlan plan = ColorModifierPlans.planOf(form);
        float formOpacity = contextOpacity * formAlpha(form);
        Map<RenderLayerSet, Float> shells = new HashMap<>();
        OutlineGeometryTable table = OutlineGeometryModifiers.wholeTableOf(form);

        if (table != null)
        {
            for (RenderLayerSet membership : table.memberships())
            {
                shells.put(membership, plan.forElement(membership).alphaOfForm(formOpacity));
            }
        }

        return new ElementOpacities(ColorElementPlans.bodyOf(plan).alphaOfForm(formOpacity), shells, plan, formOpacity);
    }

    /** @return the alpha of the color of a form that has one (a model, a billboard, a block...), 1 for the rest */
    private static float formAlpha(Form form)
    {
        return form.get("color") instanceof ValueColor color ? color.get().a : 1F;
    }

    /**
     * @param plan    the effects of the color modifiers of the form, to ask the opacity of any set of render layers
     * @param opacity the opacity of the form before those effects
     */
    private record ElementOpacities(float body, Map<RenderLayerSet, Float> shells, ColorPassPlan plan, float opacity)
    {
        /** @return the opacity of the element that is in the render layers of a contour: the body for the layer 0 alone, else what the Color Alpha modifiers that reach those layers leave */
        private float of(RenderLayerSet output)
        {
            return output.equals(RenderLayerSet.BASE) ? this.body : this.plan.forElement(output).alphaOfForm(this.opacity);
        }
    }

    private static List<Entry> entriesOf(OutlineTable table, float opacity)
    {
        List<Entry> entries = new ArrayList<>();
        int layer = 0;

        for (List<OutlinePart> parts : table.layers(opacity))
        {
            for (OutlinePart part : parts)
            {
                entries.add(new Entry(layer, part.style(), part.only(), part.except(), part.covers(), part.reach(), part.output(), part.source()));
            }

            layer += 1;
        }

        return entries;
    }

    /** Captures nested forms in their own target, before its texture returns to the parent view. */
    public void renderTarget(Runnable render)
    {
        Group previous = this.active;

        this.active = null;
        this.targetDepth++;

        try
        {
            render.run();
        }
        finally
        {
            this.targetDepth--;
            this.active = previous;
        }
    }

    public void captureModel(ModelInstance model, MatrixStack stack, Color color, int light, int overlay, ShapeKeys keys)
    {
        this.captureModel(model, stack, color, light, overlay, keys, Map.of(), true);
    }

    public void captureModel(ModelInstance model, MatrixStack stack, Color color, int light, int overlay, ShapeKeys keys, Map<String, Link> textures, boolean originalMaterials)
    {
        this.captureModel(model, stack, color, light, overlay, keys, textures, originalMaterials, MaterialDrawSettings.defaults());
    }

    public void captureModel(ModelInstance model, MatrixStack stack, Color color, int light, int overlay, ShapeKeys keys, Map<String, Link> textures, boolean originalMaterials, MaterialDrawSettings materials)
    {
        Group group = this.active;

        if (group == null)
        {
            return;
        }

        Runnable full = () ->
        {
            if (model.culling)
            {
                RenderSystem.enableCull();
            }
            else
            {
                RenderSystem.disableCull();
            }

            model.render(stack, BBSShaders::getOutlineMask, color, light, overlay, null, keys, textures, originalMaterials, materials);
        };
        boolean owner = model == group.owner;
        float[] frame = null;

        for (Entry entry : group.entries)
        {
            /* A gradient lies on the box of the model of the form (not on its body parts, nor the whole screen): where that box is on the screen */
            if (owner && entry.gradient.active())
            {
                frame = frame == null ? OutlineGradientFrame.of(model, stack) : frame;
                entry.view.gradientFrame(entry.id, frame);
            }

            /* The body is the render layer 0: an outline that does not reach it leaves the body out of its silhouette */
            if (!entry.reach.reaches(RenderLayerSet.BASE))
            {
                continue;
            }

            if (owner)
            {
                this.capture(group, entry, () -> this.restricted(model, entry, full));
            }
            else if (entry.layers)
            {
                /* The model of a form attached to the owner: outlined with the style that covers the form, not by limb */
                this.capture(group, entry, full);
            }
        }
    }

    /**
     * Adds the shells of an outline (Geometry) to the silhouette the contour of the Visual outlines that reach them by render layer is made from, by the same rule as every effect
     * (the layer 0 included: a shell in the layer 0 is in the contour of an outline that includes the layer 0, which is the default).
     */
    public void captureShells(ModelInstance model, MatrixStack stack, OutlineGeometryTable shells, Link texture, int light, IntSupplier bodyMask)
    {
        Group group = this.active;

        if (group == null || shells == null || model != group.owner)
        {
            return;
        }

        /* The walls of the inverted boxes of the shells stand in front of the body along the edges of every cube (the limbs of a form touch each other): the color of the outline paints the body
         * over them, but the mask has no body drawn over, so they came out as lines inside the form. The silhouette of the body leaves them out, as it does for a translucent body */
        boolean reached = false;

        for (RenderLayerSet membership : shells.memberships())
        {
            for (Entry entry : group.entries)
            {
                reached |= entry.reach.reaches(membership);
            }
        }

        if (!reached)
        {
            return;
        }

        int hidden = bodyMask.getAsInt();

        for (RenderLayerSet membership : shells.memberships())
        {
            Predicate<OutlineGeometryStyle> only = shells.stylesOf(membership);
            Runnable draw = () -> this.withBodyMask(hidden, () -> OutlineGeometryRenderer.redraw(model, stack, shells, BBSShaders::getOutlineMask, new Color().set(1F, 1F, 1F, 1F), light, texture, OutlineGeometryRenderer.Redraw.PLAIN, only, 0));

            for (Entry entry : group.entries)
            {
                if (entry.reach.reaches(membership))
                {
                    this.capture(group, entry, entry.idOf(membership, group), group.elements.shells().getOrDefault(membership, 1F), () -> this.restricted(model, entry, draw));
                }
            }
        }
    }

    /**
     * Adds the shells of the Outline (Geometry) of a flat form to the silhouette of the Visual outlines that reach their render layers (the layer 0 included, by the same rule as every effect).
     * The entries that cover the form (a flat form has no limbs) are the ones that take them, each group of shells under an id of its own, as {@link #captureShells} does for a model.
     *
     * @param geometry the buffer of the shells of a group (the render layers they belong to), or {@code null} when it draws nothing; it is made when it is captured
     */
    public void captureFlatShells(OutlineGeometryTable shells, Function<RenderLayerSet, Supplier<BuiltBuffer>> geometry)
    {
        for (RenderLayerSet membership : shells == null ? List.<RenderLayerSet>of() : shells.memberships())
        {
            Supplier<BuiltBuffer> made = geometry.apply(membership);

            if (made == null)
            {
                continue;
            }

            /* The ring is made once for the group, whatever number of outlines reach it */
            BuiltBuffer[] cache = {null};
            int[] texture = {0};

            try
            {
                this.captureShellGroup(membership, () -> this.drawShared(made, cache, texture));
            }
            finally
            {
                if (cache[0] != null)
                {
                    cache[0].release();
                }
            }
        }
    }

    /**
     * The same for a family that draws its shells with the mask program itself (the hull of a block, an item or a structure).
     *
     * @param draw the draw of the shells of a group into the mask (it uses the program {@code BBSShaders.getOutlineMask()} and puts the state back), or {@code null} when it draws nothing
     */
    public void captureShellDraws(OutlineGeometryTable shells, Function<RenderLayerSet, Runnable> draw)
    {
        Group group = this.active;

        if (group == null || shells == null)
        {
            return;
        }

        for (RenderLayerSet membership : shells.memberships())
        {
            Runnable made = draw.apply(membership);

            if (made != null)
            {
                this.captureShellGroup(membership, made);
            }
        }
    }

    /**
     * The shells of one group (the render layers they belong to) in the silhouette of the Visual outlines that reach those layers, under the id of the group and with its opacity (or the one
     * of the output layer of each entry). Only the entries that cover the form take it.
     *
     * @param draw the draw of the shells into the mask, which uses {@link #drawIntoMask} for a buffer or the program of the mask itself
     */
    public void captureShellGroup(RenderLayerSet membership, Runnable draw)
    {
        Group group = this.active;

        if (group == null)
        {
            return;
        }

        for (Entry entry : group.entries)
        {
            if (entry.layers && entry.reach.reaches(membership))
            {
                this.capture(group, entry, entry.idOf(membership, group), group.elements.shells().getOrDefault(membership, 1F), draw);
            }
        }
    }

    /** Draws a buffer into the mask of the contour that is being captured (from inside a draw given to {@link #captureShellGroup}). */
    public void drawIntoMask(BuiltBuffer buffer)
    {
        this.layers.draw(buffer, BBSShaders.getOutlineMask());
    }

    /**
     * Runs a draw into the mask that leaves out what the silhouette of the body covers. The mask program is the mod's own, so it does this with a shader pack too, with nothing patched
     * (the redraw of a shell only sets it for a program that is not a pack's, which this is not).
     */
    public void withBodyMask(int silhouette, Runnable draw)
    {
        ShaderProgram mask = BBSShaders.getOutlineMask();
        GlUniform uniform = silhouette != 0 && mask != null ? mask.getUniform("UseMask") : null;

        if (uniform == null)
        {
            draw.run();

            return;
        }

        int previous = RenderSystem.getShaderTexture(3);

        RenderSystem.setShaderTexture(3, silhouette);
        uniform.set(1);

        try
        {
            draw.run();
        }
        finally
        {
            uniform.set(0);
            RenderSystem.setShaderTexture(3, previous);
        }
    }

    /** Draws the mask of the model restricted to the limbs the entry reaches: the groups of a cubic model, the bones of a BOBJ one. */
    private void restricted(ModelInstance model, Entry entry, Runnable full)
    {
        if (entry.only == null && entry.except == null)
        {
            full.run();
        }
        else if (model.model instanceof Model cubic)
        {
            ModelPoseSnapshot.capture(cubic.getAllGroups()).restrictVisible((group) -> entry.reaches(LimbTarget.boneId(group.id))).during(full);
        }
        else if (model.model instanceof BOBJModel bobj && bobj.getVao() != null)
        {
            BOBJModelVAO vao = bobj.getVao();
            boolean[] filter = new boolean[bobj.getArmature().orderedBones.size()];

            for (BOBJBone bone : bobj.getArmature().orderedBones)
            {
                if (bone.index >= 0 && bone.index < filter.length)
                {
                    filter[bone.index] = entry.reaches(LimbTarget.boneId(bone.name));
                }
            }

            vao.setBoneFilter(filter);

            try
            {
                full.run();
            }
            finally
            {
                vao.setBoneFilter(null);
            }
        }
        else if (entry.only == null)
        {
            /* A model with no limbs to tell apart: only the entry that covers the form draws it */
            full.run();
        }
    }

    /**
     * Runs a draw whose layers of the game are the shells of an Outline (Geometry) of these render layers (the outline of a text is the text drawn again): what the layers hold goes to the
     * silhouette of the Visual outlines that reach them, under the id of that group, and not to the one of the body.
     */
    public void withShellScope(RenderLayerSet membership, Runnable draw)
    {
        RenderLayerSet previous = this.shellScope;

        this.shellScope = membership;

        try
        {
            draw.run();
        }
        finally
        {
            this.shellScope = previous;
        }
    }

    public void captureLayer(BuiltBuffer buffer)
    {
        Group group = this.active;

        if (group == null)
        {
            return;
        }

        RenderLayerSet scope = this.shellScope;

        if (scope != null)
        {
            for (Entry entry : group.entries)
            {
                if (entry.layers && entry.reach.reaches(scope))
                {
                    this.capture(group, entry, entry.idOf(scope, group), group.elements.shells().getOrDefault(scope, 1F), () -> this.layers.draw(buffer, BBSShaders.getOutlineMask()));
                }
            }

            return;
        }

        for (Entry entry : group.entries)
        {
            /* A mob drawn bone by bone sends the layer to every style that reaches the bones of the group */
            if (entry.reach.reaches(RenderLayerSet.BASE) && (this.routed ? entry.reaches(this.routedLimb) : entry.layers))
            {
                this.capture(group, entry, () -> this.layers.draw(buffer, BBSShaders.getOutlineMask()));

                if (!this.routed)
                {
                    return;
                }
            }
        }
    }

    /** @return whether an outline scope is open: what is drawn now can be captured */
    public boolean isActive()
    {
        return this.active != null;
    }

    /**
     * Runs a draw whose outline shows only a part of the opacity of the styles: a bone of a mob that is translucent has the outline of its
     * opacity.
     */
    public void opacity(float factor, Runnable draw)
    {
        float previous = this.opacity;

        this.opacity = Math.max(0F, Math.min(1F, factor));

        try
        {
            draw.run();
        }
        finally
        {
            this.opacity = previous;
        }
    }

    /** @return the limb target ids the styles of the outline name (none outside an outline, or when every style covers the whole form) */
    public Set<String> namedLimbs()
    {
        Set<String> limbs = new HashSet<>();

        if (this.active != null)
        {
            for (Entry entry : this.active.entries)
            {
                if (entry.only != null)
                {
                    limbs.addAll(entry.only);
                }

                if (entry.except != null)
                {
                    limbs.addAll(entry.except);
                }
            }
        }

        return limbs;
    }

    /** @return which styles reach a limb, one bit each: the limbs with the same value can be drawn together */
    public int reachSignature(String limb)
    {
        int signature = 0;

        if (this.active != null)
        {
            for (int i = 0; i < this.active.entries.size(); i++)
            {
                signature |= this.active.entries.get(i).reaches(limb) ? 1 << i : 0;
            }
        }

        return signature;
    }

    /**
     * Runs the draw of a group of bones of a mob: the layers it records go to the styles that reach {@code limb} (a bone of the group), and
     * not to the one style that covers the form.
     *
     * @param limb a limb target id, or {@code null} for the part of the mob no limb names
     */
    public void route(String limb, Runnable draw)
    {
        boolean previousRouted = this.routed;
        String previousLimb = this.routedLimb;

        this.routed = true;
        this.routedLimb = limb;

        try
        {
            draw.run();
        }
        finally
        {
            this.routed = previousRouted;
            this.routedLimb = previousLimb;
        }
    }

    /** The same, with the geometry built only when the capture runs (a draw that is deferred or skipped never builds it). */
    public void captureLayer(Supplier<BuiltBuffer> geometry)
    {
        Group group = this.active;

        if (group == null)
        {
            return;
        }

        /* Every outline that covers the form and reaches the layer 0 takes the quad (each in its own view), from one buffer made once and the texture it was made with */
        BuiltBuffer[] made = {null};
        int[] texture = {0};

        try
        {
            for (Entry entry : group.entries)
            {
                if (entry.layers && entry.reach.reaches(RenderLayerSet.BASE))
                {
                    this.capture(group, entry, () -> this.drawShared(geometry, made, texture));
                }
            }
        }
        finally
        {
            if (made[0] != null)
            {
                made[0].release();
            }
        }
    }

    /** Draws a buffer that several captures share: it is made the first time (with the texture it binds) and drawn again with that texture. */
    private void drawShared(Supplier<BuiltBuffer> geometry, BuiltBuffer[] made, int[] texture)
    {
        int bound = RenderSystem.getShaderTexture(0);

        try
        {
            if (made[0] == null)
            {
                made[0] = geometry.get();
                texture[0] = RenderSystem.getShaderTexture(0);
            }
            else
            {
                RenderSystem.setShaderTexture(0, texture[0]);
            }

            if (made[0] != null)
            {
                this.layers.draw(made[0], BBSShaders.getOutlineMask());
            }
        }
        finally
        {
            RenderSystem.setShaderTexture(0, bound);
        }
    }

    private void capture(Group group, Entry entry, Runnable draw)
    {
        this.capture(group, entry, entry.id, group.elements.body(), draw);
    }

    /**
     * @param own the opacity of the element that is captured
     * @return the opacity of the contour: the one of the element it belongs to by its output layer; with the default output (the layer 0, the body) it is the opacity of what is captured, as always
     */
    private static float contourOpacity(Group group, Entry entry, float own)
    {
        return entry.output.equals(RenderLayerSet.BASE) ? own : group.elements.of(entry.output);
    }

    /**
     * @param id      the id of the silhouette in the mask: what has another id is outlined apart from it (see {@link Entry#idOf})
     * @param factor  the opacity of the element that is captured: its contour fades with it, and one that is not drawn has none
     */
    private void capture(Group group, Entry entry, int id, float factor, Runnable draw)
    {
        factor = contourOpacity(group, entry, factor);

        if (factor <= 0.001F)
        {
            return;
        }

        if (this.capturing || BBSRendering.isIrisShadowPass())
        {
            return;
        }

        this.capturing = true;

        try
        {
            float shown = factor;

            entry.view.capture(() ->
            {
                entry.uniforms(BBSShaders.getOutlineMask(), group.depthSampleRadius, this.opacity * Math.min(1F, shown), id);
                draw.run();
            });
        }
        finally
        {
            this.capturing = false;
        }
    }

    private float seconds()
    {
        return (float) ((System.nanoTime() - this.epoch) / 1_000_000_000D);
    }

    @Override
    public void close()
    {
        this.worldViews.forEach(OutlineView::close);
        this.worldViews.clear();
        this.previews.forEach(OutlineView::close);
        this.previews.clear();
        this.layers.close();
    }

    public final class Scope implements AutoCloseable
    {
        private final Group previous;
        /** The views this scope made, in the order of the layers, or {@code null} when it made none. */
        private final List<OutlineView> locals;

        private Scope(Group previous, List<OutlineView> locals)
        {
            this.previous = previous;
            this.locals = locals;
        }

        @Override
        public void close()
        {
            ModelOutlineRenderer.this.active = this.previous;

            if (this.locals != null)
            {
                for (OutlineView local : this.locals)
                {
                    try
                    {
                        local.finish(ModelOutlineRenderer.this.seconds());
                    }
                    finally
                    {
                        ModelOutlineRenderer.this.previews.addFirst(local);
                    }
                }
            }
        }
    }

    /** One style of an outline and what it draws: only some limbs, or everything except some limbs (and the vanilla layers). */
    private static final class Entry
    {
        /** The speed a style with a custom gradient sends: below the -1 of a plain color, so the composition tells them apart. */
        private static final float GRADIENT_SPEED = -2F;

        private final Color color;
        private final float thickness;
        private final float speed;
        private final float scale;
        /** The custom gradient of the style ({@link OutlineScreenGradient#NONE} when it has none). */
        private final OutlineScreenGradient gradient;
        /** The clock of the rainbow in seconds (the tick of the modifier over 20), or NaN without a rainbow. */
        private final float seconds;
        private final boolean deterministic;
        private final Set<String> only;
        private final Set<String> except;
        private final boolean layers;
        /** The layer of the outline it belongs to: the pass whose mask view it is captured in. */
        private final int layer;
        private OutlineView view;
        private int id;
        /** The modifier that made the entry when it covers the whole form, or {@code null}: the entry of a body part that the same modifier reaches shares the id of the owner's. */
        private final String source;

        /** The render layers the modifier is included in and excludes: the elements in its silhouette. */
        private final RenderLayerReach reach;
        /** The render layers its contour belongs to: the contour has the opacity of the element that is in them (the body for the layer 0 alone). */
        private final RenderLayerSet output;

        private Entry(int layer, OutlineStyle style, Set<String> only, Set<String> except, boolean layers, RenderLayerReach reach, RenderLayerSet output, String source)
        {
            this.source = source;
            this.reach = reach;
            this.output = output;
            this.layer = layer;
            /* A gradient has its own alpha in every color, so the color of the entry only carries the opacity of the draw */
            this.color = new Color().set(style.gradient().active() ? 0xFFFFFFFF : style.color());
            this.gradient = style.gradient();
            this.thickness = style.thickness();
            /* The speed says what colors the outline: a rainbow, a gradient (-2) or the color (-1) */
            this.speed = style.gradient().active() ? GRADIENT_SPEED : style.rainbow() ? style.rainbowSpeed() : -1F;
            this.scale = style.rainbowScale();
            this.deterministic = style.deterministic();
            /* The clock of the frame, or the wall clock the way the glint reads it */
            this.seconds = !style.rainbow() ? Float.NaN : style.deterministic() ? style.tick() / 20F : RenderClock.measuringTimeMs() / 1000F;
            this.only = only;
            this.except = except;
            this.layers = layers;
        }

        /** @param limb a limb target id, or {@code null} for the part of the form no limb names */
        private boolean reaches(String limb)
        {
            if (this.only != null)
            {
                return limb != null && this.only.contains(limb);
            }

            return this.except == null || limb == null || !this.except.contains(limb);
        }

        /** The id of the silhouette of each group of shells that is not in the same render layers as the body, made when it is first captured. */
        private final Map<RenderLayerSet, Integer> shellIds = new HashMap<>();

        /**
         * @return the id the elements of a render layer set have in the mask: the one of the body for the layer 0 alone, so what belongs to the same layers is one silhouette
         *         (one contour around all of it), and another id for each other set, so it has a contour of its own, apart from the body's
         */
        private int idOf(RenderLayerSet membership, Group group)
        {
            if (membership.equals(RenderLayerSet.BASE))
            {
                return this.id;
            }

            return this.shellIds.computeIfAbsent(membership, (key) ->
            {
                int shell = this.view.addGroup(this.thickness, group.depthSampleRadius > 0F, this.gradient);

                this.view.copyGradientFrame(this.id, shell);

                return shell;
            });
        }

        private void uniforms(ShaderProgram shader, float depthSampleRadius, float opacity)
        {
            this.uniforms(shader, depthSampleRadius, opacity, this.id);
        }

        private void uniforms(ShaderProgram shader, float depthSampleRadius, float opacity, int id)
        {
            shader.getUniform("OutlineColor").set(this.color.r, this.color.g, this.color.b, this.color.a * opacity);
            shader.getUniform("OutlineStyle").set((float) id, this.thickness, this.speed, this.scale);
            shader.getUniform("DepthSampleRadius").set(depthSampleRadius);

            /* A contour with an opacity of its own is made from the whole silhouette: the alpha of what is captured (an invisible body) does not cut it */
            GlUniform solid = shader.getUniform("SolidAlpha");

            if (solid != null)
            {
                solid.set(this.output.equals(RenderLayerSet.BASE) ? 0F : 1F);
            }
        }
    }

    private static final class Group
    {
        /** The mask view of each layer, shared with the forms nested in this one. */
        private final List<OutlineView> views;
        private final ModelInstance owner;
        private final boolean offscreen;
        private final List<Entry> entries;
        private final float depthSampleRadius;
        /** The opacity of the body and of each group of shells of the form that owns the group. */
        private final ElementOpacities elements;

        /** @return the entry that a modifier made for the form of this group, or {@code null} */
        private Entry entryOf(String source)
        {
            for (Entry entry : this.entries)
            {
                if (source.equals(entry.source))
                {
                    return entry;
                }
            }

            return null;
        }

        private Group(List<OutlineView> views, ModelInstance owner, boolean offscreen, boolean inWorld, List<Entry> entries, ElementOpacities elements)
        {
            this.elements = elements;
            this.views = views;
            this.owner = owner;
            this.offscreen = offscreen;
            this.entries = entries;
            this.depthSampleRadius = inWorld && BBSRendering.isIrisShadersEnabled() ? 0.5F : 0F;

            for (Entry entry : entries)
            {
                /* An entry that shares the id of the owner's was counted with it */
                if (entry.id == 0)
                {
                    entry.id = entry.view.addGroup(entry.thickness, this.depthSampleRadius > 0F, entry.gradient);
                }

                if (!Float.isNaN(entry.seconds))
                {
                    entry.view.useRainbowTime(entry.seconds, entry.deterministic);
                }
            }
        }
    }
}
