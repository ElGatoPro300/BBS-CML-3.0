package mchorse.bbs_mod.modifiers.outline;

import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.utils.colors.Color;

/**
 * A silhouette outline traced around a form or around some of its limbs. It carries what the outline properties of a
 * model form carried (color, thickness, animated rainbow), with the scope and the limbs of the modifier system. The
 * stack composes several of them through {@link OutlineTable}; drawing is the renderer's business.
 */
public class OutlineModifier extends Modifier
{
    /** Color with alpha. Stored value; keyed through the color channels of the modifier panel. */
    public final ValueColor color = new ValueColor("color", Color.white());
    /** Thickness in pixels. Animatable. */
    public final ValueFloat thickness = new ValueFloat("thickness", OutlineStyle.DEFAULT_THICKNESS, 0F, OutlineStyle.MAX_THICKNESS);
    /** Animated rainbow instead of the plain color. Animatable (held between keys). */
    public final ValueBoolean rainbow = new ValueBoolean("rainbow", false);
    public final ValueFloat rainbowSpeed = new ValueFloat("rainbow_speed", OutlineStyle.DEFAULT_SPEED, 0F, OutlineStyle.MAX_SPEED);
    public final ValueFloat rainbowScale = new ValueFloat("rainbow_scale", OutlineStyle.DEFAULT_SCALE, OutlineStyle.MIN_SCALE, OutlineStyle.MAX_SCALE);

    public OutlineModifier()
    {
        this.add(this.color);
        this.add(this.thickness);
        this.add(this.rainbow);
        this.add(this.rainbowSpeed);
        this.add(this.rainbowScale);
    }

    @Override
    public Link getType()
    {
        return OutlineModifierType.ID;
    }

    /**
     * The style at a tick: the keyed values (with the Variables rules in force on the host) for the animatable
     * parameters, the stored value for the rest.
     */
    public OutlineStyle style(ModifierKeyframeContext keyContext, ModifierKeyframeMaps maps, float tick)
    {
        String id = this.instanceId.get();
        ModifierOverrides overrides = maps == null ? null : maps.getEvaluationOverrides();

        return OutlineStyle.of(
            ModifierParamResolver.resolveColor(overrides, id, "color", this.color.get().getARGBColor()),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "thickness", tick, this.thickness.get()),
            ModifierParamResolver.resolveBooleanHost(keyContext, maps, id, "rainbow", tick, this.rainbow.get()),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "rainbow_speed", tick, this.rainbowSpeed.get()),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "rainbow_scale", tick, this.rainbowScale.get())
        );
    }
}
