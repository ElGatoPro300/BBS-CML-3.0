package mchorse.bbs_mod.cubic.model.scene;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.cubic.render.vao.BOBJModelVAO;
import mchorse.bbs_mod.effects.color.render.ModelSurfaceColorPass;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Color;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.BlendFactor;

/** Vanilla previews keep authored emission even when no shader pack interprets the LabPBR maps. */
final class SceneEmissionPass
{
    static void draw(BOBJModelVAO vao, Link diffuse, PoseStack stack, Color color, int light, int overlay)
    {
        try (RenderPassState state = new RenderPassState())
        {
            GlState._enableBlend();
            GlState._blendFuncSeparate(BlendFactor.SRC_ALPHA, BlendFactor.ONE, BlendFactor.ONE, BlendFactor.ONE);
            BBSModClient.getTextures().bindTexture(new Link(diffuse.source, StringUtils.removeExtension(diffuse.path) + "_e.png"));
            ModelSurfaceColorPass.redraw(() -> vao.render(BBSShaders.getSurfaceEmission(false), stack, color.r, color.g, color.b, color.a, null, light, overlay));
        }
    }

    private SceneEmissionPass()
    {}
}
