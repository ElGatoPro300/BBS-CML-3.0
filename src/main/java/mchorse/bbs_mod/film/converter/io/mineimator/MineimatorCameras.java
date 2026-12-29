package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.camera.clips.overwrite.KeyframeClip;
import mchorse.bbs_mod.camera.values.ValueChannels;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorEffects;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorNode;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProject;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorRecording;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorScene;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorTimeline;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorView;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Stream;

/** The cameras of a project as clips: one for each stretch that a camera is the one that is seen. */
final class MineimatorCameras
{
    private static final Link EFFECTS = Link.bbs("effects");

    /** The place of the turn in the recording of a view. */
    private static final int YAW = 3;

    private final MineimatorProject project;
    /** The last one of the project that is shown is the one that is seen. */
    private final List<MineimatorView> views = new ArrayList<>();
    /** The view of each frame, or {@code null}. */
    private final List<MineimatorView> seen = new ArrayList<>();

    MineimatorCameras(MineimatorScene scene)
    {
        this.project = scene.getProject();

        for (MineimatorTimeline timeline : this.project.timelines())
        {
            MineimatorNode node = scene.get(timeline.id());

            if (timeline.is("camera") && scene.getNodes().contains(node))
            {
                this.views.add(new MineimatorView(node, this.project));
            }
        }
    }

    /** A camera, whichever it is, or {@code null}. */
    MineimatorNode getNode()
    {
        return this.views.isEmpty() ? null : this.views.get(0).getNode();
    }

    /** Where the one that is seen looks at in the last frame, in degrees, or {@code null}. */
    Double getYaw()
    {
        MineimatorView view = this.seen.isEmpty() ? null : this.seen.get(this.seen.size() - 1);

        return view == null ? null : view.getRecording().getLast()[YAW];
    }

    void record()
    {
        MineimatorView seen = null;

        for (MineimatorView view : this.views)
        {
            view.record(this.seen.size() / this.project.tempo());
            seen = view.getNode().isShown() ? view : seen;
        }

        this.seen.add(seen);
    }

    /** @param origin what is added to the place of everything */
    void write(Film film, Vector3d origin)
    {
        int from = 0;

        for (int i = 1; i <= this.seen.size(); i++)
        {
            if (i < this.seen.size() && this.seen.get(i) == this.seen.get(from))
            {
                continue;
            }

            if (this.seen.get(from) != null)
            {
                film.camera.addClip(this.createClip(this.seen.get(from), from, i, origin));
                this.writeEffects(film, this.seen.get(from), from, i);
            }

            from = i;
        }
    }

    private KeyframeClip createClip(MineimatorView view, int from, int to, Vector3d origin)
    {
        KeyframeClip clip = new KeyframeClip();
        List<MineimatorRecording.Key> keys = view.getRecording().getKeys(from, to - 1);
        double[] offset = {origin.x, origin.y, origin.z, 0D, 0D, 0D, 0D};

        this.place(clip, view, from, to);

        for (int i = 0; i < offset.length; i++)
        {
            int index = i;

            this.write(clip.channels[i], keys, from, (value) -> value[index] + offset[index]);
        }

        return clip;
    }

    private void place(Clip clip, MineimatorView view, int from, int to)
    {
        int tick = Math.round(this.project.toTick(from));

        clip.tick.set(tick);
        clip.duration.set(Math.max(1, Math.round(this.project.toTick(to)) - tick));
        clip.title.set(view.getNode().timeline.name());
    }

    /** Writes the keyframes of a clip that starts at a frame. */
    private <T> void write(KeyframeChannel<T> channel, List<MineimatorRecording.Key> keys, int from, Function<double[], T> create)
    {
        float shift = this.project.toTick(from) - Math.round(this.project.toTick(from));

        MineimatorTracks.write(channel, this.project, keys, create);

        /* A clip starts at a whole tick, and a frame may not */
        for (int i = 0; shift != 0F && i < channel.getKeyframes().size(); i++)
        {
            channel.get(i).setTick(channel.get(i).getTick() + shift);
        }
    }

    /** Adds the effects of a camera over its clip, if it has any in that stretch. */
    private void writeEffects(Film film, MineimatorView view, int from, int to)
    {
        Map<String, List<MineimatorRecording.Key>> tracks = new LinkedHashMap<>();

        for (MineimatorEffects.Track track : view.getEffects().getTracks(from, to - 1))
        {
            tracks.put(track.id(), track.recording().getKeys(from, to - 1));
        }

        if (tracks.isEmpty())
        {
            return;
        }

        /* The client has a class of its own for it */
        EffectsClip clip = (EffectsClip) BBSMod.getFactoryCameraClips().create(EFFECTS);
        Map<String, List<MineimatorRecording.Key>> colors = new LinkedHashMap<>();

        for (MineimatorEffects.Track track : view.getEffects().getColors(from, to - 1))
        {
            colors.put(track.id(), track.recording().getKeys(from, to - 1));
        }

        boolean animated = Stream.concat(colors.values().stream(), tracks.values().stream()).anyMatch((keys) -> keys.size() > 1);
        ValueChannels channels = animated ? clip.channels : clip.staticValues;

        this.place(clip, view, from, to);
        clip.animated.set(animated);
        tracks.forEach((id, keys) -> this.write(channels.addChannel(id), keys, from, (value) -> value[0]));

        colors.forEach((id, keys) -> this.write(channels.addChannel(id, KeyframeFactories.COLOR), keys, from, (value) -> MineimatorTracks.createColor(value, 0)));

        clip.layer.set(1);
        clip.layer.set(film.camera.findFreeLayer(clip));
        film.camera.addClip(clip);
    }
}
