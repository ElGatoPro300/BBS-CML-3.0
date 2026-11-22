package mchorse.bbs_mod.film.pov;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

import com.mojang.blaze3d.systems.RenderSystem;

/** Reuses the exact vanilla mesh and the part transforms sampled by the first-person renderer. */
public record PovVanillaArmMesh(Part arm, ModelPart sleeve, Identifier skin, boolean sleeveVisible)
{
    public static PovVanillaArmMesh capture(ModelPart arm, ModelPart sleeve, Identifier skin)
    {
        return new PovVanillaArmMesh(new Part(arm, arm.getTransform(), arm.visible), sleeve, skin, sleeve.visible);
    }

    public void draw(MatrixStack stack, int light)
    {
        VertexConsumerProvider.Immediate buffers = MinecraftClient.getInstance().getBufferBuilders().getEntityVertexConsumers();
        RenderLayer layer = RenderLayer.getEntityTranslucent(this.skin);
        this.drawArm(stack, buffers.getBuffer(layer), light, -1, this.sleeveVisible);
        buffers.draw(layer);
    }

    public void drawStencil(MatrixStack stack, int id)
    {
        if (!this.arm.visible)
        {
            return;
        }
        int color = 0xff000000 | (id & 255) << 16 | (id & 0xff00) | (id >> 16 & 255);
        RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);
        RenderSystem.disableBlend();
        BufferBuilder buffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        this.drawArm(stack, buffer, 0, color, false);
        BufferRenderer.drawWithGlobalProgram(buffer.end());
    }

    private void drawArm(MatrixStack stack, VertexConsumer buffer, int light, int color, boolean sleeveVisible)
    {
        /* Vanilla renders the sleeve as a child of the arm in 1.21.4. */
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
