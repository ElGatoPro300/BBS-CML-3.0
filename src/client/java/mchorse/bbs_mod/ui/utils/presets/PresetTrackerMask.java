package mchorse.bbs_mod.ui.utils.presets;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.utils.StringUtils;

import java.util.Locale;

/** Tells which kind of tracks a keyframe preset carries, to flag them on the cells of the presets grid. */
public final class PresetTrackerMask
{
    public static final int POSE = 1;
    public static final int TRANSFORM = 2;
    public static final int POSE_TO_LIMBS = 4;

    private static final int ALL = POSE | TRANSFORM | POSE_TO_LIMBS;

    private PresetTrackerMask()
    {}

    public static int of(MapType data)
    {
        int mask = 0;

        if (data == null)
        {
            return mask;
        }

        for (String key : UIKeyframes.parseKeyframes(data).keySet())
        {
            int colon = key.indexOf(':');
            String path = colon == -1 ? key : key.substring(0, colon);
            String property = StringUtils.fileName(path).toLowerCase(Locale.ROOT);
            String lowerPath = path.toLowerCase(Locale.ROOT);

            if (property.contains("pose") || lowerPath.contains("pose"))
            {
                mask |= POSE;

                if (colon != -1 && colon < key.length() - 1)
                {
                    mask |= POSE_TO_LIMBS;
                }
            }

            if (property.contains("transform") || lowerPath.contains("transform"))
            {
                mask |= TRANSFORM;
            }

            if (mask == ALL)
            {
                break;
            }
        }

        return mask;
    }
}
