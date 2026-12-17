package mchorse.bbs_mod.effects.glint.render;

import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.texture.GpuTextureRegistry;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.modifiers.glint.GlintStyle;

import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.Map;

/**
 * The size of the UV mapping where the own program of the glint cannot run (a shader pack draws the glint with the program of its
 * own, which reads the UV as it comes). The own program reads how many units of the form one unit of UV covers from the
 * derivatives; here that is estimated from the width of the texture the UV points into, at 16 pixels per block (the size of the
 * models and of the atlas of blocks): the scale is multiplied by the width over 8, which is the two units per block of the Form
 * mapping. A form whose texture does not follow that density only gets an approximation.
 */
public final class GlintUvScale
{
    private static final int MAX_CACHED = 256;
    private static final Map<Integer, Float> FACTORS = new HashMap<>();

    private GlintUvScale()
    {}

    /** @return the style with its scale multiplied for the texture, or the style itself when the texture is unknown */
    public static GlintStyle scaled(GlintStyle style, int texture)
    {
        float factor = factorOf(texture);

        if (factor == 1F)
        {
            return style;
        }

        return new GlintStyle(style.intensity(), style.speed(), style.scale() * factor, style.angle(), style.phase(), style.color(), style.hue(), style.rainbow(), style.rainbowSpeed(), style.deterministic(), style.tick(), style.darkness(), style.blend(), style.mapping(), style.texture());
    }

    private static float factorOf(int texture)
    {
        if (texture <= 0)
        {
            return 1F;
        }

        Float cached = FACTORS.get(texture);

        if (cached != null)
        {
            return cached;
        }

        float factor;

        if (!GlState.isOpenGl())
        {
            Texture resolved = GpuTextureRegistry.get(texture);

            factor = resolved != null && resolved.width > 0 ? Math.max(1F, resolved.width / 8F) : 1F;
        }
        else
        {
            GlState._bindTexture(texture);
            factor = Math.max(1F, GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH) / 8F);
        }

        if (FACTORS.size() >= MAX_CACHED)
        {
            FACTORS.clear();
        }

        FACTORS.put(texture, factor);

        return factor;
    }
}
