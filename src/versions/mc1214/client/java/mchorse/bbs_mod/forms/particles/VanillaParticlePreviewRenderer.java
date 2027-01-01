package mchorse.bbs_mod.forms.particles;

import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.structure.TransformingVertexConsumer;
import mchorse.bbs_mod.graphics.RenderPassState;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import java.util.List;

/** Draws only the editor's particles under the viewport's projection and clipping. */
public final class VanillaParticlePreviewRenderer
{
    private static final List<ParticleRenderType> SHEETS = List.of(
        ParticleRenderType.TERRAIN_SHEET,
        ParticleRenderType.PARTICLE_SHEET_OPAQUE,
        ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT,
        ParticleRenderType.CUSTOM);

    private final PreviewCamera camera = new PreviewCamera();
    private final Matrix4f view = new Matrix4f();
    private final PreviewVertices vertices = new PreviewVertices(this.view);

    public void render(List<Particle> particles, FormRenderingContext context, float transition)
    {
        if (particles.isEmpty())
        {
            return;
        }

        Minecraft client = Minecraft.getInstance();
        MultiBufferSource.BufferSource consumers = client.renderBuffers().bufferSource();
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        float[] color = RenderSystem.getShaderColor().clone();

        this.camera.prepare(context.camera);
        this.view.set(context.camera.view);
        this.vertices.light = context.light;
        consumers.endBatch();

        try (RenderPassState state = new RenderPassState())
        {
            modelView.pushMatrix().identity();
            RenderSystem.enableDepthTest();
            RenderSystem.disableCull();
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            client.gameRenderer.lightTexture().turnOnLightLayer();

            try
            {
                for (ParticleRenderType sheet : SHEETS)
                {
                    this.renderSheet(particles, sheet, consumers, transition);
                }
            }
            finally
            {
                client.gameRenderer.lightTexture().turnOffLightLayer();
                modelView.popMatrix();
                RenderSystem.setShaderColor(color[0], color[1], color[2], color[3]);
            }
        }
    }

    private void renderSheet(List<Particle> particles, ParticleRenderType sheet, MultiBufferSource.BufferSource consumers, float transition)
    {
        if (particles.stream().noneMatch(particle -> particle.isAlive() && particle.getRenderType() == sheet))
        {
            return;
        }

        if (sheet == ParticleRenderType.CUSTOM)
        {
            PoseStack matrices = new PoseStack();

            matrices.last().pose().set(this.view);

            for (Particle particle : particles)
            {
                if (particle.isAlive() && particle.getRenderType() == sheet)
                {
                    particle.renderCustom(matrices, consumers, this.camera, transition);
                }
            }

            consumers.endBatch();

            return;
        }

        RenderType layer = sheet.renderType();

        if (layer == null)
        {
            return;
        }
        VanillaParticleScope.applyTransparency();

        this.vertices.target(consumers.getBuffer(layer), 0F, 0F, 0F);

        for (Particle particle : particles)
        {
            if (particle.isAlive() && particle.getRenderType() == sheet)
            {
                particle.render(this.vertices, this.camera, transition);
            }
        }

        consumers.endBatch(layer);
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

    private static final class PreviewVertices extends TransformingVertexConsumer
    {
        private int light;

        private PreviewVertices(Matrix4f view)
        {
            super(view, new Matrix3f());
        }

        @Override
        public VertexConsumer setUv2(int u, int v)
        {
            return super.setUv2(this.light & 0xFFFF, this.light >>> 16);
        }
    }
}
