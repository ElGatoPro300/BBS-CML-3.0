package mchorse.bbs_mod.effects.glint.render;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.RenderClock;
import mchorse.bbs_mod.modifiers.glint.GlintClock;
import mchorse.bbs_mod.modifiers.glint.GlintColor;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintStyle;

import net.minecraft.client.MinecraftClient;

import org.joml.Matrix4f;

/**
 * What the render system needs for a glint draw, from a style: the texture matrix, the strength and the tint. Shared by
 * the passes that draw the glint with the program of the game (the geometry of a model, and the layers of vanilla).
 */
public final class GlintUniforms
{
    private GlintUniforms()
    {}

    /** Whether speed and strength are relative to the accessibility options of the player (the setting, on by default). */
    public static boolean followPlayerOptions()
    {
        return BBSSettings.glintFollowPlayerOptions == null || BBSSettings.glintFollowPlayerOptions.get();
    }

    /** @return the texture matrix of the glint: the scroll, the rotation and the scale of the family, as vanilla builds it */
    public static Matrix4f matrix(GlintStyle style, GlintFamily family)
    {
        return matrix(style, family, false);
    }

    /**
     * @param mirror whether both axes of the coordinate are mirrored (half a turn): the UV of a model grows downward and the position of
     *               the form upward, and the face of a model is seen from the other side, so the pattern of the Form mapping read from the
     *               UV needs it to flow the same way
     * @return the texture matrix of the glint: the scroll, the rotation and the scale of the family, as vanilla builds it
     */
    public static Matrix4f matrix(GlintStyle style, GlintFamily family, boolean mirror)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        long time = GlintClock.timeMs(style, RenderClock.measuringTimeMs());
        long cycle = GlintClock.cycle(time, GlintClock.speedFactor(followPlayerOptions(), client.options.getGlintSpeed().getValue(), style.speed()));

        return new Matrix4f()
            .translation(-GlintClock.offsetU(cycle), GlintClock.offsetV(cycle), 0F)
            .rotateZ(GlintClock.rotation(style.angle()))
            .scale(family.scale(style.scale()))
            .scale(mirror ? -1F : 1F, mirror ? -1F : 1F, 1F);
    }

    /** @return the tint of the draw (packed ARGB): the color of the style with its hue and the rainbow at this moment */
    public static int tint(GlintStyle style)
    {
        return GlintColor.tint(style, GlintClock.timeMs(style, RenderClock.measuringTimeMs()) / 1000D);
    }

    /** @return the glint alpha (the strength) of the draw */
    public static float strength(GlintStyle style)
    {
        return GlintClock.strength(followPlayerOptions(), MinecraftClient.getInstance().options.getGlintStrength().getValue(), style.intensity());
    }
}
