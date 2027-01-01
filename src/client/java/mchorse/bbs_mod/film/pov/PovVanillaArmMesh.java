package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;

/** Reuses the exact vanilla mesh and the part transforms sampled by the first-person renderer. */
public record PovVanillaArmMesh(Part arm, Part sleeve, ResourceLocation skin)
{
    public static PovVanillaArmMesh capture(ModelPart arm, ModelPart sleeve, ResourceLocation skin)
    {
        return new PovVanillaArmMesh(new Part(arm, arm.storePose(), arm.visible), new Part(sleeve, sleeve.storePose(), sleeve.visible), skin);
    }

    public void draw(PoseStack stack, int light)
    {
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        RenderType solid = RenderType.entitySolid(this.skin);
        RenderType translucent = RenderType.entityTranslucent(this.skin);
        this.arm.draw(stack, buffers.getBuffer(solid), light, -1);
        this.sleeve.draw(stack, buffers.getBuffer(translucent), light, -1);
        buffers.endBatch(solid);
        buffers.endBatch(translucent);
    }

    public void drawStencil(PoseStack stack, int id)
    {
        if (!this.arm.visible)
        {
            return;
        }
        int color = 0xff000000 | (id & 255) << 16 | (id & 0xff00) | (id >> 16 & 255);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.disableBlend();
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        this.arm.draw(stack, buffer, 0, color);
        BufferUploader.drawWithShader(buffer.end());
    }

    public record Part(ModelPart part, PartPose transform, boolean visible)
    {
        private void draw(PoseStack stack, VertexConsumer buffer, int light, int color)
        {
            PartPose previous = this.part.storePose();
            boolean wasVisible = this.part.visible;
            try
            {
                this.part.loadPose(this.transform);
                this.part.visible = this.visible;
                this.part.render(stack, buffer, light, OverlayTexture.NO_OVERLAY,
                    Colors.getR(color), Colors.getG(color), Colors.getB(color), Colors.getA(color));
            }
            finally
            {
                this.part.loadPose(previous);
                this.part.visible = wasVisible;
            }
        }
    }
}
