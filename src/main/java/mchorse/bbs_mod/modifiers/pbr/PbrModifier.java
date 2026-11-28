package mchorse.bbs_mod.modifiers.pbr;

import mchorse.bbs_mod.modifiers.effects.IPbrModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.PbrTarget;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierScopeWeights;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.runtime.LimbReach;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/**
 * Procedural LabPBR material modifier: drives smoothness, metallic, SSS, emission and
 * albedo-derived relief normals without requiring external {@code _s}/{@code _n} texture files.
 */
public class PbrModifier extends Modifier implements IPbrModifier
{
    public final ValueFloat smoothness = new ValueFloat("smoothness", 0F, 0F, 1F);
    public final ValueFloat metallic = new ValueFloat("metallic", 0F, 0F, 1F);
    public final ValueFloat sss = new ValueFloat("sss", 0F, 0F, 1F);
    public final ValueFloat emission = new ValueFloat("emission", 0F, 0F, 1F);
    public final ValueFloat relief = new ValueFloat("relief", 0F, 0F, 1F);
    /** Not keyed. Target shader-pack PBR format ({@link PbrFormat}). */
    public final ValueString format = new ValueString("format", PbrFormat.LAB_PBR.id);
    /** Not keyed. Empty = all materials of the model; non-empty = only that material name. */
    public final ValueString material = new ValueString("material", "");

    public PbrModifier()
    {
        this.add(this.smoothness);
        this.add(this.metallic);
        this.add(this.sss);
        this.add(this.emission);
        this.add(this.relief);
        this.add(this.format);
        this.add(this.material);
    }

    @Override
    public Link getType()
    {
        return PbrModifierType.ID;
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

    @Override
    public void contributePbr(PbrTarget target, ModifierEnv env)
    {
        boolean enabled = !this.isMuted() && ModifierParamResolver.resolveBooleanHost(
            env.keyContext(), env.maps(), this.instanceId.get(), "enabled", env.tick(), this.enabled.get()
        );

        if (!enabled)
        {
            return;
        }

        PbrValues resolved = this.values(env.keyContext(), env.maps(), env.tick());

        if (resolved.isNeutral())
        {
            return;
        }

        if (env.maps() == null || env.keyContext() == ModifierKeyframeContext.FORM_DEFAULTS)
        {
            this.contribute(target, resolved, LimbReach.of(this, env, target.prefix()));

            return;
        }

        float epsilon = ModifierScopeWeights.applyEpsilon();
        float formWeight = ModifierScopeWeights.resolveForm(env.keyContext(), env.maps(), this.instanceId.get(), env.tick(), this.targetFilter);
        float limbWeight = ModifierScopeWeights.resolveLimb(env.keyContext(), env.maps(), this.instanceId.get(), env.tick(), this.targetFilter);

        if (formWeight > epsilon)
        {
            this.contribute(target, resolved.weighted(formWeight), LimbReach.of(this, env, target.prefix(), ModifierScope.FORM));
        }

        if (limbWeight > epsilon)
        {
            this.contribute(target, resolved.weighted(limbWeight), LimbReach.of(this, env, target.prefix(), ModifierScope.LIMB));
        }
    }

    private void contribute(PbrTarget target, PbrValues values, LimbReach reach)
    {
        if (!reach.isNone())
        {
            target.table().contribute(values, reach.limbs(), reach.whole(), this.material.get());
        }
    }
}
