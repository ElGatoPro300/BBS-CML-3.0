package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.platform.Meshes;
import mchorse.bbs_mod.platform.MobModels;
import mchorse.bbs_mod.platform.ModelDraws;
import mchorse.bbs_mod.platform.Programs;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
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
        RenderType translucent = RenderType.entityTranslucent(this.skin);

        if (MobModels.hasSleeveInArm())
        {
            this.drawArm(stack, buffers.getBuffer(translucent), light, -1, this.sleeve.visible);
            buffers.endBatch(translucent);

            return;
        }

        RenderType solid = RenderType.entitySolid(this.skin);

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
        Programs.use(Programs::positionColor);
        RenderSystem.disableBlend();
        BufferBuilder buffer = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        this.drawArm(stack, buffer, 0, color, false);
        Meshes.draw(buffer);
    }

    /** @param withSleeve whether to draw the sleeve too, where it hangs from the arm */
    private void drawArm(PoseStack stack, VertexConsumer buffer, int light, int color, boolean withSleeve)
    {
        boolean previous = this.sleeve.part.visible;

        try
        {
            this.sleeve.part.visible = withSleeve;
            this.arm.draw(stack, buffer, light, color);
        }
        finally
        {
            this.sleeve.part.visible = previous;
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
                ModelDraws.render(this.part, stack, buffer, light, OverlayTexture.NO_OVERLAY, color);
            }
            finally
            {
                this.part.loadPose(previous);
                this.part.visible = wasVisible;
            }
        }
    }
}
