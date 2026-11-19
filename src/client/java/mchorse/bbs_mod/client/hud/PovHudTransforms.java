package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.film.replays.pov.PovHudTracks;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Applies authored component transforms inside the existing offscreen HUD pass. */
public final class PovHudTransforms
{
    public static void component(GuiGraphicsExtractor context, PovHudTracks hud, String component, float tick, Runnable draw)
    {
        KeyframeChannel<Transform> channel = switch (component)
        {
            case "slots" -> hud.slotsLayout;
            case "hearts" -> hud.heartsLayout;
            case "food" -> hud.foodLayout;
            case "experience" -> hud.experienceLayout;
            default -> hud.layout;
        };
        draw(context, channel.interpolate(tick), draw);
    }

    public static void draw(GuiGraphicsExtractor context, Transform transform, Runnable draw)
    {
        context.pose().pushMatrix();
        try
        {
            if (transform != null)
            {
                context.pose().translate(transform.translate.x, transform.translate.y);
                context.pose().rotate(transform.rotate.z);
                context.pose().scale(transform.scale.x, transform.scale.y);
            }
            draw.run();
        }
        finally
        {
            context.pose().popMatrix();
        }
    }

    private PovHudTransforms()
    {}
}
