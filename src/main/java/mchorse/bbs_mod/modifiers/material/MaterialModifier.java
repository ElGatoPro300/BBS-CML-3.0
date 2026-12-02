package mchorse.bbs_mod.modifiers.material;

import mchorse.bbs_mod.modifiers.effects.IMaterialModifier;
import mchorse.bbs_mod.modifiers.effects.MaterialTarget;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierScopeWeights;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.pbr.PbrFormat;
import mchorse.bbs_mod.modifiers.pbr.PbrValues;
import mchorse.bbs_mod.modifiers.runtime.LimbReach;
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

    public PbrValues values(ModifierKeyframeContext keyContext, ModifierKeyframeMaps maps, float tick)
    {
        String id = this.instanceId.get();
        float envWeight = ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "envelope", tick, this.envelope.get());

        if (envWeight <= 0F)
        {
            return PbrValues.EMPTY;
        }

        return PbrValues.of(
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "smoothness", tick, this.smoothness.get()),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "metallic", tick, this.metallic.get()),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "sss", tick, this.sss.get()),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "emission", tick, this.emission.get()),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "relief", tick, this.relief.get()),
            PbrFormat.fromId(this.format.get())
        ).weighted(envWeight);
    }

    /** @return the face culling at the tick: the keyed or stored index, or "model" when the envelope of the modifier is off */
    public MaterialCulling culling(ModifierKeyframeContext keyContext, ModifierKeyframeMaps maps, float tick)
    {
        String id = this.instanceId.get();
        float envWeight = ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "envelope", tick, this.envelope.get());

        if (envWeight <= 0F)
        {
            return MaterialCulling.MODEL;
        }

        return MaterialCulling.fromIndex(ModifierParamResolver.resolveEnum(
            keyContext, maps, maps == null ? null : maps.getEvaluationOverrides(), id, "culling", tick, Math.round(this.culling.get()), MaterialCulling.OPTIONS.size()
        ));
    }

    @Override
    public void contributeMaterial(MaterialTarget target, ModifierEnv env)
    {
        boolean enabled = !this.isMuted() && ModifierParamResolver.resolveBooleanHost(
            env.keyContext(), env.maps(), this.instanceId.get(), "enabled", env.tick(), this.enabled.get()
        );

        if (!enabled)
        {
            return;
        }

        PbrValues resolved = this.values(env.keyContext(), env.maps(), env.tick());
        MaterialCulling culling = this.culling(env.keyContext(), env.maps(), env.tick());

        /* A culling alone is a contribution: the PBR channels being neutral does not leave the modifier with nothing to do */
        if (resolved.isNeutral() && culling == MaterialCulling.MODEL)
        {
            return;
        }

        if (env.maps() == null || env.keyContext() == ModifierKeyframeContext.FORM_DEFAULTS)
        {
            this.contribute(target, resolved, culling, LimbReach.of(this, env, target.prefix()));

            return;
        }

        float epsilon = ModifierScopeWeights.applyEpsilon();
        float formWeight = ModifierScopeWeights.resolveForm(env.keyContext(), env.maps(), this.instanceId.get(), env.tick(), this.targetFilter);
        float limbWeight = ModifierScopeWeights.resolveLimb(env.keyContext(), env.maps(), this.instanceId.get(), env.tick(), this.targetFilter);

        if (formWeight > epsilon)
        {
            /* The culling is a step, not a value to scale: the weight of the scope only decides whether it reaches */
            this.contribute(target, resolved.weighted(formWeight), culling, LimbReach.of(this, env, target.prefix(), ModifierScope.FORM));
        }

        if (limbWeight > epsilon)
        {
            this.contribute(target, resolved.weighted(limbWeight), culling, LimbReach.of(this, env, target.prefix(), ModifierScope.LIMB));
        }
    }

    private void contribute(MaterialTarget target, PbrValues values, MaterialCulling culling, LimbReach reach)
    {
        if (!reach.isNone())
        {
            target.table().contribute(values, culling, reach.limbs(), reach.whole(), this.material.get());
        }
    }
}
