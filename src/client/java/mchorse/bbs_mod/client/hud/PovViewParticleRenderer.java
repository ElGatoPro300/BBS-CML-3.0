package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.pov.PovParticleRuntime;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.replays.pov.actions.PovParticleClip;
import mchorse.bbs_mod.forms.particles.VanillaParticlePreviewRenderer;
import mchorse.bbs_mod.forms.particles.VanillaParticleScope;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.platform.Cameras;
import mchorse.bbs_mod.platform.ModelViews;
import mchorse.bbs_mod.platform.ProjectionKind;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;

import org.lwjgl.opengl.GL11;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Camera-context-owned foreground particles share the native HUD surface/compositor. */
public final class PovViewParticleRenderer
{
    private final Map<PovParticleClip, PovParticleRuntime> runtimes = new IdentityHashMap<>();
    private final VanillaParticlePreviewRenderer painter = new VanillaParticlePreviewRenderer();

    public void render(PoseStack matrices, Batcher2D batcher, PovPlaybackFrame frame)
    {
        Set<PovParticleClip> active = Collections.newSetFromMap(new IdentityHashMap<>());
        if (frame.firstPerson() && (frame.clip() == null || frame.clip().actions.get()))
        {
            for (PovParticleClip clip : frame.replay().pov.actions.getClips(PovParticleClip.class))
            {
                if (!clip.space.get().equals("view") || clip.opacity(frame.tick()) <= 0F)
                {
                    continue;
                }
                active.add(clip);
                List<Particle> particles = this.runtimes.computeIfAbsent(clip, key -> new PovParticleRuntime()).sample(clip, frame.replay(), frame.entity(), frame.tick());
                clip.layout.evaluate(clip.sourceTick(frame.tick()), 1F);
                clip.layout.overlay.opacity = 1F;
                HudSurfaceRenderer.render(matrices, batcher, Link.bbs("pov_view_particles"), clip.layout, context -> this.draw(particles));
            }
        }
        this.runtimes.entrySet().removeIf(entry ->
        {
            if (!active.contains(entry.getKey()))
            {
                entry.getValue().clear();
                return true;
            }
            return false;
        });
    }

    private void draw(List<Particle> particles)
    {
        if (particles.isEmpty())
        {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        int light = LevelRenderer.getLightCoords(client.level, BlockPos.containing(Cameras.position(client.gameRenderer.getMainCamera())));
        float fov = (float) Math.max(1D, Math.min(179D, BBSModClient.getCameraController().getFOV()));
        ModelViews.pushIdentity();
        ModelViews.apply();
        try (VanillaParticleScope scope = VanillaParticleScope.lit(light, true))
        {
            ProjectionKind.SCENE.set(DepthConvention.perspective(new Matrix4f(), (float) Math.toRadians(fov), 320F / 180F, 0.05F, 100F));
            GlState.depthFunc(GL11.GL_ALWAYS);
            FormRenderingContext context = new FormRenderingContext();
            context.light = light;
            this.painter.render(particles, context, 0F);
        }
        finally
        {
            ModelViews.pop();
            ModelViews.apply();
        }
    }

}
