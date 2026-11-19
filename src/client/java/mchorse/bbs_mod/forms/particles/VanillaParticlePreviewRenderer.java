package mchorse.bbs_mod.forms.particles;

import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.client.render.FormRenderCommands;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.RenderPassState;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.particle.BillboardParticle;
import net.minecraft.client.particle.BillboardParticleSubmittable;
import net.minecraft.client.particle.ElderGuardianParticleRenderer;
import net.minecraft.client.particle.ItemPickupParticleRenderer;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.client.particle.ParticleRenderer;
import net.minecraft.client.particle.ParticleTextureSheet;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.Submittable;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.state.CameraRenderState;

import org.joml.Matrix4fStack;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.List;

/** Submits isolated editor particles through Minecraft's native command dispatcher. */
public final class VanillaParticlePreviewRenderer
{
    private final PreviewCamera camera = new PreviewCamera();
    private final CameraRenderState cameraState = new CameraRenderState();
    private final PreviewBillboards billboards = new PreviewBillboards();
    private ParticleManager manager;
    private ElderGuardianParticleRenderer guardians;
    private ItemPickupParticleRenderer pickups;

    public void render(List<Particle> particles, FormRenderingContext context, float transition)
    {
        if (particles.isEmpty())
        {
            return;
        }

        ParticleManager current = MinecraftClient.getInstance().particleManager;

        if (this.manager != current)
        {
            this.manager = current;
            this.guardians = new ElderGuardianParticleRenderer(current);
            this.pickups = new ItemPickupParticleRenderer(current);
        }

        this.camera.prepare(context.camera);
        this.cameraState.pos = this.camera.getCameraPos();
        this.cameraState.orientation = this.camera.getRotation();
        this.cameraState.initialized = true;
        this.billboards.light = context.light;
        this.guardians.getParticles().clear();
        this.pickups.getParticles().clear();

        for (Particle particle : particles)
        {
            if (!particle.isAlive())
            {
                continue;
            }

            if (particle instanceof BillboardParticle billboard)
            {
                billboard.render(this.billboards, this.camera, transition);
            }
            else if (particle.textureSheet() == ParticleTextureSheet.ELDER_GUARDIANS)
            {
                this.guardians.add(particle);
            }
            else if (particle.textureSheet() == ParticleTextureSheet.ITEM_PICKUP)
            {
                this.pickups.add(particle);
            }
        }

        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        Frustum frustum = new Frustum(context.camera.view, context.camera.projection);

        frustum.setPosition(context.camera.position.x, context.camera.position.y, context.camera.position.z);

        try (RenderPassState state = new RenderPassState())
        {
            modelView.pushMatrix().set(context.camera.view);

            try
            {
                FormRenderCommands.get().render(queue ->
                {
                    this.billboards.submit(queue, this.cameraState);
                    this.submit(this.guardians, frustum, transition, queue);
                    this.submit(this.pickups, frustum, transition, queue);
                });
            }
            finally
            {
                this.billboards.onFrameEnd();
                this.guardians.getParticles().clear();
                this.pickups.getParticles().clear();
                modelView.popMatrix();
            }
        }
    }

    private void submit(ParticleRenderer<?> renderer, Frustum frustum, float transition, OrderedRenderCommandQueue queue)
    {
        if (!renderer.isEmpty())
        {
            Submittable result = renderer.render(frustum, this.camera, transition);

            result.submit(queue, this.cameraState);
        }

    }

    private static final class PreviewCamera extends net.minecraft.client.render.Camera
    {
        private void prepare(Camera camera)
        {
            this.setPos(camera.position.x, camera.position.y, camera.position.z);
            this.getRotation().setFromNormalized(camera.view).conjugate();
        }
    }

    private static final class PreviewBillboards extends BillboardParticleSubmittable
    {
        private int light;

        @Override
        public void render(BillboardParticle.RenderType type, float x, float y, float z, float qx, float qy, float qz, float qw,
            float size, float minU, float maxU, float minV, float maxV, int color, int light)
        {
            super.render(type, x, y, z, qx, qy, qz, qw, size, minU, maxU, minV, maxV, color, this.light);
        }
    }
}
