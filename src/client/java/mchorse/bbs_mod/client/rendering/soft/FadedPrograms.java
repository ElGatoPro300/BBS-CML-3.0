package mchorse.bbs_mod.client.rendering.soft;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.ShaderProgramKeys;

import com.mojang.blaze3d.systems.RenderSystem;

/**
 * Programs for what fades with no shader pack: the ones of the game test the alpha of the texture times the opacity, and these test the texture
 * alone. With a pack the programs of the game are asked for as always, since the pack takes their place (its limit is lowered by {@link SoftFade}).
 */
public final class FadedPrograms
{
    private FadedPrograms()
    {}

    /** An image with no light. */
    public static ShaderProgram image()
    {
        ShaderProgram faded = BBSShaders.getFadedImage();

        return BBSRendering.isIrisWorldShadersEnabled() || faded == null ? BBSShaders.program(ShaderProgramKeys.POSITION_TEX_COLOR) : faded;
    }

    public static ShaderProgram particle()
    {
        ShaderProgram faded = BBSShaders.getFadedParticle();

        return BBSRendering.isIrisWorldShadersEnabled() || faded == null ? BBSShaders.program(ShaderProgramKeys.PARTICLE) : faded;
    }

    /** Changes the program a render layer of the game has just set, if it would leave out what is being faded now. */
    public static void replaceOfLayer()
    {
        if (!BBSModClient.getSoftTransparency().getFade().isFading() || BBSRendering.isIrisWorldShadersEnabled())
        {
            return;
        }

        ShaderProgram program = RenderSystem.getShader();

        if (program == null)
        {
            return;
        }

        if (program == BBSShaders.program(ShaderProgramKeys.RENDERTYPE_ITEM_ENTITY_TRANSLUCENT_CULL)
            || program == BBSShaders.program(ShaderProgramKeys.RENDERTYPE_ARMOR_CUTOUT_NO_CULL))
        {
            /* This one reads the overlay, which those layers do not set */
            MinecraftClient.getInstance().gameRenderer.getOverlayTexture().setupOverlayColor();
            RenderSystem.setShader(ShaderProgramKeys.RENDERTYPE_ENTITY_TRANSLUCENT);
        }
        else if (program == BBSShaders.program(ShaderProgramKeys.RENDERTYPE_TEXT) && BBSShaders.getTextSoft() != null)
        {
            RenderSystem.setShader(BBSShaders.getTextSoft());
        }
    }
}
