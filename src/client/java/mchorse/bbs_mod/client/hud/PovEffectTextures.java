package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.renderer.GameRenderer;

import org.joml.Matrix4f;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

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
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, texture.id);
        /* Apply opacity after vanilla's vertex-alpha cutout test, including the faint water overlay. */
        RenderSystem.setShaderColor(color.r, color.g, color.b, color.a);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
            GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        BufferBuilder builder = Tesselator.getInstance().getBuilder();
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        builder.vertex(matrix, x, y + height, z).uv(u, v + vh).color(1F, 1F, 1F, 1F).endVertex();
        builder.vertex(matrix, x + width, y + height, z).uv(u + uw, v + vh).color(1F, 1F, 1F, 1F).endVertex();
        builder.vertex(matrix, x + width, y, z).uv(u + uw, v).color(1F, 1F, 1F, 1F).endVertex();
        builder.vertex(matrix, x, y, z).uv(u, v).color(1F, 1F, 1F, 1F).endVertex();
        BufferUploader.drawWithShader(builder.end());
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
    }

    private PovEffectTextures()
    {}
}
