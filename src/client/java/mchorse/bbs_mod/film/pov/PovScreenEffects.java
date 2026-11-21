package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.replays.pov.actions.PovScreenEffectClip;
import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;

import net.minecraft.client.MinecraftClient;

/** Draw-time lookup shared by overlay, fog, projection and shader adapters. */
public final class PovScreenEffects
{
    public static PovPlaybackFrame current()
    {
        return BBSRendering.isIrisShadowPass() || SecondarySceneRenderer.get().isRendering() ? null : PovPlaybackFrame.current(MinecraftClient.getInstance().getRenderTickCounter().getTickProgress(false));
    }

    public static float strength(PovPlaybackFrame frame, String type)
    {
        if (frame == null || !frame.firstPerson() || frame.clip() != null && !frame.clip().actions.get())
        {
            return 0F;
        }
        float strength = 0F;
        for (PovScreenEffectClip clip : frame.replay().pov.actions.getClips(PovScreenEffectClip.class))
        {
            if (clip.type.get().equals(type))
            {
                strength = Math.max(strength, clip.strength(frame.tick()));
            }
        }
        return strength;
    }

    public static float phase(PovPlaybackFrame frame, String type)
    {
        for (PovScreenEffectClip clip : frame.replay().pov.actions.getClips(PovScreenEffectClip.class))
        {
            if (clip.type.get().equals(type) && clip.strength(frame.tick()) > 0F)
            {
                float local = clip.sourceTick(frame.tick());
                return clip.phase.interpolate(local, local);
            }
        }
        return frame.tick();
    }

    public static float scale(PovPlaybackFrame frame, String type)
    {
        for (PovScreenEffectClip clip : frame.replay().pov.actions.getClips(PovScreenEffectClip.class))
        {
            if (clip.type.get().equals(type) && clip.strength(frame.tick()) > 0F)
            {
                return clip.scale.interpolate(clip.sourceTick(frame.tick()), 1F);
            }
        }
        return 1F;
    }

    private PovScreenEffects()
    {}
}
