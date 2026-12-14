package mchorse.bbs_mod.forms.utils;

import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.LightForm;

import net.minecraft.world.level.block.state.BlockState;

/** The light a form makes its holder emit: the one place that model blocks and dynamic lights agree on. */
public final class FormLightLevel
{
    private FormLightLevel()
    {}

    /** From 0 to 15; a light form sets it, a block form that emits light gives the luminance of its block capped by its intensity. */
    public static int of(Form form)
    {
        if (form instanceof LightForm lightForm)
        {
            return lightForm.getEmittedLevel();
        }

        if (form instanceof BlockForm blockForm && blockForm.emitLight.get())
        {
            BlockState state = blockForm.blockState.get();

            if (state != null)
            {
                return Math.max(0, Math.min(15, Math.min(state.getLightEmission(), blockForm.lightIntensity.get())));
            }
        }

        return 0;
    }

    /** Custom dynamic light radius in blocks, or 0F to compute automatically from light level. */
    public static float radiusOf(Form form)
    {
        if (form instanceof LightForm lightForm)
        {
            return lightForm.radius.get();
        }

        return 0F;
    }
}
