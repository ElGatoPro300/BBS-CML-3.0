package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.graphics.DrawLook;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.platform.Meshes;
import mchorse.bbs_mod.platform.Programs;
import mchorse.bbs_mod.platform.Vertices;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;

import org.lwjgl.opengl.GL11;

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
        Programs.use(Programs::positionTexColor);
        DrawLook.setTexture(0, texture.id);
        /* Apply opacity after vanilla's vertex-alpha cutout test, including the faint water overlay. */
        DrawLook.setColor(color.r, color.g, color.b, color.a);
        GlState.enableBlend();
        GlState.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA,
            GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlState.disableDepthTest();
        GlState.disableCull();
        BufferBuilder builder = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        Vertices.positionTextureColor(builder, matrix, x, y + height, z, u, v + vh, 1F, 1F, 1F, 1F);
        Vertices.positionTextureColor(builder, matrix, x + width, y + height, z, u + uw, v + vh, 1F, 1F, 1F, 1F);
        Vertices.positionTextureColor(builder, matrix, x + width, y, z, u + uw, v, 1F, 1F, 1F, 1F);
        Vertices.positionTextureColor(builder, matrix, x, y, z, u, v, 1F, 1F, 1F, 1F);
        Meshes.draw(builder);
        DrawLook.setColor(1F, 1F, 1F, 1F);
    }

    private PovEffectTextures()
    {}
}
