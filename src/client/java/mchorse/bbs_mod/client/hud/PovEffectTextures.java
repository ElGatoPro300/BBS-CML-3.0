package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.graphics.BbsRenderPipelines;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.render.Tesselator;
import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.renderer.pipeline.RenderPipelines;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import mchorse.bbs_mod.graphics.GlState;

import org.lwjgl.opengl.GL13;

/** Existing resource/animation ownership, explicitly sampled by film time. */
public final class PovEffectTextures
{
    public static Texture sample(Link link, float phase)
    {
        Texture texture = BBSModClient.getTextures().getTexture(link);
        if (texture.getParent() != null && texture.getParent().length > 0)
        {
            return texture.getParent().getTexture(Math.floorMod((int) Math.floor(phase), texture.getParent().length));
        }
        return texture;
    }

    public static void quad(Matrix4f matrix, Texture texture, float x, float y, float width, float height, float z,
        float u, float v, float uw, float vh, Color color)
    {
        GlState._activeTexture(GL13.GL_TEXTURE0);
        GlState._bindTexture(texture.id);
        /* Apply opacity after vanilla's vertex-alpha cutout test, including the faint water overlay. */
        ShaderDrawScope.setColor(color.r, color.g, color.b, color.a);
        GlState._enableBlend(0);
        GlState._blendFuncSeparate(770, 771, 1, 771);
        GlState._disableDepthTest();
        GlState._disableCull();
        BufferBuilder builder = Tesselator.getInstance().begin(PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        builder.addVertex(matrix, x, y + height, z).setUv(u, v + vh).setColor(1F, 1F, 1F, 1F);
        builder.addVertex(matrix, x + width, y + height, z).setUv(u + uw, v + vh).setColor(1F, 1F, 1F, 1F);
        builder.addVertex(matrix, x + width, y, z).setUv(u + uw, v).setColor(1F, 1F, 1F, 1F);
        builder.addVertex(matrix, x, y, z).setUv(u, v).setColor(1F, 1F, 1F, 1F);
        ImmediateDraw.draw(builder.buildOrThrow(), BbsRenderPipelines.GUI_TEXTURED.pipeline());
        ShaderDrawScope.setColor(1F, 1F, 1F, 1F);
    }

    private PovEffectTextures()
    {}
}
