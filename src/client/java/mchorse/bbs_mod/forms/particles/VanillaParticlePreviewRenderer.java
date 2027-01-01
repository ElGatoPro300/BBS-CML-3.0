package mchorse.bbs_mod.forms.particles;

import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.RenderPassState;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.GameRenderer;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferBuilder.RenderedBuffer;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;

/** Draws only the editor's particles under the viewport's projection and clipping. */
public final class VanillaParticlePreviewRenderer
{
    private static final List<ParticleRenderType> SHEETS = List.of(
        ParticleRenderType.TERRAIN_SHEET,
        ParticleRenderType.PARTICLE_SHEET_OPAQUE,
        ParticleRenderType.PARTICLE_SHEET_LIT,
        ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT,
        ParticleRenderType.CUSTOM);

    private final PreviewCamera camera = new PreviewCamera();

    public void render(List<Particle> particles, FormRenderingContext context, float transition)
    {
        if (particles.isEmpty())
        {
            return;
        }

        Minecraft client = Minecraft.getInstance();
        PoseStack modelView = RenderSystem.getModelViewStack();
        float[] color = RenderSystem.getShaderColor().clone();

        this.camera.prepare(context.camera);

        try (RenderPassState state = new RenderPassState())
        {
            modelView.pushPose();
            modelView.setIdentity();
            modelView.mulPoseMatrix(context.camera.view);
            RenderSystem.applyModelViewMatrix();
            RenderSystem.enableDepthTest();
            RenderSystem.disableCull();
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            client.gameRenderer.lightTexture().turnOnLightLayer();

            try
            {
                for (ParticleRenderType sheet : SHEETS)
                {
                    this.renderSheet(particles, sheet, client, transition, context.light);
                }
            }
            finally
            {
                client.gameRenderer.lightTexture().turnOffLightLayer();
                modelView.popPose();
                RenderSystem.applyModelViewMatrix();
                RenderSystem.setShaderColor(color[0], color[1], color[2], color[3]);
            }
        }
    }

    private void renderSheet(List<Particle> particles, ParticleRenderType sheet, Minecraft client, float transition, int light)
    {
        if (particles.stream().noneMatch(particle -> particle.isAlive() && particle.getRenderType() == sheet))
        {
            return;
        }

        RenderSystem.setShader(GameRenderer::getParticleShader);
        BufferBuilder builder = Tesselator.getInstance().getBuilder();

        if (builder.building())
        {
            return;
        }
        VanillaParticleScope.applyTransparency();

        try
        {
            sheet.begin(builder, client.getTextureManager());

            if (!builder.building())
            {
                return;
            }

            /* Sodium 0.5 requires its native writer; apply the view through ModelViewMat. */
            for (Particle particle : particles)
            {
                if (particle.isAlive() && particle.getRenderType() == sheet)
                {
                    particle.render(builder, this.camera, transition);
                }
            }

            RenderedBuffer buffer = builder.endOrDiscardIfEmpty();

            if (buffer != null)
            {
                this.applyLight(buffer, light);
                BufferUploader.drawWithShader(buffer);
            }
        }
        finally
        {
            if (builder.building())
            {
                RenderedBuffer remaining = builder.endOrDiscardIfEmpty();

                if (remaining != null)
                {
                    remaining.release();
                }
            }
        }
    }

    private void applyLight(RenderedBuffer buffer, int light)
    {
        VertexFormat format = buffer.drawState().format();
        int offset = 0;

        for (VertexFormatElement element : format.getElements())
        {
            if (element.equals(DefaultVertexFormat.ELEMENT_UV2))
            {
                ByteBuffer vertices = buffer.vertexBuffer().order(ByteOrder.nativeOrder());
                int stride = format.getVertexSize();

                for (int vertex = 0; vertex < buffer.drawState().vertexCount(); vertex++)
                {
                    vertices.putInt(vertex * stride + offset, light);
                }

                return;
            }

            offset += element.getByteSize();
        }
    }

    private static final class PreviewCamera extends net.minecraft.client.Camera
    {
        private void prepare(Camera camera)
        {
            this.setPosition(camera.position.x, camera.position.y, camera.position.z);
            this.rotation().setFromNormalized(camera.view).conjugate();
            this.getLookVector().set(1F, 0F, 0F).rotate(this.rotation());
            this.getUpVector().set(0F, 1F, 0F).rotate(this.rotation());
            this.getLeftVector().set(0F, 0F, 1F).rotate(this.rotation());
        }
    }

}
