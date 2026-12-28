package mchorse.bbs_mod.film.project;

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
    /** The bones that have keyframes. */
    private final Set<String> bones;
    /** Whether the object itself has keyframes, besides its bones. */
    private final boolean whole;
    /** What the model of this mod for a person needs, or {@code null}. */
    private final MineimatorSkeleton.Stand stand;

    private MineimatorFramesFile(Replay source, Set<String> bones, boolean whole, MineimatorSkeleton.Stand stand)
    {
        this.source = source;
        this.bones = bones;
        this.whole = whole;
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
        MineimatorSkeleton.Stand stand = model == null ? MineimatorHumans.createStand() : null;
        MineimatorRig rig = model == null ? MineimatorHumans.createRig(slim) : MineimatorRig.read(Files.readString(model));
        MineimatorFrames frames = MineimatorFrames.read(Files.readString(file), rig, model == null ? null : model.getFileName().toString(), slim, getPart(stand, bone));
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

            Set<String> bones = stand == null ? frames.parts() : Set.copyOf(frames.parts().stream().map(stand.names()::get).toList());

            return new MineimatorFramesFile(replays.get(0), bones, frames.whole(), stand);
        }
        finally
        {
            FilmProjectArchive.deleteStage(stage);
        }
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
        ModelForm from = (ModelForm) this.source.form.get();
        String path = FormUtils.getPath(form);

        for (String bone : this.bones)
        {
            KeyframeChannel<PoseTransform> channel = this.getChannel(PerLimbService.toPoseBoneKey("", bone));
            PoseTransform still = from.pose.get().transforms.getOrDefault(bone, new PoseTransform());

            if (channel == null)
            {
                /* It does not move, but it is somewhere */
                PoseTransform place = (PoseTransform) still.copy();

                place.pivot.zero();
                place.fix = 0F;
                channel = createStill(KeyframeFactories.POSE_TRANSFORM, place);
            }

            KeyframeChannel<PoseTransform> target = replay.properties.registerChannel(PerLimbService.toPoseBoneKey(path, bone), KeyframeFactories.POSE_TRANSFORM);
            PoseTransform own = form.pose.get().transforms.getOrDefault(bone, new PoseTransform());

            paste(channel, target, tick, (transform) ->
            {
                if (this.stand != null)
                {
                    /* Its joints are somewhere else, and the animations of the game would be added */
                    transform.pivot.set(still.pivot).sub(own.pivot);
                    transform.fix = 1F - own.fix;
                }
            });
        }

        if (this.whole)
        {
            this.pasteObject(replay, from, form, tick);
        }
    }

    @SuppressWarnings("unchecked")
    private void pasteObject(Replay replay, ModelForm from, ModelForm form, float tick)
    {
        KeyframeChannel<Transform> place = this.getChannel(TRANSFORM);

        if (place == null)
        {
            place = createStill(KeyframeFactories.TRANSFORM, from.transform.get());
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
            KeyframeChannel<Object> channel = this.getChannel(look);
            BaseValueBasic<Object> still = (BaseValueBasic<Object>) from.get(look);
            KeyframeChannel<Object> target = replay.properties.getOrCreate(replay.form.get(), FormUtils.getPropertyPath(form.get(look)));

            if (channel == null && (!target.isEmpty() || !still.get().equals(((BaseValueBasic<?>) form.get(look)).get())))
            {
                channel = createStill(target.getFactory(), still.get());
            }

            if (channel != null)
            {
                paste(channel, target, tick, (value) -> {});
            }
        }
    }

    /** A track of the file, or {@code null} when that does not change. */
    @SuppressWarnings("unchecked")
    private <T> KeyframeChannel<T> getChannel(String id)
    {
        KeyframeChannel<T> channel = this.source.properties.properties.get(id);

        return channel == null || channel.isEmpty() ? null : channel;
    }

    private static <T> KeyframeChannel<T> createStill(IKeyframeFactory<T> factory, T value)
    {
        KeyframeChannel<T> channel = new KeyframeChannel<>("", factory);

        channel.insert(0F, value);

        return channel;
    }

    /** @param change what every value needs to be of the other model */
    private static <T> void paste(KeyframeChannel<T> from, KeyframeChannel<T> to, float tick, Consumer<T> change)
    {
        for (Keyframe<T> keyframe : from.getKeyframes())
        {
            T value = from.getFactory().copy(keyframe.getValue());

            change.accept(value);

            Keyframe<T> pasted = to.get(to.insert(tick + keyframe.getTick(), value));

            pasted.copyOverExtra(keyframe);
        }
    }
}
