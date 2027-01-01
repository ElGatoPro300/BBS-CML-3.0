package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.graphics.DrawLook;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.GpuProgram;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;

import java.util.function.Supplier;

/** A shape of the interface, given by its corners. Only one can be filled at a time. */
public final class GuiFill
{
    private static final int NONE = -1;

    private final BufferBuilder builder;
    private final Matrix4f matrix;
    private final int texture;

    /** A shape where each corner has its color. */
    public static GuiFill begin(GuiGraphicsExtractor context, VertexFormat.Mode mode)
    {
        return new GuiFill(context, mode, DefaultVertexFormat.POSITION_COLOR, NONE);
    }

    /** A shape with a texture, where each corner has its place in it and its color. */
    public static GuiFill textured(GuiGraphicsExtractor context, VertexFormat.Mode mode, int texture)
    {
        return new GuiFill(context, mode, DefaultVertexFormat.POSITION_TEX_COLOR, texture);
    }

    private GuiFill(GuiGraphicsExtractor context, VertexFormat.Mode mode, VertexFormat format, int texture)
    {
        this.builder = Meshes.begin(mode, format);
        this.matrix = GuiMatrices.matrix(context);
        this.texture = texture;
    }

    public void corner(float x, float y, int color)
    {
        Vertices.positionColor(this.builder, this.matrix, x, y, 0F, color);
    }

    public void corner(float x, float y, float red, float green, float blue, float alpha)
    {
        Vertices.positionColor(this.builder, this.matrix, x, y, 0F, red, green, blue, alpha);
    }

    public void corner(float x, float y, float u, float v, int color)
    {
        Vertices.positionTextureColor(this.builder, this.matrix, x, y, 0F, u, v, color);
    }

    /** Draws it with its colors. Nothing happens when it has no corners. */
    public void draw()
    {
        GlState.enableBlend();
        this.draw(Programs::positionColor);
    }

    /** Draws it with a program, and with its texture if it has one. */
    public void draw(Supplier<GpuProgram> program)
    {
        BuiltMesh mesh = Meshes.build(this.builder);

        if (mesh == null)
        {
            return;
        }

        if (this.texture != NONE)
        {
            DrawLook.setTexture(0, this.texture);
        }

        Programs.use(program);
        Meshes.draw(mesh);
    }
}
