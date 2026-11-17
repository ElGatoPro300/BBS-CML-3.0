package mchorse.bbs_mod.modifiers.outline;

import mchorse.bbs_mod.modifiers.effects.IOutlineModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.OutlineTarget;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.runtime.LimbReach;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/**
 * A silhouette outline traced around a form or around some of its limbs. It carries what the outline properties of a
 * model form carried (color, thickness, animated rainbow), with the scope and the limbs of the modifier system. The
 * stack composes several of them through {@link OutlineTable}; drawing is the renderer's business.
 *
 * <p>The color is four float channels (0 to 1) because the modifier system keys floats: each one is animatable and the
 * panel edits them through one color picker.</p>
 */
public class OutlineModifier extends Modifier implements IOutlineModifier
{
    public final ValueFloat colorR = new ValueFloat("color_r", 1F, 0F, 1F);
    public final ValueFloat colorG = new ValueFloat("color_g", 1F, 0F, 1F);
    public final ValueFloat colorB = new ValueFloat("color_b", 1F, 0F, 1F);
    public final ValueFloat colorA = new ValueFloat("color_a", 1F, 0F, 1F);
    /** Thickness in pixels. Animatable. */
    public final ValueFloat thickness = new ValueFloat("thickness", OutlineStyle.DEFAULT_THICKNESS, 0F, OutlineStyle.MAX_THICKNESS);
    /** Animated rainbow instead of the plain color. Animatable (held between keys). */
    public final ValueBoolean rainbow = new ValueBoolean("rainbow", false);
    public final ValueFloat rainbowSpeed = new ValueFloat("rainbow_speed", OutlineStyle.DEFAULT_SPEED, 0F, OutlineStyle.MAX_SPEED);
    public final ValueFloat rainbowScale = new ValueFloat("rainbow_scale", OutlineStyle.DEFAULT_SCALE, OutlineStyle.MIN_SCALE, OutlineStyle.MAX_SCALE);
    /** Whether the rainbow runs on the clock of the frame (the tick of the modifier) instead of the wall clock. Animatable (held between keys). */
    public final ValueBoolean deterministic = new ValueBoolean("deterministic", true);

    public OutlineModifier()
    {
        this.add(this.colorR);
        this.add(this.colorG);
        this.add(this.colorB);
        this.add(this.colorA);
        this.add(this.thickness);
        this.add(this.rainbow);
        this.add(this.rainbowSpeed);
        this.add(this.rainbowScale);
        this.add(this.deterministic);
    }

    @Override
    public Link getType()
    {
        return OutlineModifierType.ID;
    }

    /** The stored color, packed ARGB. */
    public int getColor()
    {
        return pack(this.colorR.get(), this.colorG.get(), this.colorB.get(), this.colorA.get());
    }

    public void setColor(int argb)
    {
        this.colorA.set((argb >>> 24 & 255) / 255F);
        this.colorR.set((argb >> 16 & 255) / 255F);
        this.colorG.set((argb >> 8 & 255) / 255F);
        this.colorB.set((argb & 255) / 255F);
    }

    private static int pack(float r, float g, float b, float a)
    {
        return channel(a) << 24 | channel(r) << 16 | channel(g) << 8 | channel(b);
    }

    private static int channel(float value)
    {
        return Math.round(Math.max(0F, Math.min(1F, value)) * 255F);
    }

    /**
     * The style at a tick: the keyed values (with the Variables rules in force on the host) for the animatable
     * parameters, the stored value for the rest. A rule may still override the packed color as a whole.
     */
    public OutlineStyle style(ModifierKeyframeContext keyContext, ModifierKeyframeMaps maps, float tick)
    {
        String id = this.instanceId.get();
        ModifierOverrides overrides = maps == null ? null : maps.getEvaluationOverrides();
        int keyed = pack(
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "color_r", tick, this.colorR.get()),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "color_g", tick, this.colorG.get()),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "color_b", tick, this.colorB.get()),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "color_a", tick, this.colorA.get())
        );

        return OutlineStyle.of(
            ModifierParamResolver.resolveColor(overrides, id, "color", keyed),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "thickness", tick, this.thickness.get()),
            ModifierParamResolver.resolveBooleanHost(keyContext, maps, id, "rainbow", tick, this.rainbow.get()),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "rainbow_speed", tick, this.rainbowSpeed.get()),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "rainbow_scale", tick, this.rainbowScale.get()),
            tick,
            ModifierParamResolver.resolveBooleanHost(keyContext, maps, id, "deterministic", tick, this.deterministic.get())
        );
    }

    @Override
    public void contributeOutline(OutlineTarget target, ModifierEnv env)
    {
        boolean enabled = !this.isMuted() && ModifierParamResolver.resolveBooleanHost(
            env.keyContext(), env.maps(), this.instanceId.get(), "enabled", env.tick(), this.enabled.get()
        );

        if (!enabled)
        {
            return;
        }

        LimbReach reach = LimbReach.of(this, env, target.prefix());

        if (reach.isNone())
        {
            return;
        }

        target.table().contribute(this.style(env.keyContext(), env.maps(), env.tick()), reach.limbs(), reach.whole(), this.renderLayers.reach(), this.renderLayers.output.get(), this.instanceId.get());
    }
}
