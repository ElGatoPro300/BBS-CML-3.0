package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.runtime.ColorPlayback;
import mchorse.bbs_mod.modifiers.runtime.ModifierPlaybackFrame;

import net.minecraft.client.MinecraftClient;

/** Reads the colour modifiers of a form for the frame that is being drawn, the way the pose of a form reads its modifiers. */
public final class ColorModifierPlans
{
    private ColorModifierPlans()
    {}

    /**
     * @return the plan the colour modifiers that reach {@code form} make for this frame (the armed playback frame, or the
     *         form defaults when nothing was armed); {@link ColorPassPlan#EMPTY} when none colours anything
     */
    public static ColorPassPlan planOf(Form form)
    {
        if (!ModifiersFeatures.isEnabled())
        {
            return ColorPassPlan.EMPTY;
        }

        ModifierPlaybackFrame frame = form.modifierPlayback;

        if (!frame.shouldApply(form))
        {
            return ColorPassPlan.EMPTY;
        }

        if (frame.isExplicit())
        {
            return ColorPlayback.collect(form, frame.getContext(), frame.getMaps(), frame.getTick(), frame.getContextModifiers(), BBSShaders.getColorLimits());
        }

        return ColorPlayback.collect(form, ModifierKeyframeContext.FORM_DEFAULTS, null, clientTick(), null, BBSShaders.getColorLimits());
    }

    public static float clientTick()
    {
        MinecraftClient client = MinecraftClient.getInstance();

        if (client.player != null)
        {
            return client.player.age + client.getRenderTickCounter().getTickDelta(false);
        }

        return 0F;
    }
}
