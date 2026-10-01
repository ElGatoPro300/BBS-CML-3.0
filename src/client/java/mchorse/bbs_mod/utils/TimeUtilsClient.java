package mchorse.bbs_mod.utils;

import mchorse.bbs_mod.camera.utils.TimeMode;
import mchorse.bbs_mod.camera.utils.TimeUtils;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;

public class TimeUtilsClient
{
    public static void configure(UITrackpad element, int defaultValue)
    {
        TimeMode mode = TimeUtils.getMode();

        if (mode == TimeMode.SECONDS)
        {
            element.values(0.1D, 0.05D, 0.25D).limit(defaultValue / 20D, Double.POSITIVE_INFINITY, false);
        }
        else if (mode == TimeMode.FRAMES)
        {
            int fps = TimeUtils.getFrameRate();
            double mult = fps / 20D;

            element.values(1.0D, 1.0D, 5.0D).limit(defaultValue * mult, Double.POSITIVE_INFINITY, true);
        }
        else
        {
            element.values(1.0D).limit(defaultValue, Double.POSITIVE_INFINITY, true);
        }
    }
}
