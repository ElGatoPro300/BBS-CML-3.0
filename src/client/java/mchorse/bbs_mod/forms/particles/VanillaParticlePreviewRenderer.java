package mchorse.bbs_mod.forms.particles;

import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.structure.TransformingVertexConsumer;
import mchorse.bbs_mod.graphics.RenderPassState;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleTextureSheet;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexConsumer;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

import com.mojang.blaze3d.systems.RenderSystem;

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
    private final Matrix4f view = new Matrix4f();
    private final PreviewVertices vertices = new PreviewVertices(this.view);

    public void render(List<Particle> particles, FormRenderingContext context, float transition)
    {
        if (particles.isEmpty())
        {
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        float[] color = RenderSystem.getShaderColor().clone();

        this.camera.prepare(context.camera);
        this.view.set(context.camera.view);
        this.vertices.light = context.light;

        try (RenderPassState state = new RenderPassState())
        {
            modelView.pushMatrix().identity();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.enableDepthTest();
            RenderSystem.disableCull();
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            client.gameRenderer.getLightmapTextureManager().enable();

            try
            {
                for (ParticleTextureSheet sheet : SHEETS)
                {
                    this.renderSheet(particles, sheet, client, transition);
                }
            }
            finally
            {
                client.gameRenderer.getLightmapTextureManager().disable();
                modelView.popMatrix();
                RenderSystem.applyModelViewMatrix();
                RenderSystem.setShaderColor(color[0], color[1], color[2], color[3]);
            }
        }
    }

    private void renderSheet(List<Particle> particles, ParticleTextureSheet sheet, MinecraftClient client, float transition)
    {
        if (particles.stream().noneMatch(particle -> particle.isAlive() && particle.getType() == sheet))
        {
            return;
        }

        RenderSystem.setShader(GameRenderer::getParticleProgram);
        BufferBuilder builder = sheet.begin(Tessellator.getInstance(), client.getTextureManager());

        if (builder == null)
        {
            return;
        }
        VanillaParticleScope.applyTransparency();

        this.vertices.target(builder, 0F, 0F, 0F);

        for (Particle particle : particles)
        {
            if (particle.isAlive() && particle.getType() == sheet)
            {
                particle.buildGeometry(this.vertices, this.camera, transition);
            }
        }

        BuiltBuffer buffer = builder.endNullable();

        if (buffer != null)
        {
            BufferRenderer.drawWithGlobalProgram(buffer);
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

    private static final class PreviewVertices extends TransformingVertexConsumer
    {
        private int light;

        private PreviewVertices(Matrix4f view)
        {
            super(view, new Matrix3f());
        }

        @Override
        public VertexConsumer light(int u, int v)
        {
            return super.light(this.light & 0xFFFF, this.light >>> 16);
        }
    }
}
