import mchorse.bbs_mod.modifiers.ModifierProfiler;
import mchorse.bbs_mod.modifiers.ModifierProfiler.Section;

/**
 * Checks the debug counters of the modifiers (phase R0 of the modifiers audit), run with
 * {@code -Dbbs.debug.modifierProfile=true}: no report before the window closes, per-frame averages in the report,
 * untimed sections without a time, and counters that start over after each report.
 */
public class ModifierProfilerCheck
{
    private static final long SECOND = 1_000_000_000L;

    private static int failures;

    private static void check(boolean condition, String name)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAIL " + name);
        }
    }

    private static String line(String report, Section section)
    {
        for (String line : report.split("\n"))
        {
            if (line.trim().startsWith(section.label))
            {
                return line;
            }
        }

        return "";
    }

    public static void main(String[] args)
    {
        check(ModifierProfiler.ENABLED, "the profiler is on with the property");

        long now = 1000L * SECOND;

        check(ModifierProfiler.endFrame(now) == null, "the first frame opens the window");

        /* Four frames in the window: 8 capability walks and 20 keyed reads give 2 and 5 per frame */
        for (int i = 0; i < 8; i++)
        {
            ModifierProfiler.end(Section.CAPABILITY_WALK, ModifierProfiler.start());
        }

        for (int i = 0; i < 20; i++)
        {
            ModifierProfiler.count(Section.KEYED_READ);
        }

        check(ModifierProfiler.endFrame(now + SECOND) == null, "no report before the window closes");
        check(ModifierProfiler.endFrame(now + 2L * SECOND) == null, "still no report");

        String report = ModifierProfiler.endFrame(now + 6L * SECOND);

        check(report != null, "a report when the window closes");

        if (report != null)
        {
            check(report.startsWith("Modifier profile: 4 frames in 6.0 s"), "the header counts the frames of the window");
            check(line(report, Section.CAPABILITY_WALK).contains(" 2.0 ") && line(report, Section.CAPABILITY_WALK).contains(" ms"), "capability walks per frame, with a time");
            check(line(report, Section.KEYED_READ).trim().endsWith("5.0"), "keyed reads per frame, without a time");
            check(line(report, Section.POSE_WALK).contains(" 0.0 "), "a section with nothing is zero");
        }

        ModifierProfiler.count(Section.KEYED_READ);

        String next = ModifierProfiler.endFrame(now + 12L * SECOND);

        check(next != null && line(next, Section.CAPABILITY_WALK).contains(" 0.0 "), "the counters start over after a report");
        check(next != null && line(next, Section.KEYED_READ).trim().endsWith("1.0"), "a new window counts its own events");

        System.out.println(failures == 0 ? "ModifierProfilerCheck OK" : failures + " failure(s)");

        if (failures != 0)
        {
            System.exit(1);
        }
    }
}
