package mchorse.bbs_mod.forms.particles;

import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.client.render.FormRenderCommands;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.RenderPassState;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.ElderGuardianParticleGroup;
import net.minecraft.client.particle.ItemPickupParticleGroup;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleGroup;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.ParticleGroupRenderState;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;

import org.joml.Matrix4fStack;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.List;

/** Submits isolated editor particles through Minecraft's native command dispatcher. */
public final class VanillaParticlePreviewRenderer
{
    private final PreviewCamera camera = new PreviewCamera();
    private final CameraRenderState cameraState = new CameraRenderState();
    private final PreviewBillboards billboards = new PreviewBillboards();
    private ParticleEngine manager;
    private ElderGuardianParticleGroup guardians;
    private ItemPickupParticleGroup pickups;

    public void render(List<Particle> particles, FormRenderingContext context, float transition)
    {
        if (particles.isEmpty())
        {
            return;
        }

        ParticleEngine current = Minecraft.getInstance().particleEngine;

        if (this.manager != current)
        {
            this.manager = current;
            this.guardians = new ElderGuardianParticleGroup(current);
            this.pickups = new ItemPickupParticleGroup(current);
        }

        this.camera.prepare(context.camera);
        this.cameraState.pos = this.camera.position();
        this.cameraState.orientation = this.camera.rotation();
        this.cameraState.initialized = true;
        this.billboards.light = context.light;
        this.guardians.getAll().clear();
        this.pickups.getAll().clear();

        for (Particle particle : particles)
        {
            if (!particle.isAlive())
            {
                continue;
            }

            if (particle instanceof SingleQuadParticle billboard)
            {
                billboard.extract(this.billboards, this.camera, transition);
            }
            else if (particle.getGroup() == ParticleRenderType.ELDER_GUARDIANS)
            {
                this.guardians.add(particle);
            }
            else if (particle.getGroup() == ParticleRenderType.ITEM_PICKUP)
            {
                this.pickups.add(particle);
            }
        }

        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        Frustum frustum = new Frustum(context.camera.view, context.camera.projection);

        frustum.prepare(context.camera.position.x, context.camera.position.y, context.camera.position.z);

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
                this.billboards.clear();
                this.guardians.getAll().clear();
                this.pickups.getAll().clear();
                modelView.popMatrix();
            }
        }
    }

    private void submit(ParticleGroup<?> renderer, Frustum frustum, float transition, SubmitNodeCollector queue)
    {
        if (!renderer.isEmpty())
        {
            ParticleGroupRenderState result = renderer.extractRenderState(frustum, this.camera, transition);

            result.submit(queue, this.cameraState);
        }

    }

    private static final class PreviewCamera extends net.minecraft.client.Camera
    {
        private void prepare(Camera camera)
        {
            this.setPosition(camera.position.x, camera.position.y, camera.position.z);
            this.rotation().setFromNormalized(camera.view).conjugate();
        }
    }

    private static final class PreviewBillboards extends QuadParticleRenderState
    {
        private int light;

        @Override
        public void add(SingleQuadParticle.Layer type, float x, float y, float z, float qx, float qy, float qz, float qw,
            float size, float minU, float maxU, float minV, float maxV, int color, int light)
        {
            super.add(type, x, y, z, qx, qy, qz, qw, size, minU, maxU, minV, maxV, color, this.light);
        }
    }
}
