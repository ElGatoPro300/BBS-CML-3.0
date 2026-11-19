package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.render.VertexFormats;

import org.joml.Matrix4f;

import com.mojang.blaze3d.opengl.GlStateManager;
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
        GlStateManager._activeTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0);
        GlStateManager._bindTexture(texture.id);
        /* Apply opacity after vanilla's vertex-alpha cutout test, including the faint water overlay. */
        mchorse.bbs_mod.graphics.ShaderDrawScope.setColor(color.r, color.g, color.b, color.a);
        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(770, 771, 1, 771);
        GlStateManager._disableDepthTest();
        GlStateManager._disableCull();
        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
        builder.vertex(matrix, x, y + height, z).texture(u, v + vh).color(1F, 1F, 1F, 1F);
        builder.vertex(matrix, x + width, y + height, z).texture(u + uw, v + vh).color(1F, 1F, 1F, 1F);
        builder.vertex(matrix, x + width, y, z).texture(u + uw, v).color(1F, 1F, 1F, 1F);
        builder.vertex(matrix, x, y, z).texture(u, v).color(1F, 1F, 1F, 1F);
        mchorse.bbs_mod.graphics.ImmediateDraw.draw(builder.end(), net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED);
        mchorse.bbs_mod.graphics.ShaderDrawScope.setColor(1F, 1F, 1F, 1F);
    }

    private PovEffectTextures()
    {}
}
