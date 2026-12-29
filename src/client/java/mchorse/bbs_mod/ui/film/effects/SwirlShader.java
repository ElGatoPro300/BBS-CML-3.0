package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.camera.clips.effects.EffectsParameters;
import mchorse.bbs_mod.graphics.texture.Texture;

import java.util.Map;
import java.util.function.Supplier;

/** Turns the middle of the picture, and less what is farther from it. */
final class SwirlShader
{
    private final EffectPass pass = new EffectPass("scene_swirl.fsh");

    void apply(Map<String, Double> values, Supplier<Texture> screenCapture)
    {
        double angle = values.getOrDefault(EffectsClip.SWIRL_STRENGTH, 0D)
            * values.getOrDefault(EffectsClip.SWIRL_ANGLE, EffectsParameters.neutral(EffectsClip.SWIRL_ANGLE));

        if (Math.abs(angle) <= 0.01D)
        {
            return;
        }

        Texture screen = screenCapture.get();

        if (!this.pass.begin())
        {
            return;
        }

        this.pass.setTexture("u_sampler", 0, screen.id);
        this.pass.set("u_aspect", (float) screen.width / screen.height);
        this.pass.set("u_swirl",
            (float) Math.toRadians(angle),
            values.getOrDefault(EffectsClip.SWIRL_RADIUS, EffectsParameters.neutral(EffectsClip.SWIRL_RADIUS)).floatValue()
        );
        this.pass.draw();
        this.pass.end(screen);
    }

    void delete()
    {
        this.pass.delete();
    }
}
