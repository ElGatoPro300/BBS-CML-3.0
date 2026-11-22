package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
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
public record PovVanillaArmMesh(Part arm, Part sleeve, Identifier skin)
{
    public static PovVanillaArmMesh capture(ModelPart arm, ModelPart sleeve, Identifier skin)
    {
        return new PovVanillaArmMesh(new Part(arm, arm.getTransform(), arm.visible), new Part(sleeve, sleeve.getTransform(), sleeve.visible), skin);
    }

    public void draw(MatrixStack stack, int light)
    {
        VertexConsumerProvider.Immediate buffers = MinecraftClient.getInstance().getBufferBuilders().getEntityVertexConsumers();
        RenderLayer solid = RenderLayer.getEntitySolid(this.skin);
        RenderLayer translucent = RenderLayer.getEntityTranslucent(this.skin);
        this.arm.draw(stack, buffers.getBuffer(solid), light, -1);
        this.sleeve.draw(stack, buffers.getBuffer(translucent), light, -1);
        buffers.draw(solid);
        buffers.draw(translucent);
    }

    public void drawStencil(MatrixStack stack, int id)
    {
        if (!this.arm.visible)
        {
            return;
        }
        int color = 0xff000000 | (id & 255) << 16 | (id & 0xff00) | (id >> 16 & 255);
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        RenderSystem.disableBlend();
        BufferBuilder buffer = Tessellator.getInstance().getBuffer();
        buffer.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        this.arm.draw(stack, buffer, 0, color);
        BufferRenderer.drawWithGlobalProgram(buffer.end());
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
                this.part.render(stack, buffer, light, OverlayTexture.DEFAULT_UV,
                    Colors.getR(color), Colors.getG(color), Colors.getB(color), Colors.getA(color));
            }
            finally
            {
                this.part.setTransform(previous);
                this.part.visible = wasVisible;
            }
        }
    }
}
