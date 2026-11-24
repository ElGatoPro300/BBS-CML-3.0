package mchorse.bbs_mod.film;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.render.DeferredWorldDraws;
import mchorse.bbs_mod.client.render.MultiBufferSource;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.graphics.WorldRenderScope;
import mchorse.bbs_mod.utils.interps.Lerps;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

import com.mojang.blaze3d.vertex.PoseStack;

import io.netty.util.collection.IntObjectMap;

/** Loaded films use their normal replay sample; unbound actors retain vanilla network rendering. */
public final class ActorReplayPresentation
{
    public record Sample(Replay replay, IEntity entity, IntObjectMap<IEntity> entities, float transition, float tick)
    {}

    private ActorReplayPresentation()
    {}

    public static Sample find(ActorEntity actor, float transition)
    {
        if (!actor.isAlive() || actor.isRemoved())
        {
            return null;
        }

        /* A cached editor survives closing its screen; only the visible editor owns the preview clock. */
        BaseFilmController editor = Films.getActiveEditor();

        if (editor != null)
        {
            Sample sample = editor.getActorSample(actor, transition);

            if (sample != null)
            {
                return sample;
            }
        }

        for (BaseFilmController controller : BBSModClient.getFilms().getControllers())
        {
            Sample sample = controller.getActorSample(actor, transition);

            if (sample != null)
            {
                return sample;
            }
        }

        return null;
    }

    public static boolean render(ActorEntity actor, PoseStack matrices, MultiBufferSource consumers, float transition)
    {
        Sample sample = find(actor, transition);

        if (sample == null)
        {
            return false;
        }

        PovPlaybackFrame pov = PovPlaybackFrame.current(transition);

        if (pov != null && pov.hides(sample.replay()) && !BBSRendering.isIrisShadowPass())
        {
            return true;
        }

        /* Replays draw immediately, which must happen inside the main pass since 26.2. */
        DeferredWorldDraws.run(matrices, (stack) -> renderSample(actor, sample, stack, consumers, transition));

        return true;
    }

    private static void renderSample(ActorEntity actor, Sample sample, PoseStack stack, MultiBufferSource consumers, float transition)
    {
        try (WorldRenderScope scope = new WorldRenderScope())
        {
            Camera camera = Minecraft.getInstance().gameRenderer.mainCamera();
            Vec3 position = camera.position();
            int hurtTime = sample.entity().getHurtTimer();
            boolean flash = BBSSettings.replayActorDamageFlash.get();
            boolean animate = BBSSettings.replayActorDamageAnimation.get();
            boolean live = actor.hurtTime > 0 && (flash || animate);
            boolean liveOnly = live && hurtTime <= 0;
            StubEntity stub = sample.entity() instanceof StubEntity entity ? entity : null;

            stack.pushPose();

            try
            {
                /* Keyframed damage always applies; a live hit is gated by the settings */
                sample.entity().setHurtTimer(live ? Math.max(hurtTime, actor.hurtTime) : hurtTime);

                if (stub != null)
                {
                    stub.setLiveHurtAnimationSuppressed(liveOnly && !animate);
                }

                /* Undo the dispatcher translation before using the shared replay render pipeline. */
                stack.translate(
                    position.x - Lerps.lerp(actor.xo, actor.getX(), transition),
                    position.y - Lerps.lerp(actor.yo, actor.getY(), transition),
                    position.z - Lerps.lerp(actor.zo, actor.getZ(), transition));

                BaseFilmController.renderEntity(FilmControllerContext.instance
                    .setup(sample.entities(), sample.entity(), sample.replay(), camera, stack, consumers, sample.transition())
                    .stepTick(sample.tick())
                    .relative(sample.replay().isCameraRelative())
                    .hurtOverlay(!liveOnly || flash)
                    .shadow(sample.replay().shadow.get(), sample.replay().shadowSize.get())
                    .nameTag(sample.replay().nameTag.get()));
            }
            finally
            {
                sample.entity().setHurtTimer(hurtTime);

                if (stub != null)
                {
                    stub.setLiveHurtAnimationSuppressed(false);
                }

                stack.popPose();
            }

        }
    }
}
