package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.film.replays.pov.PovHudTracks;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.gui.DrawContext;

/** Applies authored component transforms inside the existing offscreen HUD pass. */
public final class PovHudTransforms
{
    public static void component(DrawContext context, PovHudTracks hud, String component, float tick, Runnable draw)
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

    public static void draw(DrawContext context, Transform transform, Runnable draw)
    {
        context.getMatrices().push();
        try
        {
            if (transform != null)
            {
                MatrixStackUtils.applyTransform(context.getMatrices(), transform);
            }
            draw.run();
        }
        finally
        {
            /* Flush while the transform is still active; item and text consumers may be deferred. */
            try
            {
                context.draw();
            }
            finally
            {
                context.getMatrices().pop();
            }
        }
    }

    private PovHudTransforms()
    {}
}
