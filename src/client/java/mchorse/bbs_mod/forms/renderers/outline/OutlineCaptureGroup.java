package mchorse.bbs_mod.forms.renderers.outline;

import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.RenderClock;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.render.vao.BOBJModelVAO;
import mchorse.bbs_mod.effects.color.render.ColorElementPlans;
import mchorse.bbs_mod.effects.color.render.ColorModifierPlans;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.model.ModelPoseSnapshot;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGeometryModifiers;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.outline.OutlinePart;
import mchorse.bbs_mod.modifiers.outline.OutlineScreenGradient;
import mchorse.bbs_mod.modifiers.outline.OutlineStyle;
import mchorse.bbs_mod.modifiers.outline.OutlineTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.modifiers.outlinepercube.CubeBoxes;
import mchorse.bbs_mod.modifiers.outlinepercube.OutlineCubeLines;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerReach;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Active outline capture group, its style entries, per-element opacity resolution,
 * and limb-restricted model draw helper for {@link ModelOutlineRenderer}.
 */
final class OutlineCaptureGroup
{
    /** The mask view of each layer, shared with the forms nested in this one. */
    final List<OutlineView> views;
    final ModelInstance owner;
    final boolean offscreen;
    final List<Entry> entries;
    final float depthSampleRadius;
    /** The opacity of the body and of each group of shells of the form that owns the group. */
    final ElementOpacities elements;

    static List<Entry> entriesOf(OutlineTable table, float opacity)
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

    /**
     * The opacity each element of the form is drawn with: the one the form has (the context, the color of the form) after the Color Alpha modifiers that reach the element by render
     * layer. The contour of an outline follows the opacity of the elements it reaches, as everything else does, and a hidden element has none.
     */
    static ElementOpacities elementOpacities(Form form, float contextOpacity)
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

    /** Draws the mask of the model restricted to the limbs the entry reaches: the groups of a cubic model, the bones of a BOBJ one. */
    static void restricted(ModelInstance model, Entry entry, Runnable full)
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

    OutlineCaptureGroup(List<OutlineView> views, ModelInstance owner, boolean offscreen, boolean inWorld, List<Entry> entries, ElementOpacities elements)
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

            if (entry.cubes.isVisible())
            {
                entry.view.useCubes();
            }

            if (!Float.isNaN(entry.seconds))
            {
                entry.view.useRainbowTime(entry.seconds, entry.deterministic);
            }
        }
    }

    /** @return the entry that a modifier made for the form of this group, or {@code null} */
    Entry entryOf(String source)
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

    /**
     * @param plan    the effects of the color modifiers of the form, to ask the opacity of any set of render layers
     * @param opacity the opacity of the form before those effects
     */
    record ElementOpacities(float body, Map<RenderLayerSet, Float> shells, ColorPassPlan plan, float opacity)
    {
        /** @return the opacity of the element that is in the render layers of a contour: the body for the layer 0 alone, else what the Color Alpha modifiers that reach those layers leave */
        float of(RenderLayerSet output)
        {
            return output.equals(RenderLayerSet.BASE) ? this.body : this.plan.forElement(output).alphaOfForm(this.opacity);
        }
    }

    /** One style of an outline and what it draws: only some limbs, or everything except some limbs (and the vanilla layers). */
    static final class Entry
    {
        /** The speed a style with a custom gradient sends: below the -1 of a plain color, so the composition tells them apart. */
        private static final float GRADIENT_SPEED = -2F;

        final Color color;
        final float thickness;
        final float speed;
        final float scale;
        /** The lines between the cubes of the form. */
        final OutlineCubeLines cubes;
        /** The marks of the cubes of what the game draws for the form (a mob, a block, an item, an armor). */
        final CubeBoxes boxes = new CubeBoxes();
        /** The custom gradient of the style ({@link OutlineScreenGradient#NONE} when it has none). */
        final OutlineScreenGradient gradient;
        /** The clock of the rainbow in seconds (the tick of the modifier over 20), or NaN without a rainbow. */
        final float seconds;
        final boolean deterministic;
        final Set<String> only;
        final Set<String> except;
        final boolean layers;
        /** The layer of the outline it belongs to: the pass whose mask view it is captured in. */
        final int layer;
        /** The modifier that made the entry when it covers the whole form, or {@code null}: the entry of a body part that the same modifier reaches shares the id of the owner's. */
        final String source;
        /** The render layers the modifier is included in and excludes: the elements in its silhouette. */
        final RenderLayerReach reach;
        /** The render layers its contour belongs to: the contour has the opacity of the element that is in them (the body for the layer 0 alone). */
        final RenderLayerSet output;
        /** The id of the silhouette of each group of shells that is not in the same render layers as the body, made when it is first captured. */
        private final Map<RenderLayerSet, Integer> shellIds = new HashMap<>();

        OutlineView view;
        int id;

        Entry(int layer, OutlineStyle style, Set<String> only, Set<String> except, boolean layers, RenderLayerReach reach, RenderLayerSet output, String source)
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
            this.cubes = style.cubes();
            this.deterministic = style.deterministic();
            /* The clock of the frame, or the wall clock the way the glint reads it */
            this.seconds = !style.rainbow() ? Float.NaN : style.deterministic() ? style.tick() / 20F : RenderClock.measuringTimeMs() / 1000F;
            this.only = only;
            this.except = except;
            this.layers = layers;
        }

        /** @param limb a limb target id, or {@code null} for the part of the form no limb names */
        boolean reaches(String limb)
        {
            if (this.only != null)
            {
                return limb != null && this.only.contains(limb);
            }

            return this.except == null || limb == null || !this.except.contains(limb);
        }

        /**
         * @return the id the elements of a render layer set have in the mask: the one of the body for the layer 0 alone, so what belongs to the same layers is one silhouette
         *         (one contour around all of it), and another id for each other set, so it has a contour of its own, apart from the body's
         */
        int idOf(RenderLayerSet membership, OutlineCaptureGroup group)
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

        void uniforms(ShaderProgram shader, float depthSampleRadius, float opacity, int id)
        {
            shader.getUniform("OutlineColor").set(this.color.r, this.color.g, this.color.b, this.color.a * opacity);
            shader.getUniform("OutlineStyle").set((float) id, this.thickness, this.speed, this.scale);
            shader.getUniform("OutlineCube").set(0F, 0F, 0F);
            shader.getUniform("DepthSampleRadius").set(depthSampleRadius);

            /* A contour with an opacity of its own is made from the whole silhouette: the alpha of what is captured (an invisible body) does not cut it */
            GlUniform solid = shader.getUniform("SolidAlpha");

            if (solid != null)
            {
                solid.set(this.output.equals(RenderLayerSet.BASE) ? 0F : 1F);
            }
        }
    }
}
