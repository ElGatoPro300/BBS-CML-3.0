package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.graphics.GuiFillState;
import mchorse.bbs_mod.graphics.texture.AdoptedTexture;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.AbstractTexture;

import org.joml.Matrix3x2f;

import com.mojang.blaze3d.vertex.VertexFormat;

import java.util.function.Supplier;

/**
 * A flat shape of the interface, by its corners. Who draws one says its corners and its colors, and the place it has in the interface goes
 * here. In this version of the game the shape is given to the interface, which draws it in its turn.
 */
public final class GuiFill
{
    private final GuiGraphicsExtractor context;
    private final VertexFormat.Mode mode;
    private final GuiFillState.Corners corners = new GuiFillState.Corners();
    private final AbstractTexture texture;

    public static GuiFill begin(GuiGraphicsExtractor context, VertexFormat.Mode mode)
    {
        return new GuiFill(context, mode, null);
    }

    /** One whose corners take a place of a texture. */
    public static GuiFill textured(GuiGraphicsExtractor context, VertexFormat.Mode mode, int texture)
    {
        return new GuiFill(context, mode, AdoptedTexture.borrow(texture, 1, 1));
    }

    private GuiFill(GuiGraphicsExtractor context, VertexFormat.Mode mode, AbstractTexture texture)
    {
        this.context = context;
        this.mode = mode;
        this.texture = texture;
    }

    public void corner(float x, float y, int color)
    {
        this.corners.add(x, y, 0F, 0F, color);
    }

    public void corner(float x, float y, float red, float green, float blue, float alpha)
    {
        this.corner(x, y, (int) (alpha * 255F) << 24 | (int) (red * 255F) << 16 | (int) (green * 255F) << 8 | (int) (blue * 255F));
    }

    public void corner(float x, float y, float u, float v, int color)
    {
        this.corners.add(x, y, u, v, color);
    }

    public void draw()
    {
        GuiFillState state = GuiFillState.of(
            this.texture == null ? RenderPipelines.GUI : RenderPipelines.GUI_TEXTURED,
            this.texture == null ? TextureSetup.noTexture() : TextureSetup.singleTexture(this.texture.getTextureView(), this.texture.getSampler()),
            new Matrix3x2f(this.context.pose()), this.corners, this.mode, this.context.scissorStack.peek()
        );

        if (state != null)
        {
            this.context.guiRenderState.addGuiElement(state);
        }
    }

    /** The interface only draws with its own programs: the one that is asked says no more than whether there is a texture. */
    public void draw(Supplier<GpuProgram> program)
    {
        this.draw();
    }
}
