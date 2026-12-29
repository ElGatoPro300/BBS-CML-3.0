package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProject;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorRecording;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.List;
import java.util.function.Function;

/** Recordings of a project as keyframes of this mod. */
public final class MineimatorTracks
{
    private MineimatorTracks()
    {}

    /** @param create the value of the keyframe for the numbers of the recording */
    @SuppressWarnings("unchecked")
    static <T> void write(KeyframeChannel<T> channel, MineimatorProject project, List<MineimatorRecording.Key> keys, Function<double[], T> create)
    {
        for (MineimatorRecording.Key key : keys)
        {
            int index = channel.insert(project.toTick(key.frame()), create.apply(key.value()));

            key.easing().apply(channel.get(index));
        }
    }

    static Transform createTransform(double[] value)
    {
        Transform transform = new Transform();

        writeTransform(transform, value);

        return transform;
    }

    /** @param texture what the last number of the recording stands for */
    public static PoseTransform createPose(double[] value, boolean painted, Function<Double, Link> texture)
    {
        PoseTransform transform = new PoseTransform();

        writeTransform(transform, value);
        transform.bend.set((float) value[9], (float) value[10], (float) value[11]);
        transform.color.copy(createColor(value, 12, painted));
        /* The ones without a painted color have a glow for it */
        transform.lighting = painted ? (float) value[16] : 0F;
        transform.visible = value[17] > 0D;
        transform.texture = value[18] > 0D ? texture.apply(value[18]) : null;

        return transform;
    }

    /** @param painted whether a modifier has the color, and only the opacity is left */
    static Color createColor(double[] value, int from, boolean painted)
    {
        Color color = createColor(value, from);

        return painted ? color.set(1F, 1F, 1F, color.a) : color;
    }

    static Color createColor(double[] value, int from)
    {
        Color color = new Color();

        color.set((float) value[from], (float) value[from + 1], (float) value[from + 2], (float) value[from + 3]);

        return color;
    }

    private static void writeTransform(Transform transform, double[] value)
    {
        transform.translate.set((float) value[0], (float) value[1], (float) value[2]);
        transform.rotate.set((float) value[3], (float) value[4], (float) value[5]);
        transform.scale.set((float) value[6], (float) value[7], (float) value[8]);
    }
}
