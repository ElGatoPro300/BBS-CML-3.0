package mchorse.bbs_mod.ui.film.path;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.FilmAnchorSampler;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.film.replays.runtime.ActorHold;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver;
import mchorse.bbs_mod.film.replays.runtime.PathFollowers;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.forms.path.PathPoints;
import mchorse.bbs_mod.forms.path.PathTrail;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import net.minecraft.client.MinecraftClient;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/** Between the movement of an actor and a path: a path where it goes, or the movement that following one gives it. */
public final class ReplayPathActions
{
    /** How long going along a whole path takes at first, in ticks. */
    private static final int DURATION = 60;

    private ReplayPathActions()
    {}

    /** Whether a replay goes somewhere by its own keyframes. */
    public static boolean canMakePath(Replay replay)
    {
        return !replay.isGroup.get() && getPlaces(replay.keyframes).size() > 1;
    }

    /** @return the form of a path through where the replay goes, or null when it does not move */
    public static PathForm createPath(Replay replay)
    {
        PathPoints points = PathTrail.create(getPlaces(replay.keyframes));

        if (points == null)
        {
            return null;
        }

        PathForm form = new PathForm();

        form.points.set(points);

        return form;
    }

    private static List<Vector3d> getPlaces(ReplayKeyframes keyframes)
    {
        TreeSet<Float> ticks = new TreeSet<>();
        List<Vector3d> places = new ArrayList<>();

        for (KeyframeChannel<Double> channel : List.of(keyframes.x, keyframes.y, keyframes.z))
        {
            channel.getKeyframes().forEach((keyframe) -> ticks.add(keyframe.getTick()));
        }

        for (float tick : ticks)
        {
            places.add(new Vector3d(keyframes.x.interpolate(tick), keyframes.y.interpolate(tick), keyframes.z.interpolate(tick)));
        }

        return places;
    }

    /** Makes an actor that is anchored to a path go along all of it, from a tick on. */
    public static void go(Replay replay, float tick)
    {
        KeyframeChannel<Float> progress = getProgress(replay);

        if (progress != null)
        {
            BaseValue.edit(progress, IValueListener.FLAG_UNMERGEABLE, (channel) ->
            {
                channel.insert(tick, 0F, false);
                channel.insert(tick + DURATION, 1F, false);
            });
        }
    }

    public static boolean hasProgress(Replay replay)
    {
        KeyframeChannel<?> channel = replay.properties.properties.get(PathFollowers.PROGRESS);

        return channel != null && !channel.isEmpty();
    }

    @SuppressWarnings("unchecked")
    private static KeyframeChannel<Float> getProgress(Replay replay)
    {
        KeyframeChannel<?> channel = replay.properties.getOrCreate(replay.form.get(), PathFollowers.PROGRESS);

        return channel != null && channel.getFactory() == KeyframeFactories.FLOAT ? (KeyframeChannel<Float>) channel : null;
    }

    /** Gives an actor keyframes of its own for where the path takes it, and lets the path go. Only its place and its yaw can be kept. */
    public static void bake(Film film, Replay replay)
    {
        KeyframeChannel<?> anchors = replay.properties.properties.get(PathFollowers.ANCHOR);
        KeyframeChannel<?> progress = replay.properties.properties.get(PathFollowers.PROGRESS);
        Form form = replay.form.get();
        float from = Math.min(getStart(anchors), getStart(progress));
        float to = Math.max(getEnd(anchors), getEnd(progress));
        int first = from == Float.MAX_VALUE ? 0 : (int) Math.floor(from);
        List<Matrix4f> matrices = new ArrayList<>();
        List<Vector3d> origins = new ArrayList<>();
        int owner = film.replays.getList().indexOf(replay);

        for (int tick = first; tick <= Math.max(first, Math.ceil(to)); tick++)
        {
            FilmAnchorSampler source = new FilmAnchorSampler(film, tick, MinecraftClient.getInstance().world, owner);
            Matrix4f still = new Matrix4f().rotateY(MathUtils.toRad((float) -replay.keyframes.bodyYaw.interpolate(tick)));
            Object anchor = anchors == null || anchors.isEmpty() ? form.anchor.getOriginalValue() : anchors.interpolate(tick);
            Object along = progress == null || progress.isEmpty() ? form.pathProgress.getOriginalValue() : progress.interpolate(tick);

            matrices.add(AnchorResolver.resolve(source, new ActorHold(((Anchor) anchor).copy(), (Float) along), still).matrix());
            origins.add(source.origin());
        }

        BaseValue.edit(replay, IValueListener.FLAG_UNMERGEABLE, (target) ->
        {
            double last = target.keyframes.bodyYaw.interpolate(first);

            for (KeyframeChannel<Double> channel : List.of(target.keyframes.x, target.keyframes.y, target.keyframes.z, target.keyframes.yaw, target.keyframes.headYaw, target.keyframes.bodyYaw))
            {
                channel.removeAll(false);
            }

            for (int i = 0; i < matrices.size(); i++)
            {
                Matrix4f matrix = matrices.get(i);
                Vector3d place = origins.get(i).add(matrix.getTranslation(new Vector3f()));
                Vector3f front = matrix.transformDirection(new Vector3f(0F, 0F, 1F));
                double yaw = Math.toDegrees(-Math.atan2(front.x, front.z));

                /* The shortest way from the last one, so it does not spin around when it crosses the half turn */
                yaw = last + Math.IEEEremainder(yaw - last, 360D);
                last = yaw;

                target.keyframes.x.insert(first + i, place.x, false);
                target.keyframes.y.insert(first + i, place.y, false);
                target.keyframes.z.insert(first + i, place.z, false);
                target.keyframes.yaw.insert(first + i, yaw, false);
                target.keyframes.headYaw.insert(first + i, yaw, false);
                target.keyframes.bodyYaw.insert(first + i, yaw, false);
            }

            if (anchors != null)
            {
                anchors.removeAll(false);
            }

            if (progress != null)
            {
                progress.removeAll(false);
            }

            form.anchor.setDirect(new Anchor());
        });
    }

    private static float getStart(KeyframeChannel<?> channel)
    {
        return channel == null || channel.isEmpty() ? Float.MAX_VALUE : channel.getKeyframes().get(0).getTick();
    }

    private static float getEnd(KeyframeChannel<?> channel)
    {
        List<? extends Keyframe<?>> keyframes = channel == null ? List.of() : channel.getKeyframes();

        return keyframes.isEmpty() ? 0F : keyframes.get(keyframes.size() - 1).getTick();
    }
}
