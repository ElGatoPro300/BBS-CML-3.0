package mchorse.bbs_mod.forms.particles;

import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.RenderPassState;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleTextureSheet;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferBuilder.BuiltBuffer;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormatElement;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import com.mojang.blaze3d.systems.RenderSystem;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;

/** Draws only the editor's particles under the viewport's projection and clipping. */
public final class VanillaParticlePreviewRenderer
{
    private static final List<ParticleTextureSheet> SHEETS = List.of(
        ParticleTextureSheet.TERRAIN_SHEET,
        ParticleTextureSheet.PARTICLE_SHEET_OPAQUE,
        ParticleTextureSheet.PARTICLE_SHEET_LIT,
        ParticleTextureSheet.PARTICLE_SHEET_TRANSLUCENT,
        ParticleTextureSheet.CUSTOM);

    private final PreviewCamera camera = new PreviewCamera();

    public void render(List<Particle> particles, FormRenderingContext context, float transition)
    {
        if (particles.isEmpty())
        {
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        MatrixStack modelView = RenderSystem.getModelViewStack();
        float[] color = RenderSystem.getShaderColor().clone();

        this.camera.prepare(context.camera);

        try (RenderPassState state = new RenderPassState())
        {
            modelView.push();
            modelView.loadIdentity();
            modelView.multiplyPositionMatrix(context.camera.view);
            RenderSystem.applyModelViewMatrix();
            RenderSystem.enableDepthTest();
            RenderSystem.disableCull();
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            client.gameRenderer.getLightmapTextureManager().enable();

            try
            {
                for (ParticleTextureSheet sheet : SHEETS)
                {
                    this.renderSheet(particles, sheet, client, transition, context.light);
                }
            }
            finally
            {
                client.gameRenderer.getLightmapTextureManager().disable();
                modelView.pop();
                RenderSystem.applyModelViewMatrix();
                RenderSystem.setShaderColor(color[0], color[1], color[2], color[3]);
            }
        }
    }

    private void renderSheet(List<Particle> particles, ParticleTextureSheet sheet, MinecraftClient client, float transition, int light)
    {
        if (particles.stream().noneMatch(particle -> particle.isAlive() && particle.getType() == sheet))
        {
            return;
        }

        RenderSystem.setShader(GameRenderer::getParticleProgram);
        BufferBuilder builder = Tessellator.getInstance().getBuffer();

        if (builder.isBuilding())
        {
            return;
        }
        VanillaParticleScope.applyTransparency();

        try
        {
            sheet.begin(builder, client.getTextureManager());

            if (!builder.isBuilding())
            {
                return;
            }

            /* Sodium 0.5 requires its native writer; apply the view through ModelViewMat. */
            for (Particle particle : particles)
            {
                if (particle.isAlive() && particle.getType() == sheet)
                {
                    particle.buildGeometry(builder, this.camera, transition);
                }
            }

            BuiltBuffer buffer = builder.endNullable();

            if (buffer != null)
            {
                this.applyLight(buffer, light);
                BufferRenderer.drawWithGlobalProgram(buffer);
            }
        }
        finally
        {
            if (builder.isBuilding())
            {
                BuiltBuffer remaining = builder.endNullable();

                if (remaining != null)
                {
                    remaining.release();
                }
            }
        }
    }

    private void applyLight(BuiltBuffer buffer, int light)
    {
        VertexFormat format = buffer.getParameters().format();
        int offset = 0;

        for (VertexFormatElement element : format.getElements())
        {
            if (element.equals(VertexFormats.LIGHT_ELEMENT))
            {
                ByteBuffer vertices = buffer.getVertexBuffer().order(ByteOrder.nativeOrder());
                int stride = format.getVertexSizeByte();

                for (int vertex = 0; vertex < buffer.getParameters().vertexCount(); vertex++)
                {
                    vertices.putInt(vertex * stride + offset, light);
                }

                return;
            }

            offset += element.getByteLength();
        }
    }

    private static final class PreviewCamera extends net.minecraft.client.render.Camera
    {
        private void prepare(Camera camera)
        {
            this.setPos(camera.position.x, camera.position.y, camera.position.z);
            this.getRotation().setFromNormalized(camera.view).conjugate();
            this.getHorizontalPlane().set(1F, 0F, 0F).rotate(this.getRotation());
            this.getVerticalPlane().set(0F, 1F, 0F).rotate(this.getRotation());
            this.getDiagonalPlane().set(0F, 0F, 1F).rotate(this.getRotation());
        }
    }

}
