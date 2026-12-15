package mchorse.bbs_mod.cubic.model.scene;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.cubic.render.vao.BOBJModelVAO;
import mchorse.bbs_mod.effects.color.render.ModelSurfaceColorPass;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Color;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;

/** Vanilla previews keep authored emission even when no shader pack interprets the LabPBR maps. */
final class SceneEmissionPass
{
    static void draw(BOBJModelVAO vao, Link diffuse, PoseStack stack, Color color, int light, int overlay)
    {
        try (RenderPassState state = new RenderPassState())
        {
            GlStateManager._enableBlend(0);
            GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE);
            GlStateManager._depthMask(false);
            BBSModClient.getTextures().bindTexture(new Link(diffuse.source, StringUtils.removeExtension(diffuse.path) + "_e.png"));
            ModelSurfaceColorPass.redraw(() -> vao.render(BBSShaders.getSurfaceEmission(false), stack, color.r, color.g, color.b, color.a, null, light, overlay));
        }
    }

    private SceneEmissionPass()
    {}
}
