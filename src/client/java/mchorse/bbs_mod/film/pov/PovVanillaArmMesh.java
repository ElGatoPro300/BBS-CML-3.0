package mchorse.bbs_mod.film.pov;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.CoreShaders;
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
public record PovVanillaArmMesh(Part arm, ModelPart sleeve, ResourceLocation skin, boolean sleeveVisible)
{
    public static PovVanillaArmMesh capture(ModelPart arm, ModelPart sleeve, ResourceLocation skin)
    {
        return new PovVanillaArmMesh(new Part(arm, arm.storePose(), arm.visible), sleeve, skin, sleeve.visible);
    }

    public void draw(PoseStack stack, int light)
    {
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        RenderType layer = RenderType.entityTranslucent(this.skin);
        this.drawArm(stack, buffers.getBuffer(layer), light, -1, this.sleeveVisible);
        buffers.endBatch(layer);
    }

    public void drawStencil(PoseStack stack, int id)
    {
        if (!this.arm.visible)
        {
            return;
        }
        int color = 0xff000000 | (id & 255) << 16 | (id & 0xff00) | (id >> 16 & 255);
        RenderSystem.setShader(CoreShaders.POSITION_COLOR);
        RenderSystem.disableBlend();
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        this.drawArm(stack, buffer, 0, color, false);
        BufferUploader.drawWithShader(buffer.buildOrThrow());
    }

    private void drawArm(PoseStack stack, VertexConsumer buffer, int light, int color, boolean sleeveVisible)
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
                this.part.render(stack, buffer, light, OverlayTexture.NO_OVERLAY, color);
            }
            finally
            {
                this.part.loadPose(previous);
                this.part.visible = wasVisible;
            }
        }
    }
}
