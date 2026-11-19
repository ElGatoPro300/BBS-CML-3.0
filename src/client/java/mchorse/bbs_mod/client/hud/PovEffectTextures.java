package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;

import org.joml.Matrix4f;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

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
        RenderSystem.setShader(GameRenderer::getPositionTexColorProgram);
        RenderSystem.setShaderTexture(0, texture.id);
        /* Apply opacity after vanilla's vertex-alpha cutout test, including the faint water overlay. */
        RenderSystem.setShaderColor(color.r, color.g, color.b, color.a);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SrcFactor.SRC_ALPHA, GlStateManager.DstFactor.ONE_MINUS_SRC_ALPHA,
            GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        BufferBuilder builder = Tessellator.getInstance().getBuffer();
        builder.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
        builder.vertex(matrix, x, y + height, z).texture(u, v + vh).color(1F, 1F, 1F, 1F).next();
        builder.vertex(matrix, x + width, y + height, z).texture(u + uw, v + vh).color(1F, 1F, 1F, 1F).next();
        builder.vertex(matrix, x + width, y, z).texture(u + uw, v).color(1F, 1F, 1F, 1F).next();
        builder.vertex(matrix, x, y, z).texture(u, v).color(1F, 1F, 1F, 1F).next();
        BufferRenderer.drawWithGlobalProgram(builder.end());
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
    }

    private PovEffectTextures()
    {}
}
