package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.renderers.model.SoftFaceReplay;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.models.scene.MaterialDrawSettings;

import net.minecraft.client.util.math.MatrixStack;

import org.lwjgl.opengl.GL11;

/**
 * The outer layer of a skin (sleeves, hat) can be translucent and it writes depth: what is drawn behind it later is missing. The base
 * of the whole model goes first, then the far faces of the layer and then its near ones.
 */
public final class OuterLayerPasses
{
    private OuterLayerPasses()
    {}

    /** @param translucent whether the layer can be translucent whatever the texture bound now is: by its color, or by a texture of its own */
    public static boolean needed(MaterialDrawSettings materials, boolean translucent)
    {
        /* With culling the draw has one side of the faces already, and one chosen per material takes the place of the one of these passes */
        if (GL11.glIsEnabled(GL11.GL_CULL_FACE) || BBSRendering.isIrisShadowPass() || materials != null && materials.table() != null && materials.table().hasCulling())
        {
            return false;
        }

        return translucent || !Texture.isWithoutTranslucency(ShaderDrawScope.getShaderTexture(0));
    }

    public static void run(MatrixStack stack, Runnable base, Runnable outer)
    {
        boolean flip = SoftFaceReplay.flipsWinding(BBSRendering.getModelViewMatrix(), stack.peek().getPositionMatrix());

        base.run();
        SoftFaceReplay.single(true, flip, outer);
        SoftFaceReplay.single(false, flip, outer);
    }
}
