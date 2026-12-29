package mchorse.bbs_mod.forms.renderers.outline;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGeometryRenderer;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.models.scene.MaterialDrawSettings;
import mchorse.bbs_mod.modifiers.geometry.CutQuads;
import mchorse.bbs_mod.modifiers.outline.OutlineTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.Minecraft;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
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
    private final OutlineLayerCubes layerCubes = new OutlineLayerCubes();
    private final long epoch = System.nanoTime();
    private OutlineCaptureGroup active;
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
        return ((Host) Minecraft.getInstance().gameRenderer).bbs$getModelOutlines();
    }

    /**
     * @param own the opacity of the element that is captured
     * @return the opacity of the contour: the one of the element it belongs to by its output layer; with the default output (the layer 0, the body) it is the opacity of what is captured, as always
     */
    private static float contourOpacity(OutlineCaptureGroup group, OutlineCaptureGroup.Entry entry, float own)
    {
        return entry.output.equals(RenderLayerSet.BASE) ? own : group.elements.of(entry.output);
    }

    /** @return the draw of a model, with its cubes marked when the outline goes around them */
    private static Runnable marked(OutlineCaptureGroup.Entry entry, Runnable draw)
    {
        return !entry.cubes.isVisible() ? draw : () -> OutlineCubeMarking.during(BBSShaders.getOutlineMask(), entry.view::reserveCubes, entry.cubes, draw);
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
        OutlineCaptureGroup previous = this.active;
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
        List<OutlineCaptureGroup.Entry> entries = table != null && opacity > 0F ? OutlineCaptureGroup.entriesOf(table, 1F) : List.of();

        if (entries.isEmpty())
        {
            return new Scope(previous, null);
        }

        boolean inWorld = this.worldFrame && !ui && !offscreen && this.targetDepth == 0;

        /* The views of the layers: a form inside an outlined root adds its layers to the views of the root */
        List<OutlineView> views = nested ? previous.views : inWorld ? this.worldViews : new ArrayList<>();

        for (OutlineCaptureGroup.Entry entry : entries)
        {
            entry.view = this.viewAt(views, entry.layer);

            /* A body part that the modifier of its owner reaches is outlined with the entry of the owner (same id, same view): the contour is drawn between different ids, and the base
             * and its part are one silhouette. A part that has a modifier of its own keeps an entry of its own */
            OutlineCaptureGroup.Entry shared = nested && entry.source != null && !entry.source.isEmpty() ? previous.entryOf(entry.source) : null;

            if (shared != null)
            {
                entry.view = shared.view;
                entry.id = shared.id;
            }
        }

        ModelInstance owner = form instanceof ModelForm model ? ModelFormRenderer.getModel(model) : null;

        this.active = new OutlineCaptureGroup(views, owner, offscreen, inWorld, entries, OutlineCaptureGroup.elementOpacities(form, opacity));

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

    /** Captures nested forms in their own target, before its texture returns to the parent view. */
    public void renderTarget(Runnable render)
    {
        OutlineCaptureGroup previous = this.active;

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

    public void captureModel(ModelInstance model, PoseStack stack, Color color, int light, int overlay, ShapeKeys keys)
    {
        this.captureModel(model, stack, color, light, overlay, keys, Map.of(), true);
    }

    public void captureModel(ModelInstance model, PoseStack stack, Color color, int light, int overlay, ShapeKeys keys, Map<String, Link> textures, boolean originalMaterials)
    {
        this.captureModel(model, stack, color, light, overlay, keys, textures, originalMaterials, MaterialDrawSettings.defaults());
    }

    public void captureModel(ModelInstance model, PoseStack stack, Color color, int light, int overlay, ShapeKeys keys, Map<String, Link> textures, boolean originalMaterials, MaterialDrawSettings materials)
    {
        OutlineCaptureGroup group = this.active;

        if (group == null)
        {
            return;
        }

        Runnable full = () ->
        {
            if (model.culling)
            {
                GlState._enableCull();
            }
            else
            {
                GlState._disableCull();
            }
            model.render(stack, BBSShaders::getOutlineMask, color, light, overlay, null, keys, textures, originalMaterials, materials);
        };
        boolean owner = model == group.owner;
        float[] frame = null;

        for (OutlineCaptureGroup.Entry entry : group.entries)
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
                this.capture(group, entry, marked(entry, () -> OutlineCaptureGroup.restricted(model, entry, full)));
            }
            else if (entry.layers)
            {
                /* The model of a form attached to the owner: outlined with the style that covers the form, not by limb */
                this.capture(group, entry, marked(entry, full));
            }
        }
    }

    /**
     * Adds the shells of an outline (Geometry) to the silhouette the contour of the Visual outlines that reach them by render layer is made from, by the same rule as every effect
     * (the layer 0 included: a shell in the layer 0 is in the contour of an outline that includes the layer 0, which is the default).
     */
    public void captureShells(ModelInstance model, PoseStack stack, OutlineGeometryTable shells, Link texture, int light, IntSupplier bodyMask)
    {
        OutlineCaptureGroup group = this.active;

        if (group == null || shells == null || model != group.owner)
        {
            return;
        }

        boolean reached = false;

        for (RenderLayerSet membership : shells.memberships())
        {
            for (OutlineCaptureGroup.Entry entry : group.entries)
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

            for (OutlineCaptureGroup.Entry entry : group.entries)
            {
                if (entry.reach.reaches(membership))
                {
                    this.capture(group, entry, entry.idOf(membership, group), group.elements.shells().getOrDefault(membership, 1F), () -> OutlineCaptureGroup.restricted(model, entry, draw));
                }
            }
        }
    }

    /**
     * Adds the shells of the Outline (Geometry) of a flat form to the silhouette of the Visual outlines that reach their render layers (the layer 0 included, by the same rule as every effect).
     * The entries that cover the form (a flat form has no limbs) are the ones that take them, each group of shells under an id of its own, as {@link #captureShells} does for a model.
     *
     * @param geometry the buffer of the shells of a group (the render layers they belong to), or {@code null} when it draws nothing; it is made when it is captured
     * @param holes    what is left out of them, or {@code null}
     */
    public void captureFlatShells(OutlineGeometryTable shells, Function<RenderLayerSet, Supplier<MeshData>> geometry, Holes holes)
    {
        for (RenderLayerSet membership : shells == null ? List.<RenderLayerSet>of() : shells.memberships())
        {
            Supplier<MeshData> made = geometry.apply(membership);

            if (made == null)
            {
                continue;
            }

            /* The ring is made once for the group, whatever number of outlines reach it */
            MeshData[] cache = {null};
            int[] texture = {0};

            try
            {
                this.captureShellGroup(membership, () -> this.drawShared(DefaultVertexFormat.ENTITY, made, cache, texture, holes));
            }
            finally
            {
                if (cache[0] != null)
                {
                    cache[0].close();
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
        OutlineCaptureGroup group = this.active;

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
        OutlineCaptureGroup group = this.active;

        if (group == null)
        {
            return;
        }

        for (OutlineCaptureGroup.Entry entry : group.entries)
        {
            if (entry.layers && entry.reach.reaches(membership))
            {
                this.capture(group, entry, entry.idOf(membership, group), group.elements.shells().getOrDefault(membership, 1F), draw);
            }
        }
    }

    /** Draws a buffer into the mask of the contour that is being captured (from inside a draw given to {@link #captureShellGroup}). */
    public void drawIntoMask(MeshData buffer)
    {
        this.drawIntoMask(buffer, null);
    }

    /** @param holes what is left out of it, or {@code null} */
    public void drawIntoMask(MeshData buffer, Holes holes)
    {
        this.layers.draw(buffer, builtFormat(), BBSShaders.getOutlineMask(), null, holes);
    }

    /**
     * Runs a draw into the mask that leaves out what the silhouette of the body covers. The mask program is the mod's own, so it does this with a shader pack too, with nothing patched
     * (the redraw of a shell only sets it for a program that is not a pack's, which this is not).
     */
    public void withBodyMask(int silhouette, Runnable draw)
    {
        RenderPipeline mask = BBSShaders.getOutlineMask();

        if (silhouette == 0 || !BBSShaders.hasUniform(mask, "UseMask"))
        {
            draw.run();

            return;
        }

        int previous = ShaderDrawScope.getShaderTexture(3);

        ShaderDrawScope.setShaderTexture(3, silhouette);
        BBSShaders.uniformInt("UseMask", 1);

        try
        {
            draw.run();
        }
        finally
        {
            BBSShaders.uniformInt("UseMask", 0);
            ShaderDrawScope.setShaderTexture(3, previous);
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

    /**
     * @param format the layout of the vertices of the buffer, with what a shader pack adds to it
     * @param cuts  the quads that were cut to make the ones of the buffer, or {@code null}
     * @param holes what is left out of the buffer, whose vertices say where they are on the picture of it, or {@code null}
     */
    public void captureLayer(MeshData buffer, VertexFormat format, CutQuads cuts, Holes holes)
    {
        OutlineCaptureGroup group = this.active;

        if (group == null)
        {
            return;
        }

        RenderLayerSet scope = this.shellScope;

        if (scope != null)
        {
            for (OutlineCaptureGroup.Entry entry : group.entries)
            {
                if (entry.layers && entry.reach.reaches(scope))
                {
                    this.capture(group, entry, entry.idOf(scope, group), group.elements.shells().getOrDefault(scope, 1F), () -> this.layers.draw(buffer, format, BBSShaders.getOutlineMask(), null, holes));
                }
            }

            return;
        }

        for (OutlineCaptureGroup.Entry entry : group.entries)
        {
            /* A mob drawn bone by bone sends the layer to every style that reaches the bones of the group */
            if (entry.reach.reaches(RenderLayerSet.BASE) && (this.routed ? entry.reaches(this.routedLimb) : entry.layers))
            {
                this.capture(group, entry, () -> this.drawLayer(entry, buffer, format, cuts, holes));

                if (!this.routed)
                {
                    break;
                }
            }
        }

        this.layerCubes.next();
    }

    /** Draws a layer of the game into the mask, with the marks of its cubes when the outline goes around them. */
    private void drawLayer(OutlineCaptureGroup.Entry entry, MeshData buffer, VertexFormat format, CutQuads cuts, Holes holes)
    {
        RenderPipeline mask = BBSShaders.getOutlineMask();
        OutlineLayerCubes.Marks marks = entry.cubes.isVisible() ? this.layerCubes.of(entry, buffer, format, cuts) : null;

        if (marks == null)
        {
            this.layers.draw(buffer, format, mask, null, holes);

            return;
        }

        BBSShaders.uniform("OutlineCube", (float) marks.base(), entry.cubes.opacity(), 1F);

        try
        {
            this.layers.draw(buffer, format, mask, marks.quads(), holes);
        }
        finally
        {
            BBSShaders.uniform("OutlineCube", 0F, 0F, 0F);
        }
    }

    /**
     * Runs the draw of a mesh whose layers are the same quads every time, so the cubes that are found in them are kept.
     *
     * @param mesh     what the cubes are kept for as long as it lives, or {@code null} when the quads change: they are looked for in each draw
     * @param mirrored whether the mesh is drawn mirrored, so its faces look into its cubes
     */
    public void withMesh(Object mesh, boolean mirrored, Runnable draw)
    {
        this.layerCubes.during(mesh, mirrored, draw);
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
            for (OutlineCaptureGroup.Entry entry : this.active.entries)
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
    public void captureLayer(Supplier<MeshData> geometry)
    {
        this.captureLayer(geometry, null);
    }

    /** @param holes what is left out of it, or {@code null} */
    public void captureLayer(Supplier<MeshData> geometry, Holes holes)
    {
        /* One buffer made once, and the texture it was made with */
        MeshData[] made = {null};
        int[] texture = {0};

        try
        {
            this.captureBody(() -> this.drawShared(DefaultVertexFormat.ENTITY, geometry, made, texture, holes));
        }
        finally
        {
            if (made[0] != null)
            {
                made[0].close();
            }
        }
    }

    /** @return the layout of a buffer of ours that is built as {@code ENTITY}: a shader pack adds elements to it while the world is drawn, the same ones the pipeline of the mask says */
    private static VertexFormat builtFormat()
    {
        return BBSShaders.getOutlineMask().getVertexFormatBinding(0);
    }

    /** The body of a form, which draws itself with the mask program: every outline that covers the form and reaches the layer 0 takes it (each in its own view). */
    public void captureBody(Runnable draw)
    {
        OutlineCaptureGroup group = this.active;

        for (OutlineCaptureGroup.Entry entry : group == null ? List.<OutlineCaptureGroup.Entry>of() : group.entries)
        {
            if (entry.layers && entry.reach.reaches(RenderLayerSet.BASE))
            {
                this.capture(group, entry, draw);
            }
        }
    }

    /** Draws a buffer that several captures share: it is made the first time (with the texture it binds) and drawn again with that texture. */
    private void drawShared(VertexFormat format, Supplier<MeshData> geometry, MeshData[] made, int[] texture, Holes holes)
    {
        int bound = ShaderDrawScope.getShaderTexture(0);

        try
        {
            if (made[0] == null)
            {
                made[0] = geometry.get();
                texture[0] = ShaderDrawScope.getShaderTexture(0);
            }
            else
            {
                ShaderDrawScope.setShaderTexture(0, texture[0]);
            }

            if (made[0] != null)
            {
                this.layers.draw(made[0], format == DefaultVertexFormat.ENTITY ? builtFormat() : format, BBSShaders.getOutlineMask(), null, holes == null ? null : holes.again());
            }
        }
        finally
        {
            ShaderDrawScope.setShaderTexture(0, bound);
        }
    }

    private void capture(OutlineCaptureGroup group, OutlineCaptureGroup.Entry entry, Runnable draw)
    {
        this.capture(group, entry, entry.id, group.elements.body(), draw);
    }

    /**
     * @param id      the id of the silhouette in the mask: what has another id is outlined apart from it (see {@link OutlineCaptureGroup.Entry#idOf})
     * @param factor  the opacity of the element that is captured: its contour fades with it, and one that is not drawn has none
     */
    private void capture(OutlineCaptureGroup group, OutlineCaptureGroup.Entry entry, int id, float factor, Runnable draw)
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
        private final OutlineCaptureGroup previous;
        /** The views this scope made, in the order of the layers, or {@code null} when it made none. */
        private final List<OutlineView> locals;

        private Scope(OutlineCaptureGroup previous, List<OutlineView> locals)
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
}
