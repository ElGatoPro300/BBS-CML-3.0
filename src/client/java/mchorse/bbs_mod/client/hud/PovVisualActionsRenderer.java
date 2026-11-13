package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.replays.pov.actions.PovChatClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovToastClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovVisualClip;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.utils.clips.Clip;

import net.minecraft.client.util.math.MatrixStack;

public final class PovVisualActionsRenderer
{
    public static void render(MatrixStack matrices, Batcher2D batcher, PovPlaybackFrame frame)
    {
        if (frame.clip() != null && !frame.clip().actions.get())
        {
            return;
        }
        for (Clip candidate : frame.replay().pov.actions.getClips((int) Math.floor(frame.tick())))
        {
            if (!(candidate instanceof PovVisualClip clip))
            {
                continue;
            }
            float alpha = clip.opacity(frame.tick());
            if (alpha <= 0F)
            {
                continue;
            }
            float local = clip.sourceTick(frame.tick());
            clip.layout.evaluate(local, alpha);
            if (clip instanceof PovChatClip chat)
            {
                HudSurfaceRenderer.render(matrices, batcher, Link.bbs("pov_chat_surface"), clip.layout,
                    context -> PovChatRenderer.draw(context, chat, local));
            }
            else if (clip instanceof PovToastClip toast)
            {
                HudSurfaceRenderer.render(matrices, batcher, Link.bbs("pov_toast_surface"), clip.layout,
                    context -> PovToastRenderer.draw(context, toast, local));
            }
        }
    }

    private PovVisualActionsRenderer()
    {}
}
