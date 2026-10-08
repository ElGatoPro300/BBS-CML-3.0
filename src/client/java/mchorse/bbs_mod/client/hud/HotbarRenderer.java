package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.camera.clips.hud.HotbarClip;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.utils.clips.ClipContext;

import net.minecraft.client.util.math.MatrixStack;

import java.util.List;

/** Composes a vanilla HUD surface through the existing image overlay pipeline. */
public final class HotbarRenderer
{
    private HotbarRenderer()
    {}

    public static void render(MatrixStack stack, Batcher2D batcher, List<HotbarClip.Frame> frames, Film film)
    {
        for (HotbarClip.Frame frame : frames)
        {
            renderFrame(stack, batcher, frame, film);
        }
    }

    public static Film resolveFilm(ClipContext context)
    {
        return context.clips != null && context.clips.getParent() instanceof Film film ? film : null;
    }

    public static void renderFrame(MatrixStack stack, Batcher2D batcher, HotbarClip.Frame frame, Film film)
    {
        HudSurfaceRenderer.render(stack, batcher, Link.bbs("hotbar_surface"), frame.clip().layout, context ->
        {
            HotbarAnimationSampler animation = new HotbarAnimationSampler(frame, film);
            new HotbarPainter(context, animation.state(), frame.filmTick(), animation.motion()).draw();
        });
    }
}
