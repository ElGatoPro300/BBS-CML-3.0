package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.camera.clips.overwrite.KeyframeClip;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorNode;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProject;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorRecording;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorScene;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorTimeline;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorView;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;

/** The cameras of a project as clips: one for each stretch that a camera is the one that is seen. */
final class MineimatorCameras
{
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
                this.views.add(new MineimatorView(node));
            }
        }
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
            }

            from = i;
        }
    }

    private KeyframeClip createClip(MineimatorView view, int from, int to, Vector3d origin)
    {
        KeyframeClip clip = new KeyframeClip();
        int tick = Math.round(this.project.toTick(from));
        List<MineimatorRecording.Key> keys = view.getRecording().getKeys(from, to - 1);
        double[] offset = {origin.x, origin.y, origin.z, 0D, 0D, 0D, 0D};
        float shift = this.project.toTick(from) - tick;

        clip.tick.set(tick);
        clip.duration.set(Math.max(1, Math.round(this.project.toTick(to)) - tick));
        clip.title.set(view.getNode().timeline.name());

        for (int i = 0; i < offset.length; i++)
        {
            KeyframeChannel<Double> channel = clip.channels[i];
            int index = i;

            MineimatorTracks.write(channel, this.project, keys, (value) -> value[index] + offset[index]);

            /* A clip starts at a whole tick, and a frame may not */
            for (int j = 0; shift != 0F && j < channel.getKeyframes().size(); j++)
            {
                channel.get(j).setTick(channel.get(j).getTick() + shift);
            }
        }

        return clip;
    }
}
