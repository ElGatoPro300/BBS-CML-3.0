package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorNode;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProject;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProjectReader;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorValue;
import mchorse.bbs_mod.forms.forms.VideoForm;
import mchorse.bbs_mod.resources.Link;

import org.joml.Vector3d;

import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The players of videos of a project: a plane a block high, as wide as the video is. */
final class MineimatorVideos
{
    static final String TYPE = "video";
    private static final String VIDEOS = "video/";
    private static final double TICKS = 20D;
    /** What a video of an unknown size is taken for. */
    private static final double WIDE = 16D / 9D;

    private final MineimatorProject project;
    private final MineimatorFiles files;
    private final MineimatorReport report;
    /** The copy of each resource, {@code null} for the ones that are not there. */
    private final Map<String, Link> copies = new HashMap<>();
    private final Map<String, Double> ratios = new HashMap<>();

    MineimatorVideos(MineimatorProject project, MineimatorFiles files, MineimatorReport report)
    {
        this.project = project;
        this.files = files;
        this.report = report;
    }

    MineimatorProp create(MineimatorNode node)
    {
        VideoForm form = new VideoForm();
        JsonObject first = this.project.resources().get(node.text(MineimatorValue.TEXTURE_OBJ));

        form.loop.set(first == null || MineimatorProjectReader.flag(first, "video_loop", true));
        this.getVideo(node.text(MineimatorValue.TEXTURE_OBJ));

        List<MineimatorTrack<?>> tracks = List.of(
            new MineimatorChoice<>(node, form.texture, () -> node.text(MineimatorValue.TEXTURE_OBJ), this::getVideo),
            MineimatorRecorded.ofStep(node, form.playbackSpeed, () -> node.get(MineimatorValue.VIDEO_SPEED)),
            MineimatorRecorded.ofStep(node, form.videoOffset, () -> this.getOffset(node))
        );

        /* The longest side of the form is one block, and there it is the height of the video */
        return new MineimatorProp(form, new Vector3d(), tracks, Math.max(1D, this.ratios.getOrDefault(node.text(MineimatorValue.TEXTURE_OBJ), WIDE)));
    }

    /** In ticks. There a video starts again at each keyframe, and here it counts from the start of the film. */
    private double getOffset(MineimatorNode node)
    {
        double start = this.project.toTick(node.getKeyframeFrame());

        return node.get(MineimatorValue.VIDEO_START) * TICKS - start * node.get(MineimatorValue.VIDEO_SPEED);
    }

    private Link getVideo(String resource)
    {
        if (!this.copies.containsKey(resource))
        {
            this.copies.put(resource, this.copy(resource));
        }

        return this.copies.get(resource);
    }

    private Link copy(String resource)
    {
        JsonObject data = this.project.resources().get(resource);

        if (data == null || !MineimatorProjectReader.string(data, "type", "").equals(TYPE))
        {
            return null;
        }

        String filename = MineimatorProjectReader.string(data, "filename", "");
        Path file = this.files.find(filename);

        if (file != null)
        {
            try
            {
                String path = VIDEOS + this.files.createName(VIDEOS, file.getFileName().toString()) + filename.substring(filename.lastIndexOf('.')).toLowerCase(Locale.ROOT);

                this.files.copy(file, path);
                this.ratios.put(resource, MineimatorVideoSize.getRatio(file, WIDE));

                return Link.assets(path);
            }
            catch (IOException exception)
            {
                /* The same as if it was not there */
            }
        }

        this.report.add(MineimatorReport.Reason.MISSING_FILE, filename);

        return null;
    }
}
