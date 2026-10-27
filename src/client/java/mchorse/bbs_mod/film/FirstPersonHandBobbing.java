package mchorse.bbs_mod.film;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.film.replays.runtime.HandBobbingTimeline;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.ui.film.controller.FilmEditorController;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

import java.util.List;
import java.util.Map;

/** Applies replay locomotion to the common vanilla/Iris hand pass, independently of the camera. */
public final class FirstPersonHandBobbing
{
    public record Sample(Replay replay, int tick, float transition, IEntity entity)
    {}

    private FirstPersonHandBobbing()
    {}

    public static Sample findCamera(float transition)
    {
        MinecraftClient client = MinecraftClient.getInstance();

        return Films.getActiveEditor() == null && client.options.getBobView().getValue()
            && !BBSRendering.isIrisShadowPass()
            ? find(client.player, transition) : null;
    }

    public static Sample find(ClientPlayerEntity player, float transition)
    {
        MinecraftClient client = MinecraftClient.getInstance();

        if (player == null || client.getCameraEntity() != player || !client.options.getPerspective().isFirstPerson())
        {
            return null;
        }

        BaseFilmController editor = Films.getActiveEditor();
        Sample sample = find(editor, player, transition);

        if (sample != null)
        {
            return sample;
        }

        for (BaseFilmController controller : BBSModClient.getFilms().getControllers())
        {
            sample = find(controller, player, transition);

            if (sample != null)
            {
                return sample;
            }
        }

        return null;
    }

    private static Sample find(BaseFilmController controller, ClientPlayerEntity player, float transition)
    {
        if (controller == null || (controller instanceof FilmEditorController editor
            && editor.controller.getPovMode() != UIFilmController.CAMERA_MODE_FIRST_PERSON))
        {
            return null;
        }

        Map<String, Integer> actors = controller.getActors();

        if (actors == null)
        {
            return null;
        }

        List<Replay> replays = controller.film.replays.getList();

        for (int i = 0; i < replays.size(); i++)
        {
            Replay replay = replays.get(i);
            Integer id = actors.get(replay.getId());
            IEntity entity = controller.getEntities().get(i);

            if (replay.enabled.get() && replay.fp.get() && id != null && id == player.getId() && entity != null)
            {
                int tick = controller.getTick();

                if (controller instanceof FilmEditorController editor && editor.controller.panel.getRunner().isRunning())
                {
                    tick += 1;
                }

                return new Sample(replay, replay.getTick(tick), controller.getTransition(entity, transition), entity);
            }
        }

        return null;
    }

    public static void apply(Sample sample, MatrixStack matrices)
    {
        HandBobbingTimeline.Frame previous = frame(sample.replay(), sample.tick() - 1);
        HandBobbingTimeline.Frame current = frame(sample.replay(), sample.tick());
        HandBobbingTimeline.Transform transform = HandBobbingTimeline.transform(previous, current, sample.transition(),
            BBSSettings.replayFpBobbingIntensity.get(), BBSSettings.replayFpBobbingFrequency.get());

        matrices.translate(transform.x(), transform.y(), 0F);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(transform.roll()));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(transform.pitch()));
    }

    private static HandBobbingTimeline.Frame frame(Replay replay, int tick)
    {
        HandBobbingTimeline.Frame recorded = replay.keyframes.getHandBobbing(Math.max(0, tick));

        return recorded == null ? replay.getHandBobbing().sample(tick, index -> motion(replay.keyframes, index)) : recorded;
    }

    private static HandBobbingTimeline.Motion motion(ReplayKeyframes keyframes, int tick)
    {
        double x = keyframes.x.interpolate(tick);
        double z = keyframes.z.interpolate(tick);
        double speed = keyframes.vX.isEmpty() && keyframes.vZ.isEmpty()
            ? Math.hypot(x - keyframes.x.interpolate(tick - 1), z - keyframes.z.interpolate(tick - 1))
            : Math.hypot(keyframes.vX.interpolate(tick), keyframes.vZ.interpolate(tick));
        boolean walking = keyframes.grounded.interpolate(tick, 1D) > 0D;

        for (String action : List.of("swimming", "crawling", "elytra", "sleeping", "dying", "riding", "creative_flying", "riptide"))
        {
            if (keyframes.get("action_" + action) instanceof KeyframeChannel<?> channel
                && channel.interpolate(tick) instanceof Number value && value.doubleValue() > 0D)
            {
                walking = false;
            }
        }

        return new HandBobbingTimeline.Motion(x, z, speed, walking,
            discontinuous(keyframes.x, tick) || discontinuous(keyframes.z, tick));
    }

    private static boolean discontinuous(KeyframeChannel<Double> channel, int tick)
    {
        KeyframeSegment<Double> segment = channel.findSegment(tick - 1);

        return segment != null && (segment.a.getInterpolation().has(Interpolations.CONST)
            || segment.a.getInterpolation().has(Interpolations.STEP));
    }
}
