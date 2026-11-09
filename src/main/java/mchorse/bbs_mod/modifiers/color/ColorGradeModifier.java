package mchorse.bbs_mod.modifiers.color;

import mchorse.bbs_mod.modifiers.effects.ColorTarget;
import mchorse.bbs_mod.modifiers.effects.IColorModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.runtime.LimbReach;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/** Brightness, contrast, hue (degrees, whole turns kept) and saturation of the texture, before lighting. Data only. */
public class ColorGradeModifier extends ColorModifier implements IColorModifier
{
    private static final java.util.Set<String> DIAG_SEEN = new java.util.HashSet<>();

    public final ValueFloat brightness = new ValueFloat("brightness", 0F);
    public final ValueFloat contrast = new ValueFloat("contrast", 1F);
    public final ValueFloat hue = new ValueFloat("hue", 0F, -3600F, 3600F);
    public final ValueFloat saturation = new ValueFloat("saturation", 1F);

    public ColorGradeModifier()
    {
        this.add(this.brightness);
        this.add(this.contrast);
        this.add(this.hue);
        this.add(this.saturation);
    }

    @Override
    public void contributeColor(ColorTarget target, ModifierEnv env)
    {
        LimbReach reach = this.reach(target, env);

        if (reach.isNone())
        {
            return;
        }

        float resolvedBrightness = this.value(env, "brightness", this.brightness.get());
        float resolvedContrast = this.value(env, "contrast", this.contrast.get());
        float resolvedHue = this.value(env, "hue", this.hue.get());
        float resolvedSaturation = this.value(env, "saturation", this.saturation.get());

        /* TEMP-DIAG grade-values: the stored values of the modifier and the ones the evaluation gave (remove when fixed) */
        String diag = this.brightness.get() + "," + this.contrast.get() + "," + this.hue.get() + "," + this.saturation.get() + " -> " + resolvedBrightness + "," + resolvedContrast + "," + resolvedHue + "," + resolvedSaturation;

        if (DIAG_SEEN.size() < 30 && DIAG_SEEN.add(diag))
        {
            org.slf4j.LoggerFactory.getLogger("BBS/DiagGrade").info("grade stored -> resolved: {}", diag);
        }

        target.table().addGrade(this.instanceId.get(), resolvedBrightness, resolvedContrast, resolvedHue, resolvedSaturation, limbsOf(reach));
    }

    @Override
    public Link getType()
    {
        return ColorGradeModifierType.ID;
    }
}
