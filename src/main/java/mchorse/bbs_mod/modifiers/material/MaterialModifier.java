package mchorse.bbs_mod.modifiers.material;

import mchorse.bbs_mod.modifiers.effects.IMaterialModifier;
import mchorse.bbs_mod.modifiers.effects.MaterialTarget;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.pbr.PbrFormat;
import mchorse.bbs_mod.modifiers.pbr.PbrValues;
import mchorse.bbs_mod.modifiers.runtime.LimbReach;
import mchorse.bbs_mod.modifiers.runtime.ModifierScopeSplit;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/**
 * Material modifier: procedural LabPBR channels (smoothness, metallic, SSS, emission and
 * albedo-derived relief normals, without external {@code _s}/{@code _n} texture files) and the face culling of the materials it reaches.
 */
public class MaterialModifier extends Modifier implements IMaterialModifier
{
    public final ValueFloat smoothness = new ValueFloat("smoothness", 0F, 0F, 1F);
    public final ValueFloat metallic = new ValueFloat("metallic", 0F, 0F, 1F);
    public final ValueFloat sss = new ValueFloat("sss", 0F, 0F, 1F);
    public final ValueFloat emission = new ValueFloat("emission", 0F, 0F, 1F);
    public final ValueFloat relief = new ValueFloat("relief", 0F, 0F, 1F);
    /** The index of a {@link MaterialCulling}: the faces the material draws. It is keyed as a step (no blending). */
    public final ValueFloat culling = new ValueFloat("culling", 0F, 0F, 2F);
    /** Not keyed. Target shader-pack PBR format ({@link PbrFormat}). */
    public final ValueString format = new ValueString("format", PbrFormat.LAB_PBR.id);
    /** Not keyed. Empty = all materials of the model; non-empty = only that material name. */
    public final ValueString material = new ValueString("material", "");

    public MaterialModifier()
    {
        this.add(this.smoothness);
        this.add(this.metallic);
        this.add(this.sss);
        this.add(this.emission);
        this.add(this.relief);
        this.add(this.culling);
        this.add(this.format);
        this.add(this.material);
    }

    @Override
    public Link getType()
    {
        return MaterialModifierType.ID;
    }

    public PbrValues values(ModifierEnv env)
    {
        float strength = this.strengthAt(env);

        if (strength <= 0F)
        {
            return PbrValues.EMPTY;
        }

        return PbrValues.of(
            this.keyedFloat(env, "smoothness", this.smoothness.get()),
            this.keyedFloat(env, "metallic", this.metallic.get()),
            this.keyedFloat(env, "sss", this.sss.get()),
            this.keyedFloat(env, "emission", this.emission.get()),
            this.keyedFloat(env, "relief", this.relief.get()),
            PbrFormat.fromId(this.format.get())
        ).weighted(strength);
    }

    /** @return the face culling at the tick: the keyed or stored index, or "model" when the envelope of the modifier is off */
    public MaterialCulling culling(ModifierEnv env)
    {
        String id = this.instanceId.get();
        float strength = this.strengthAt(env);

        if (strength <= 0F)
        {
            return MaterialCulling.MODEL;
        }

        return MaterialCulling.fromIndex(ModifierParamResolver.resolveEnum(
            env.keyContext(), env.maps(), env.overrides(), id, "culling", env.tick(), Math.round(this.culling.get()), MaterialCulling.OPTIONS.size()
        ));
    }

    @Override
    public void contributeMaterial(MaterialTarget target, ModifierEnv env)
    {
        PbrValues resolved = this.values(env);
        MaterialCulling culling = this.culling(env);

        /* A culling alone is a contribution: the PBR channels being neutral does not leave the modifier with nothing to do */
        if (resolved.isNeutral() && culling == MaterialCulling.MODEL)
        {
            return;
        }

        /* The culling is a step, not a value to scale: the weight of the scope only decides whether it reaches */
        ModifierScopeSplit.forEach(this, env, target.prefix(), (reach, weight) ->
            this.contribute(target, Float.isNaN(weight) ? resolved : resolved.weighted(weight), culling, reach));
    }

    private void contribute(MaterialTarget target, PbrValues values, MaterialCulling culling, LimbReach reach)
    {
        if (!reach.isNone())
        {
            target.table().contribute(values, culling, reach.limbs(), reach.whole(), this.material.get());
        }
    }
}
