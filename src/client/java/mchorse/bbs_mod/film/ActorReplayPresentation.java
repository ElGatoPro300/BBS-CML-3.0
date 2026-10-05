package mchorse.bbs_mod.film;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.utils.interps.Lerps;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;

import io.netty.util.collection.IntObjectMap;

/** Loaded films use their normal replay sample; unbound actors retain vanilla network rendering. */
public final class ActorReplayPresentation
{
    public record Sample(Replay replay, IEntity entity, IntObjectMap<IEntity> entities, float transition)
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
        if (UIScreen.getCurrentMenu() instanceof UIDashboard dashboard
            && dashboard.getPanels().panel instanceof UIFilmPanel panel
            && panel.getController().editorController != null)
        {
            Sample sample = panel.getController().editorController.getActorSample(actor, transition);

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

    public static boolean render(ActorEntity actor, MatrixStack matrices, VertexConsumerProvider consumers, float transition)
    {
        Sample sample = find(actor, transition);

        if (sample == null)
        {
            return false;
        }

        Camera camera = MinecraftClient.getInstance().gameRenderer.getCamera();
        Vec3d position = camera.getPos();
        int hurtTime = sample.entity().getHurtTimer();

        matrices.push();

        try
        {
            sample.entity().setHurtTimer(Math.max(hurtTime, actor.hurtTime));
            /* Undo the dispatcher translation before using the shared replay render pipeline. */
            matrices.translate(
                position.x - Lerps.lerp(actor.lastRenderX, actor.getX(), transition),
                position.y - Lerps.lerp(actor.lastRenderY, actor.getY(), transition),
                position.z - Lerps.lerp(actor.lastRenderZ, actor.getZ(), transition));

            BaseFilmController.renderEntity(FilmControllerContext.instance
                .setup(sample.entities(), sample.entity(), sample.replay(), camera, matrices, consumers, sample.transition())
                .relative(sample.replay().relative.get())
                .shadow(sample.replay().shadow.get(), sample.replay().shadowSize.get())
                .nameTag(sample.replay().nameTag.get()));
        }
        finally
        {
            sample.entity().setHurtTimer(hurtTime);
            matrices.pop();
        }

        return true;
    }
}
