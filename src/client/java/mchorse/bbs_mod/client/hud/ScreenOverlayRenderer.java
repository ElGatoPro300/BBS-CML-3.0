package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.camera.clips.hud.BossBarClip;
import mchorse.bbs_mod.camera.clips.hud.HotbarClip;
import mchorse.bbs_mod.camera.clips.misc.ImageClip;
import mchorse.bbs_mod.camera.clips.misc.ImageOverlay;
import mchorse.bbs_mod.camera.clips.misc.Subtitle;
import mchorse.bbs_mod.camera.clips.misc.SubtitleClip;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.ui.film.UIImageRenderer;
import mchorse.bbs_mod.ui.film.UISubtitleRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.utils.clips.ClipContext;

import net.minecraft.client.util.math.MatrixStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Keeps HUD and image overlays in the same timeline layer order. */
public final class ScreenOverlayRenderer
{
    private record Layer(int order, ImageOverlay image, HotbarClip.Frame hud, BossBarClip.Frame boss, Subtitle subtitle)
    {}

    private ScreenOverlayRenderer()
    {}

    public static void render(MatrixStack stack, Batcher2D batcher, ClipContext context, Film film)
    {
        PovPlaybackFrame pov = PovPlaybackFrame.fromContext(context, film);

        if (pov == null)
        {
            pov = PovPlaybackFrame.current(context.transition);
        }

        if (pov != null && pov.film() == film)
        {
            context.runtimeData.get("pov_view_particles", PovViewParticleRenderer::new).render(stack, batcher, pov);
            PovScreenEffectRenderer.render(stack, batcher, pov);
            PovHudRenderer.render(stack, batcher, pov);
            PovVisualActionsRenderer.render(stack, batcher, pov, context);
        }

        List<HotbarClip.Frame> hud = HotbarClip.frames(context);
        List<BossBarClip.Frame> bosses = BossBarClip.frames(context);
        if (hud.isEmpty() && bosses.isEmpty() && SubtitleClip.getSubtitles(context).isEmpty())
        {
            UIImageRenderer.renderImages(stack, batcher, ImageClip.getImages(context));
            return;
        }
        List<Layer> layers = new ArrayList<>();
        for (ImageOverlay image : ImageClip.getImages(context))
        {
            layers.add(new Layer(image.renderOrder, image, null, null, null));
        }
        for (HotbarClip.Frame frame : hud)
        {
            layers.add(new Layer(frame.order(), null, frame, null, null));
        }
        for (BossBarClip.Frame frame : bosses)
        {
            layers.add(new Layer(frame.order(), null, null, frame, null));
        }
        for (Subtitle subtitle : SubtitleClip.getSubtitles(context))
        {
            layers.add(new Layer(subtitle.order, null, null, null, subtitle));
        }
        layers.sort(Comparator.comparingInt(Layer::order));
        for (Layer layer : layers)
        {
            if (layer.subtitle() != null)
            {
                UISubtitleRenderer.renderSubtitle(stack, batcher, layer.subtitle());
            }
            else if (layer.hud() != null)
            {
                HotbarRenderer.renderFrame(stack, batcher, layer.hud(), film);
            }
            else if (layer.boss() != null)
            {
                BossBarRenderer.renderFrame(stack, batcher, layer.boss());
            }
            else
            {
                UIImageRenderer.renderImage(stack, batcher, layer.image());
            }
            batcher.flush();
        }
    }
}
