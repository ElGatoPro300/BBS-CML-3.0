package mchorse.bbs_mod.film.project;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorCycle;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorEasing;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorFrames;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorHumans;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorSkeleton;
import mchorse.bbs_mod.film.converter.io.mineimator.MineimatorAssets;
import mchorse.bbs_mod.film.converter.io.mineimator.MineimatorFilmBuilder;
import mchorse.bbs_mod.film.converter.io.mineimator.MineimatorReport;
import mchorse.bbs_mod.film.replays.PerLimbService;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.models.mineimator.MineimatorRig;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Vector3d;
import org.joml.Vector3f;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** Keyframes of Mine-imator that were saved by themselves, as tracks of a replay of this mod. */
public final class MineimatorFramesFile
{
    public static final String EXTENSION = ".miframes";

    private static final String TRANSFORM = "transform";
    /** What the whole object has besides its place. */
    private static final List<String> LOOKS = List.of("visible", "color");

    /** The replay that moves as the file says. */
    private final Replay source;
    /** The bones that have keyframes, with the tick of the first one; {@code ""} is the object itself. */
    private final Map<String, Float> starts;
    /** How the last keyframe of each one goes to what comes after it. */
    private final Map<String, MineimatorEasing> ends;
    private final float length;
    /** What the model of this mod for a person needs, or {@code null}. */
    private final MineimatorSkeleton.Stand stand;

    private MineimatorFramesFile(Replay source, Map<String, Float> starts, Map<String, MineimatorEasing> ends, float length, MineimatorSkeleton.Stand stand)
    {
        this.source = source;
        this.starts = starts;
        this.ends = ends;
        this.length = length;
        this.stand = stand;
    }

    /**
     * @param model the file of the model of the replay, or {@code null} for a person
     * @param slim whether the person has thin arms
     * @param bone what the keyframes of only one object are put on, or {@code ""} for the whole model
     * @throws IllegalArgumentException with the reason when the file cannot be read
     */
    public static MineimatorFramesFile read(Path file, Path model, boolean slim, String bone) throws IOException
    {
        MineimatorSkeleton.Stand stand = createStand(model);

        return create(MineimatorFrames.read(Files.readString(file), createRig(model, slim), getName(model), slim, getPart(stand, bone)), model, stand);
    }

    /**
     * Reads one of the cycles that come with Mine-imator.
     *
     * @see #read
     */
    public static MineimatorFramesFile readCycle(String text, Path model, boolean slim) throws IOException
    {
        return create(MineimatorFrames.readCycle(text, createRig(model, slim), getName(model), slim), model, createStand(model));
    }

    private static MineimatorSkeleton.Stand createStand(Path model)
    {
        return model == null ? MineimatorHumans.createStand() : null;
    }

    private static MineimatorRig createRig(Path model, boolean slim) throws IOException
    {
        return model == null ? MineimatorHumans.createRig(slim) : MineimatorRig.read(Files.readString(model));
    }

    private static String getName(Path model)
    {
        return model == null ? null : model.getFileName().toString();
    }

    private static MineimatorFramesFile create(MineimatorFrames frames, Path model, MineimatorSkeleton.Stand stand) throws IOException
    {
        Path stage = Files.createTempDirectory("bbs-project-");

        try
        {
            /* Only the movement is taken, so the copies that it makes are not kept */
            MineimatorReport report = new MineimatorReport();
            Path folder = model == null ? stage : model.toAbsolutePath().getParent();
            MineimatorAssets assets = new MineimatorAssets(frames.project(), folder, Files.createDirectories(stage.resolve("assets")), report);
            List<Replay> replays = new MineimatorFilmBuilder(frames.project(), assets, report, new Vector3d()).build().replays.getList();

            if (replays.isEmpty())
            {
                throw new IllegalArgumentException("invalid_source");
            }

            return new MineimatorFramesFile(replays.get(0), rename(frames.starts(), stand), rename(frames.getEnds(), stand), frames.length(), stand);
        }
        finally
        {
            FilmProjectArchive.deleteStage(stage);
        }
    }

    /** From the names of the parts to the ones of the bones. */
    private static <T> Map<String, T> rename(Map<String, T> parts, MineimatorSkeleton.Stand stand)
    {
        Map<String, T> bones = new LinkedHashMap<>();

        parts.forEach((part, value) -> bones.put(stand == null ? part : stand.names().getOrDefault(part, ""), value));

        return bones;
    }

    private static String getPart(MineimatorSkeleton.Stand stand, String bone)
    {
        if (stand == null)
        {
            return bone;
        }

        for (Map.Entry<String, String> entry : stand.names().entrySet())
        {
            if (entry.getValue().equals(bone) || bone.equals(stand.drawn().get(entry.getValue())))
            {
                return entry.getKey();
            }
        }

        return "";
    }

    /**
     * Puts the keyframes on a model.
     *
     * @param form a model of the replay
     * @param tick where the first one goes
     */
    public void paste(Replay replay, ModelForm form, float tick)
    {
        String path = FormUtils.getPath(form);

        for (String bone : this.getBones())
        {
            paste(this.getBone(bone), getTarget(replay, path, bone), tick, this.createChange(form, bone));
        }

        if (this.starts.containsKey(""))
        {
            this.pasteObject(replay, (ModelForm) this.source.form.get(), form, tick);
        }
    }

    /**
     * Puts the keyframes of the bones again and again between two moments, where the pose stays the one that there is. The
     * object itself does not move: where it goes is of the person.
     *
     * @param form a model of the replay
     */
    public void repeat(Replay replay, ModelForm form, float start, float end)
    {
        MineimatorCycle cycle = new MineimatorCycle(start, end, this.length);
        String path = FormUtils.getPath(form);

        for (String bone : this.getBones())
        {
            repeat(this.getBone(bone), getTarget(replay, path, bone), cycle, this.createChange(form, bone));
        }
    }

    private static KeyframeChannel<PoseTransform> getTarget(Replay replay, String path, String bone)
    {
        return replay.properties.registerChannel(PerLimbService.toPoseBoneKey(path, bone), KeyframeFactories.POSE_TRANSFORM);
    }

    private PoseTransform getStill(String bone)
    {
        return ((ModelForm) this.source.form.get()).pose.get().transforms.getOrDefault(bone, new PoseTransform());
    }

    private KeyframeChannel<PoseTransform> getBone(String bone)
    {
        KeyframeChannel<PoseTransform> channel = this.getChannel(bone, PerLimbService.toPoseBoneKey("", bone));

        if (channel == null)
        {
            /* It does not move, but it is somewhere */
            PoseTransform place = (PoseTransform) this.getStill(bone).copy();

            place.pivot.zero();
            place.fix = 0F;
            channel = this.createStill(bone, KeyframeFactories.POSE_TRANSFORM, place);
        }

        return channel;
    }

    /** What the place of a bone needs to be of a model. */
    private Consumer<PoseTransform> createChange(ModelForm form, String bone)
    {
        PoseTransform still = this.getStill(bone);
        PoseTransform own = form.pose.get().transforms.getOrDefault(bone, new PoseTransform());

        return (transform) ->
        {
            if (this.stand != null)
            {
                /* Its joints are somewhere else, and the animations of the game would be added */
                transform.pivot.set(still.pivot).sub(own.pivot);
                transform.fix = 1F - own.fix;
            }
        };
    }

    @SuppressWarnings("unchecked")
    private void pasteObject(Replay replay, ModelForm from, ModelForm form, float tick)
    {
        KeyframeChannel<Transform> place = this.getChannel("", TRANSFORM);

        if (place == null)
        {
            place = this.createStill("", KeyframeFactories.TRANSFORM, from.transform.get());
        }

        Transform own = form.transform.get();
        /* An imported object begins where its replay is */
        Vector3f start = new Vector3f(
            this.source.keyframes.x.interpolate(0F).floatValue(),
            this.source.keyframes.y.interpolate(0F).floatValue(),
            this.source.keyframes.z.interpolate(0F).floatValue()
        );
        float scale = this.stand == null ? 1F : (float) this.stand.scale();

        paste(place, replay.properties.getOrCreate(replay.form.get(), FormUtils.getPropertyPath(form.transform)), tick, (transform) ->
        {
            transform.translate.add(start).add(own.translate);
            transform.rotate.add(own.rotate);
            transform.scale.mul(own.scale).div(scale);
        });

        for (String look : LOOKS)
        {
            KeyframeChannel<Object> channel = this.getChannel("", look);
            BaseValueBasic<Object> still = (BaseValueBasic<Object>) from.get(look);
            KeyframeChannel<Object> target = replay.properties.getOrCreate(replay.form.get(), FormUtils.getPropertyPath(form.get(look)));

            if (channel == null && (!target.isEmpty() || !still.get().equals(((BaseValueBasic<?>) form.get(look)).get())))
            {
                channel = this.createStill("", target.getFactory(), still.get());
            }

            if (channel != null)
            {
                paste(channel, target, tick, (value) -> {});
            }
        }
    }

    private Set<String> getBones()
    {
        Set<String> bones = new LinkedHashSet<>(this.starts.keySet());

        bones.remove("");

        return bones;
    }

    /**
     * A track of the file, or {@code null} when that does not change.
     *
     * @param bone what the track is of, or {@code ""} for the object itself
     */
    @SuppressWarnings("unchecked")
    private <T> KeyframeChannel<T> getChannel(String bone, String id)
    {
        KeyframeChannel<T> channel = this.source.properties.properties.get(id);

        if (channel == null || channel.isEmpty())
        {
            return null;
        }

        /* A film has it from its beginning on, and here it begins with the first keyframe */
        if (channel.get(0).getTick() < this.starts.get(bone))
        {
            channel.get(0).setTick(this.starts.get(bone));
        }

        this.ends.get(bone).apply(channel.get(channel.getKeyframes().size() - 1));

        return channel;
    }

    private <T> KeyframeChannel<T> createStill(String bone, IKeyframeFactory<T> factory, T value)
    {
        KeyframeChannel<T> channel = new KeyframeChannel<>("", factory);

        channel.insert(this.starts.get(bone), value);
        this.ends.get(bone).apply(channel.get(0));

        return channel;
    }

    /** @param change what every value needs to be of the other model */
    private static <T> void paste(KeyframeChannel<T> from, KeyframeChannel<T> to, float tick, Consumer<T> change)
    {
        for (Keyframe<T> keyframe : from.getKeyframes())
        {
            insert(keyframe, to, tick + keyframe.getTick(), change);
        }
    }

    private static <T> void insert(Keyframe<T> keyframe, KeyframeChannel<T> to, float tick, Consumer<T> change)
    {
        T value = keyframe.getFactory().copy(keyframe.getValue());

        change.accept(value);
        to.get(to.insert(tick, value)).copyOverExtra(keyframe);
    }

    private static void repeat(KeyframeChannel<PoseTransform> from, KeyframeChannel<PoseTransform> to, MineimatorCycle cycle, Consumer<PoseTransform> change)
    {
        hold(to, cycle.start());
        hold(to, cycle.end());

        for (int i = to.getKeyframes().size() - 1; i >= 0; i--)
        {
            float tick = to.get(i).getTick();

            if (tick > cycle.start() && tick < cycle.end())
            {
                to.remove(i);
            }
        }

        for (int i = 0; i < cycle.getCount(); i++)
        {
            for (Keyframe<PoseTransform> keyframe : from.getKeyframes())
            {
                float tick = cycle.place(i, keyframe.getTick());

                if (tick >= 0F)
                {
                    insert(keyframe, to, tick, change);
                }
            }
        }
    }

    /** Makes sure that there is a keyframe at a moment, with what the track has there. */
    private static void hold(KeyframeChannel<PoseTransform> channel, float tick)
    {
        Keyframe<PoseTransform> before = channel.findAtOrBefore(tick);

        if (before != null && before.getTick() == tick)
        {
            return;
        }

        PoseTransform value = channel.interpolate(tick, new PoseTransform());
        Keyframe<PoseTransform> held = channel.get(channel.insert(tick, (PoseTransform) value.copy()));

        if (before != null)
        {
            held.copyOverExtra(before);
        }
    }
}
