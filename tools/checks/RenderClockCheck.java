import mchorse.bbs_mod.client.RenderClock;

/** Checks the arithmetic of the clock that the effects on the real clock read while a video is exported. */
public class RenderClockCheck
{
    private static int failures;

    private static void check(boolean condition, String name)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAIL " + name);
        }
    }

    public static void main(String[] args)
    {
        check(RenderClock.videoMs(0, 60) == 0L, "the first frame of a recording is at time 0, so an export starts from the same moment every time");
        check(RenderClock.videoMs(60, 60) == 1000L && RenderClock.videoMs(30, 30) == 1000L && RenderClock.videoMs(120, 120) == 1000L, "one second of frames is one second, at any frame rate");
        check(RenderClock.videoMs(1, 30) == 33L && RenderClock.videoMs(1, 60) == 17L, "a frame advances the clock by one frame of the video, rounded to the millisecond");
        check(RenderClock.videoMs(600, 60) == 10000L && RenderClock.videoMs(54000, 60) == 900000L, "the rounding does not drift: it is made from the frame count, not added up frame by frame");

        boolean monotonic = true;

        for (int frame = 1; frame < 5000; frame++)
        {
            monotonic &= RenderClock.videoMs(frame, 120) >= RenderClock.videoMs(frame - 1, 120);
        }

        check(monotonic, "the clock never goes back");
        check(RenderClock.videoMs(10, 0) == 0L && RenderClock.videoMs(10, -5) == 0L, "a frame rate that is not positive gives 0 and not a division by zero");

        /* The motion blur renders each video frame several times: the frame rate it is given already holds that factor, so the
         * clock of the video still moves one real video frame per frame of the video */
        check(RenderClock.videoMs(240, 240) == 1000L && RenderClock.videoMs(4, 240) * 60 / 1000L == 1L, "with the motion blur factor in the frame rate the time of the video stays the same");

        if (failures > 0)
        {
            System.exit(1);
        }

        System.out.println("RenderClockCheck OK");
    }
}
