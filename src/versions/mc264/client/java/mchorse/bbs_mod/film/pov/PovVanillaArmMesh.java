package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.graphics.RenderBackend;
import mchorse.bbs_mod.graphics.RenderPipelineUtils;
import mchorse.bbs_mod.graphics.window.MeshMode;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/** Reuses the exact vanilla mesh and the part transforms sampled by the first-person renderer. */
public record PovVanillaArmMesh(Part arm, ModelPart sleeve, Identifier skin, boolean sleeveVisible)
{
    public static PovVanillaArmMesh capture(ModelPart arm, ModelPart sleeve, Identifier skin)
    {
        return new PovVanillaArmMesh(new Part(arm, arm.storePose(), arm.visible), sleeve, skin, sleeve.visible);
    }

    public void draw(PoseStack stack, int light)
    {
        BufferBuilder buffer = RenderBackend.begin(MeshMode.QUADS, DefaultVertexFormat.ENTITY);

        this.drawArm(stack, buffer, light, -1, this.sleeveVisible);

        MeshData built = buffer.build();

        if (built == null)
        {
            return;
        }

        /* The layer brings the skin, the lightmap and the overlay; the target is the one the viewport has open. */
        RenderType layer = RenderTypes.entityTranslucent(this.skin);

        ImmediateDraw.draw(built, layer, false, RenderPipelineUtils.pipeline(layer));
    }

    public void drawStencil(PoseStack stack, int id)
    {
        if (!this.arm.visible)
        {
            return;
        }
        int color = 0xff000000 | (id & 255) << 16 | (id & 0xff00) | (id >> 16 & 255);
        BufferBuilder buffer = RenderBackend.begin(MeshMode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        this.drawArm(stack, buffer, 0, color, false);
        RenderBackend.drawColorBuffer(buffer, MeshMode.QUADS);
    }

    private void drawArm(PoseStack stack, VertexConsumer buffer, int light, int color, boolean sleeveVisible)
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
