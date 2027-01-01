package mchorse.bbs_mod.modifiers.color;

import mchorse.bbs_mod.modifiers.effects.ColorTarget;
import mchorse.bbs_mod.modifiers.effects.IColorModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/** Glow: a fullbright redraw with a halo; a negative intensity darkens. Data only. */
public class ColorGlowModifier extends ColorModifier implements IColorModifier
{
    public final ValueFloat colorR = new ValueFloat("color_r", 1F, 0F, 1F);
    public final ValueFloat colorG = new ValueFloat("color_g", 1F, 0F, 1F);
    public final ValueFloat colorB = new ValueFloat("color_b", 1F, 0F, 1F);
    public final ValueFloat intensity = new ValueFloat("intensity", 0F, -1F, Float.MAX_VALUE);
    public final ValueFloat radius = new ValueFloat("radius", 0F, 0F, 128F);
    /**
     * How much of the color is drawn flat: 0 multiplies the colors of the form (the glow of a white color is the form as it is), 1 draws the color
     * itself, whatever the form is. Stored, not keyed.
     */
    public final ValueFloat colorMix = new ValueFloat("color_mix", 0F, 0F, 1F);
    /** Whether the halo is all that is drawn of the form. Stored, not keyed. */
    public final ValueBoolean haloOnly = new ValueBoolean("halo_only", false);

    public ColorGlowModifier()
    {
        this.add(this.colorR);
        this.add(this.colorG);
        this.add(this.colorB);
        this.add(this.intensity);
        this.add(this.radius);
        this.add(this.colorMix);
        this.add(this.haloOnly);
    }

    @Override
    public void contributeColor(ColorTarget target, ModifierEnv env)
    {
        float red = this.keyedFloat(env, "color_r", this.colorR.get());
        float green = this.keyedFloat(env, "color_g", this.colorG.get());
        float blue = this.keyedFloat(env, "color_b", this.colorB.get());
        float intensity = this.keyedFloat(env, "intensity", this.intensity.get());
        float radius = this.keyedFloat(env, "radius", this.radius.get());

        /* A glow that is only its halo keeps the form hidden down to 0, or the form would appear at once when the halo ends */
        this.eachPart(target, env, (reach, strength) ->
            target.table().addGlow(this.instanceId.get(), red, green, blue, intensity * strength, radius, this.colorMix.get(), this.haloOnly.get(), limbsOf(reach), this.renderLayers.reach()));
    }

    @Override
    public Link getType()
    {
        return ColorGlowModifierType.ID;
    }
}
