package mchorse.bbs_mod.forms.renderers.outline;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.outline.OutlineStyle;
import mchorse.bbs_mod.modifiers.outline.OutlineTable;
import mchorse.bbs_mod.modifiers.runtime.ModifierPlaybackFrame;
import mchorse.bbs_mod.modifiers.runtime.OutlinePlayback;

import net.minecraft.client.MinecraftClient;

/** Reads the Outline modifiers of a form for the frame that is being drawn, the way the pose of a form reads its modifiers. */
final class OutlineModifiers
{
    private OutlineModifiers()
    {}

    /**
     * @return the table the Outline modifiers that reach {@code form} make for this frame (the armed playback frame, or
     *         the form defaults when nothing was armed), or {@code null} when none outlines anything
     */
    static OutlineTable tableOf(Form form)
    {
        if (!ModifiersFeatures.isEnabled())
        {
            return null;
        }

        ModifierPlaybackFrame frame = form.modifierPlayback;

        if (!frame.shouldApply(form))
        {
            return null;
        }

        if (frame.isExplicit())
        {
            return OutlinePlayback.collect(form, frame.getContext(), frame.getMaps(), frame.getTick(), frame.getContextModifiers());
        }

        return OutlinePlayback.collect(form, ModifierKeyframeContext.FORM_DEFAULTS, null, clientTick(), null);
    }

    /** @return the style the modifiers give the whole form, or {@code null} */
    static OutlineStyle formStyle(Form form)
    {
        OutlineTable table = tableOf(form);

        return table == null ? null : table.formStyle();
    }

    private static float clientTick()
    {
        MinecraftClient client = MinecraftClient.getInstance();

        if (client.player != null)
        {
            return client.player.age + client.getRenderTickCounter().getTickDelta(false);
        }

        return 0F;
    }
}
