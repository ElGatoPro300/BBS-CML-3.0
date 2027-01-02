package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.replays.pov.actions.PovEffectMath;

import net.minecraft.client.Minecraft;

/** The fog of the blindness and the darkness that a first person replay recorded, over any other fog. */
public record PovFog(float start, float end, float skyEnd, float brightness)
{
    private static final float CHUNK = 16F;

    /** @return null when the view has no recorded fog, or is captured without any */
    public static PovFog current()
    {
        PovPlaybackFrame frame = PovScreenEffects.current();

        if (frame == null || BBSModClient.getVideoRecorder().getMatte().isPlain())
        {
            return null;
        }

        float blindness = PovScreenEffects.strength(frame, "blindness");
        float darkness = PovScreenEffects.strength(frame, "darkness");

        if (blindness <= 0F && darkness <= 0F)
        {
            return null;
        }

        boolean blind = blindness > 0F;
        float view = Minecraft.getInstance().options.getEffectiveRenderDistance() * CHUNK;
        float end = PovEffectMath.fogDistance(view, blind ? blindness : darkness, blind);

        return new PovFog(end * (blind ? 0.25F : 0.75F), end, blind ? end * 0.8F : end, (1F - blindness) * (1F - blindness) * (1F - darkness));
    }
}
