package mchorse.bbs_mod.ui.film.path;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.FilmAnchorSampler;
import mchorse.bbs_mod.film.FilmModifierPlayback;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.film.replays.runtime.ActorHold;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.forms.path.PathPoints;
import mchorse.bbs_mod.forms.path.PathTrail;
import mchorse.bbs_mod.modifiers.constraint.ConstraintModifier;
import mchorse.bbs_mod.modifiers.constraint.ConstraintRequest;
import mchorse.bbs_mod.modifiers.constraint.FollowPathModifier;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.types.color.ReplayChoice;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import net.minecraft.client.MinecraftClient;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Between the movement of an actor and a path: a path where it goes, or the movement that following one gives it. */
public final class ReplayPathActions
{
    /** How long going along a whole path takes at first, in ticks. */
    public static final int DURATION = 60;

    private static final String ANCHOR = "anchor";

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

    /** The constraints that take a replay along a path at some moment, on its form and in the film. */
    private static List<FollowPathModifier> getConstraints(Replay replay)
    {
        List<Modifier> all = new ArrayList<>(replay.contextModifiers.getAllTyped());
        List<FollowPathModifier> found = new ArrayList<>();

        if (replay.form.get() != null)
        {
            all.addAll(replay.form.get().modifiers.getAllTyped());
        }

        for (Modifier modifier : all)
        {
            if (modifier instanceof FollowPathModifier path && path.isOnForm() && (!path.targetReplay.get().isEmpty() || getChannel(replay, path, ConstraintModifier.TARGET_REPLAY) != null))
            {
                found.add(path);
            }
        }

        return found;
    }

    private static KeyframeChannel<?> getChannel(Replay replay, Modifier modifier, String param)
    {
        KeyframeChannel<?> channel = replay.modifierKeyframes.get(ModifierKeyframePaths.path(modifier.instanceId.get(), param));

        return channel == null || channel.isEmpty() ? null : channel;
    }

    /** Whether something takes a replay along a path. */
    public static boolean isFollower(Replay replay)
    {
        return !getConstraints(replay).isEmpty();
    }

    /** The tracks that say where a replay is while it goes along a path. */
    private static List<KeyframeChannel<?>> getTracks(Film film, Replay replay, List<FollowPathModifier> constraints)
    {
        List<KeyframeChannel<?>> tracks = new ArrayList<>();

        tracks.add(replay.properties.properties.get(ANCHOR));

        for (FollowPathModifier constraint : constraints)
        {
            for (String param : ModifierRegistry.INSTANCE.get(constraint.getType()).getAnimatableParams())
            {
                tracks.add(getChannel(replay, constraint, param));
            }

            tracks.addAll(getPathTracks(film, replay, constraint));
        }

        /* With less than all of its influence, or without following the direction, a part of its own movement is seen */
        tracks.addAll(List.of(replay.keyframes.x, replay.keyframes.y, replay.keyframes.z, replay.keyframes.bodyYaw));

        tracks.removeIf((track) -> track == null || track.isEmpty());

        return tracks;
    }

    /** What moves the paths of a constraint, or their points: who follows one goes with it, also once it is at the end of it. */
    private static List<KeyframeChannel<?>> getPathTracks(Film film, Replay replay, FollowPathModifier constraint)
    {
        KeyframeChannel<?> targets = getChannel(replay, constraint, ConstraintModifier.TARGET_REPLAY);
        Set<String> uids = new HashSet<>(Set.of(constraint.targetReplay.get()));
        List<KeyframeChannel<?>> tracks = new ArrayList<>();

        if (targets != null)
        {
            targets.getKeyframes().forEach((keyframe) -> uids.add(String.valueOf(keyframe.getValue())));
        }

        for (String uid : uids)
        {
            Replay path = ReplayChoice.find(film, uid);

            if (path != null)
            {
                tracks.addAll(List.of(path.keyframes.x, path.keyframes.y, path.keyframes.z, path.keyframes.bodyYaw));
                path.properties.properties.values().forEach(tracks::add);
            }
        }

        /* What has one keyframe is always the same */
        tracks.removeIf((track) -> track.getKeyframes().size() < 2);

        return tracks;
    }

    /** What an actor does up to where the path takes it. The constraints that go after that stay on it, and they would do it twice. */
    private static List<ConstraintRequest> getBaked(List<ConstraintRequest> requests, List<FollowPathModifier> constraints)
    {
        int count = 0;

        for (int i = 0; i < requests.size(); i++)
        {
            String id = requests.get(i).source().instanceId.get();

            if (constraints.stream().anyMatch((constraint) -> constraint.instanceId.get().equals(id)))
            {
                count = i + 1;
            }
        }

        return requests.subList(0, count);
    }

    /** Gives an actor keyframes of its own for where the path takes it, and lets the path go. Only its place and its yaw can be kept. */
    public static void bake(Film film, Replay replay)
    {
        KeyframeChannel<?> anchors = replay.properties.properties.get(ANCHOR);
        List<FollowPathModifier> constraints = getConstraints(replay);
        Form form = replay.form.get();
        Form posed = FormUtils.copy(form);
        float from = Float.MAX_VALUE;
        float to = 0F;

        for (KeyframeChannel<?> track : getTracks(film, replay, constraints))
        {
            from = Math.min(from, track.get(0).getTick());
            to = Math.max(to, track.get(track.getKeyframes().size() - 1).getTick());
        }

        int first = from == Float.MAX_VALUE ? 0 : (int) Math.floor(from);
        List<Matrix4f> matrices = new ArrayList<>();
        List<Vector3d> origins = new ArrayList<>();
        int owner = film.replays.getList().indexOf(replay);

        for (int tick = first; tick <= Math.max(first, Math.ceil(to)); tick++)
        {
            FilmAnchorSampler source = new FilmAnchorSampler(film, tick, MinecraftClient.getInstance().world, owner);
            Matrix4f still = new Matrix4f().rotateY(MathUtils.toRad((float) -replay.keyframes.bodyYaw.interpolate(tick)));

            /* Its values and its modifiers at that tick, on a copy that nobody sees */
            FilmModifierPlayback.applyProperties(replay, posed, tick);
            FilmModifierPlayback.apply(posed, replay, tick);

            ActorHold hold = posed.getHold();

            matrices.add(AnchorResolver.resolve(source, new ActorHold(hold.anchor().copy(), getBaked(hold.constraints(), constraints)), still).matrix());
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

            form.anchor.setDirect(new Anchor());

            for (FollowPathModifier constraint : constraints)
            {
                target.modifierKeyframes.removeChannelsForInstance(constraint.instanceId.get());
                target.contextModifiers.removeModifier(constraint);
                form.modifiers.removeModifier(constraint);
            }
        });
    }
}
