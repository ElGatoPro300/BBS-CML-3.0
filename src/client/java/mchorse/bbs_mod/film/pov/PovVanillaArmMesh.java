package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.graphics.RenderBackend;
import mchorse.bbs_mod.graphics.window.MeshMode;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

import com.mojang.blaze3d.opengl.GlStateManager;

import org.lwjgl.opengl.GL13;

/** Reuses the exact vanilla mesh and the part transforms sampled by the first-person renderer. */
public record PovVanillaArmMesh(Part arm, ModelPart sleeve, Identifier skin, boolean sleeveVisible)
{
    public static PovVanillaArmMesh capture(ModelPart arm, ModelPart sleeve, Identifier skin)
    {
        return new PovVanillaArmMesh(new Part(arm, arm.getTransform(), arm.visible), sleeve, skin, sleeve.visible);
    }

    public void draw(MatrixStack stack, int light)
    {
        if (MinecraftClient.getInstance().getTextureManager().getTexture(this.skin).getGlTexture() instanceof GlTexture texture)
        {
            BufferBuilder buffer = RenderBackend.begin(MeshMode.QUADS, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
            this.drawArm(stack, buffer, light, -1, this.sleeveVisible);

            /* Draw into the framebuffer already bound by the viewport. */
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GlStateManager._bindTexture(texture.getGlId());
            Draw.flush(buffer, RenderLayers.entityTranslucent(this.skin));
        }
    }

    public void drawStencil(MatrixStack stack, int id)
    {
        if (!this.arm.visible)
        {
            return;
        }
        int color = 0xff000000 | (id & 255) << 16 | (id & 0xff00) | (id >> 16 & 255);
        BufferBuilder buffer = RenderBackend.begin(MeshMode.QUADS, VertexFormats.POSITION_COLOR);
        this.drawArm(stack, buffer, 0, color, false);
        RenderBackend.drawColorBuffer(buffer, MeshMode.QUADS);
    }

    private void drawArm(MatrixStack stack, VertexConsumer buffer, int light, int color, boolean sleeveVisible)
    {
        /* Vanilla renders the sleeve as a child of the arm. */
        boolean previous = this.sleeve.visible;

        try
        {
            this.sleeve.visible = sleeveVisible;
            this.arm.draw(stack, buffer, light, color);
        }
        finally
        {
            this.sleeve.visible = previous;
        }
    }

    public record Part(ModelPart part, ModelTransform transform, boolean visible)
    {
        private void draw(MatrixStack stack, VertexConsumer buffer, int light, int color)
        {
            ModelTransform previous = this.part.getTransform();
            boolean wasVisible = this.part.visible;
            try
            {
                this.part.setTransform(this.transform);
                this.part.visible = this.visible;
                this.part.render(stack, buffer, light, OverlayTexture.DEFAULT_UV, color);
            }
            finally
            {
                this.part.setTransform(previous);
                this.part.visible = wasVisible;
            }
        }
    }
}
