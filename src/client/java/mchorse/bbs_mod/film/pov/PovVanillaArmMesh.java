package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.graphics.RenderBackend;
import mchorse.bbs_mod.graphics.window.MeshMode;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import com.mojang.renderpearl.backend.opengl.GlTexture;

import org.lwjgl.opengl.GL13;

/** Reuses the exact vanilla mesh and the part transforms sampled by the first-person renderer. */
public record PovVanillaArmMesh(Part arm, ModelPart sleeve, Identifier skin, boolean sleeveVisible)
{
    public static PovVanillaArmMesh capture(ModelPart arm, ModelPart sleeve, Identifier skin)
    {
        return new PovVanillaArmMesh(new Part(arm, arm.storePose(), arm.visible), sleeve, skin, sleeve.visible);
    }

    public void draw(PoseStack stack, int light)
    {
        if (Minecraft.getInstance().getTextureManager().getTexture(this.skin).getTextureView().texture() instanceof GlTexture texture)
        {
            BufferBuilder buffer = RenderBackend.begin(MeshMode.QUADS, DefaultVertexFormat.ENTITY);
            this.drawArm(stack, buffer, light, -1, this.sleeveVisible);

            /* Draw into the framebuffer already bound by the viewport. */
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GlStateManager._bindTexture(texture.glId());
            Draw.flush(buffer, RenderTypes.entityTranslucent(this.skin));
        }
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
