package mchorse.bbs_mod.film.converter.domain.mineimator;

import com.google.gson.JsonObject;

import java.util.List;
import java.util.Map;

/**
 * What a project file says.
 *
 * @param tempo frames for each second
 * @param render how it is drawn: the glow, the bends...
 * @param realistic whether the joints without a size are curves
 * @param templates by id: what the timelines show
 * @param resources by id: files of the folder of the project
 * @param markers the notes on its timeline
 */
public record MineimatorProject(
    String name, double tempo, JsonObject render, boolean realistic, JsonObject background,
    Map<String, JsonObject> templates, Map<String, JsonObject> resources, List<MineimatorTimeline> timelines,
    List<Marker> markers
)
{
    /** @param color which one of the nine colors of the program */
    public record Marker(double frame, String name, int color)
    {}

    /** The tick of a frame. */
    public float toTick(double frame)
    {
        return (float) (frame * 20D / this.tempo);
    }

    /** The last frame with a keyframe. */
    public int getLastFrame()
    {
        double last = 0D;

        for (MineimatorTimeline timeline : this.timelines)
        {
            if (!timeline.keyframes().isEmpty())
            {
                last = Math.max(last, timeline.keyframes().get(timeline.keyframes().size() - 1).frame());
            }
        }

        return (int) Math.ceil(last);
    }
}
