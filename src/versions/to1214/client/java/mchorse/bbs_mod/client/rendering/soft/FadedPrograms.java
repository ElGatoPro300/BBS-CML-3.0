package mchorse.bbs_mod.client.rendering.soft;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSPrograms;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.platform.Programs;

import net.minecraft.client.Minecraft;

/**
 * Programs for what fades with no shader pack: the ones of the game test the alpha of the texture times the opacity, and these test the texture
 * alone. With a pack the programs of the game are asked for as always, since the pack takes their place (its limit is lowered by {@link SoftFade}).
 */
public final class FadedPrograms
{
    private FadedPrograms()
    {}

    /** An image with no light. */
    public static GpuProgram image()
    {
        GpuProgram faded = BBSPrograms.getFadedImage();

        return BBSRendering.isIrisWorldShadersEnabled() || faded == null ? Programs.positionTexColor() : faded;
    }

    public static GpuProgram particle()
    {
        GpuProgram faded = BBSPrograms.getFadedParticle();

        return BBSRendering.isIrisWorldShadersEnabled() || faded == null ? Programs.particle() : faded;
    }

    /** Changes the program a render layer of the game has just set, if it would leave out what is being faded now. */
    public static void replaceOfLayer()
    {
        if (!BBSModClient.getSoftTransparency().getFade().isFading() || BBSRendering.isIrisWorldShadersEnabled())
        {
            return;
        }

        GpuProgram program = Programs.current();

        if (program == null)
        {
            return;
        }

        if (program == Programs.entityTranslucentCull() || program == Programs.itemEntityTranslucentCull()
            || program == Programs.armorCutoutNoCull())
        {
            /* This one reads the overlay, which those layers do not set */
            Minecraft.getInstance().gameRenderer.overlayTexture().setupOverlayColor();
            Programs.use(Programs::entityTranslucent);
        }
        else if (program == Programs.text() && BBSPrograms.getTextSoft() != null)
        {
            Programs.use(BBSPrograms::getTextSoft);
        }
    }
}
