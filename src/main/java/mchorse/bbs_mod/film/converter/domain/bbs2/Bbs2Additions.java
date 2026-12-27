package mchorse.bbs_mod.film.converter.domain.bbs2;

import mchorse.bbs_mod.data.types.MapType;

import java.util.ArrayList;
import java.util.List;

/**
 * Adding to the camera below. The clip with keyframes of 3.0 can do it, but only counts what changes since its start, so what there is
 * from the first moment on goes in the clips that move and turn the camera.
 */
public final class Bbs2Additions
{
    /** The components of the camera, in the order their bits have. */
    public static final String[] COMPONENTS = {"x", "y", "z", "yaw", "pitch", "roll", "fov"};
    private static final int ANGLE = 3;

    /**
     * @param clip     the clip to take the place in the timeline from
     * @param channels what to add to each component, {@code null} for the ones to leave alone
     * @return the clips, from the bottom to the top
     */
    public static List<MapType> create(MapType clip, MapType[] channels)
    {
        List<MapType> clips = new ArrayList<>();
        MapType point = new MapType();
        MapType angle = new MapType();
        MapType keyframe = Bbs2Clips.create(clip, "bbs:keyframe");
        boolean moves = false;
        boolean turns = false;
        boolean changes = false;

        for (int i = 0; i < COMPONENTS.length; i++)
        {
            if (channels[i] == null)
            {
                continue;
            }

            double first = Bbs2Values.sample(channels[i], 0F);

            if (i < ANGLE)
            {
                point.putDouble(COMPONENTS[i], first);
                moves |= first != 0D;
            }
            else
            {
                angle.putFloat(COMPONENTS[i], (float) first);
                turns |= first != 0D;
            }

            if (!Bbs2Numbers.isConstant(channels[i], first))
            {
                /* It takes away what it says instead of adding it */
                keyframe.put(COMPONENTS[i], Bbs2Numbers.scale(channels[i], -1D, 0D));
                changes = true;
            }
        }

        if (moves)
        {
            MapType translate = Bbs2Clips.create(clip, "bbs:translate");

            translate.put("translate", point);
            translate.putInt("active", 0);
            clips.add(translate);
        }

        if (turns)
        {
            MapType rotate = Bbs2Clips.create(clip, "bbs:angle");

            rotate.put("angle", angle);
            rotate.putInt("active", 0);
            clips.add(rotate);
        }

        if (changes)
        {
            keyframe.putBool("additive", true);
            clips.add(keyframe);
        }

        return clips;
    }

    private Bbs2Additions()
    {}
}
