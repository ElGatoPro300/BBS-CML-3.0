package mchorse.bbs_mod.utils;

import mchorse.bbs_mod.camera.utils.TimeMode;
import mchorse.bbs_mod.camera.utils.TimeUtils;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;

public class TimeUtilsClient
{
    public static String formatTime(double ticks)
    {
        IKey label = switch (TimeUtils.getMode())
        {
            case SECONDS -> UIKeys.FILM_CONTROLLER_SECONDS;
            case FRAMES -> UIKeys.FILM_CONTROLLER_FRAMES;
            default -> UIKeys.FILM_CONTROLLER_TICKS;
        };

        return label.format(TimeUtils.formatTime(ticks)).get();
    }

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
