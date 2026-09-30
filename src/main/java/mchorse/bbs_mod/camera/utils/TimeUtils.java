package mchorse.bbs_mod.camera.utils;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.utils.StringUtils;

public class TimeUtils
{
    public static TimeMode getMode()
    {
        if (BBSSettings.editorDisplayTime == null)
        {
            return TimeMode.TICKS;
        }

        int index = BBSSettings.editorDisplayTime.get();
        TimeMode[] values = TimeMode.values();

        if (index >= 0 && index < values.length)
        {
            return values[index];
        }

        return TimeMode.TICKS;
    }

    public static int getFrameRate()
    {
        if (BBSSettings.videoSettings != null && BBSSettings.videoSettings.frameRate != null)
        {
            return BBSSettings.videoSettings.frameRate.get();
        }

        return 60;
    }

    public static int toTick(float seconds)
    {
        return (int) (seconds * 20F);
    }

    public static float toSeconds(float tick)
    {
        return tick / 20F;
    }

    public static String formatTime(double ticks)
    {
        TimeMode mode = getMode();

        if (mode == TimeMode.SECONDS)
        {
            long seconds = (long) (ticks / 20D);
            int milliseconds = (int) (ticks % 20 == 0 ? 0 : (ticks % 20) * 5D);

            return seconds + "." + StringUtils.leftPad(String.valueOf(milliseconds), 2, "0");
        }
        else if (mode == TimeMode.FRAMES)
        {
            int fps = getFrameRate();
            long frames = Math.round(ticks * (fps / 20D));

            return String.valueOf(frames);
        }

        return String.valueOf((int) ticks);
    }

    public static double toTime(double ticks)
    {
        TimeMode mode = getMode();

        if (mode == TimeMode.SECONDS)
        {
            return ticks / 20D;
        }
        else if (mode == TimeMode.FRAMES)
        {
            int fps = getFrameRate();

            return ticks * (fps / 20D);
        }

        return ticks;
    }

    public static double fromTime(double time)
    {
        TimeMode mode = getMode();

        if (mode == TimeMode.SECONDS)
        {
            return Math.round(time * 20D);
        }
        else if (mode == TimeMode.FRAMES)
        {
            int fps = getFrameRate();

            return Math.round(time * (20D / fps));
        }

        return (int) time;
    }
}
