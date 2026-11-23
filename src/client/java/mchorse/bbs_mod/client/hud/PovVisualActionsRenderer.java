package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.replays.pov.actions.PovChatClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovGuiClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovMenuClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovToastClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovVisualClip;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;

import net.minecraft.client.util.math.MatrixStack;

public final class PovVisualActionsRenderer
{
    public static boolean hasScreen(PovPlaybackFrame frame)
    {
        return (frame.clip() == null || frame.clip().actions.get())
            && frame.replay().pov.actions.getClips((int) Math.floor(frame.tick())).stream()
                .anyMatch(clip -> (clip instanceof PovMenuClip || clip instanceof PovGuiClip) && clip.enabled.get());
    }

    public static void render(MatrixStack matrices, Batcher2D batcher, PovPlaybackFrame frame, ClipContext playback)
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
                PovToastRenderer.Card card = PovToastRenderer.measure(toast, local);
                clip.layout.overlay.width *= card.width() / (float) clip.layout.nativeWidth;
                clip.layout.overlay.height *= card.height() / (float) clip.layout.nativeHeight;
                HudSurfaceRenderer.render(matrices, batcher, Link.bbs("pov_toast_surface"), clip.layout,
                    card.width(), card.height(), context -> PovToastRenderer.draw(context, toast, local, card));
            }
            else if (clip instanceof PovMenuClip menu)
            {
                HudSurfaceRenderer.render(matrices, batcher, Link.bbs("pov_menu_surface"), clip.layout,
                    menu.canvasWidth.get(), menu.canvasHeight.get(), context -> PovMenuRenderer.draw(context, menu, local, frame.replay().pov.hud, frame.tick()));
            }
            else if (clip instanceof PovGuiClip gui)
            {
                PovGuiRenderer renderer = playback.runtimeData.get("pov_gui_renderer", PovGuiRenderer::new);
                HudSurfaceRenderer.render(matrices, batcher, Link.bbs("pov_gui_surface"), clip.layout,
                    gui.canvasWidth.get(), gui.canvasHeight.get(), draw -> renderer.draw(draw, gui, local, frame.entity().getForm(), frame.tick(), frame.replay().pov.hud, frame.tick()));
            }
        }
    }

    private PovVisualActionsRenderer()
    {}
}
