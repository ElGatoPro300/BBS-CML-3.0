package mchorse.bbs_mod.modifiers;

import java.util.Locale;

/**
 * Debug-only counters of the work the modifiers do per frame: how many pose and capability walks run, how long they take,
 * how often the Variables rules are prepared, how often a result of this frame is reused instead, and how many keyed values
 * and keyframe paths are read. It measures the refactor of the modifiers (phases R0 and R2 of
 * {@code docs/architecture/modifiers-audit.md}).
 *
 * <p>Off unless the JVM is started with {@code -Dbbs.debug.modifierProfile=true} (or the environment variable
 * {@code BBS_DEBUG_MODIFIER_PROFILE=true}); while off every call returns at once on a constant, so it costs nothing. While on,
 * the client ends each frame with {@link #endFrame(long)}, which hands back a report every few seconds. The counters are
 * plain fields read and written from the render thread; a read from another thread may be counted or lost.</p>
 */
public final class ModifierProfiler
{
    public static final boolean ENABLED = Boolean.getBoolean("bbs.debug.modifierProfile") || "true".equalsIgnoreCase(System.getenv("BBS_DEBUG_MODIFIER_PROFILE"));

    /** How long a report window lasts, in nanoseconds. */
    private static final long WINDOW = 5_000_000_000L;
    private static final ModifierProfiler PROFILER = new ModifierProfiler();

    private final long[] counts = new long[Section.values().length];
    private final long[] nanos = new long[Section.values().length];
    private long frames;
    private long windowStart = -1L;

    /** @return the time a timed section starts at, or {@code 0} while the profiler is off */
    public static long start()
    {
        return ENABLED ? System.nanoTime() : 0L;
    }

    /** Counts one run of {@code section} and adds the time since {@code start} (from {@link #start()}). */
    public static void end(Section section, long start)
    {
        if (ENABLED)
        {
            PROFILER.add(section, System.nanoTime() - start);
        }
    }

    /** Counts one event of an untimed section. */
    public static void count(Section section)
    {
        if (ENABLED)
        {
            PROFILER.add(section, 0L);
        }
    }

    /**
     * Closes a frame.
     *
     * @param now {@link System#nanoTime()} at the end of the frame
     * @return the report of the window that this frame closes, or {@code null} while the window is still open (or the profiler is off)
     */
    public static String endFrame(long now)
    {
        return ENABLED ? PROFILER.closeFrame(now) : null;
    }

    private ModifierProfiler()
    {}

    private void add(Section section, long elapsed)
    {
        this.counts[section.ordinal()] += 1L;
        this.nanos[section.ordinal()] += elapsed;
    }

    private String closeFrame(long now)
    {
        if (this.windowStart < 0L)
        {
            this.windowStart = now;
        }

        this.frames += 1L;

        if (now - this.windowStart < WINDOW)
        {
            return null;
        }

        String report = this.report((now - this.windowStart) / 1_000_000_000D);

        this.frames = 0L;
        this.windowStart = now;

        for (int i = 0; i < this.counts.length; i++)
        {
            this.counts[i] = 0L;
            this.nanos[i] = 0L;
        }

        return report;
    }

    private String report(double seconds)
    {
        StringBuilder builder = new StringBuilder();
        double frames = Math.max(1L, this.frames);

        builder.append(String.format(Locale.ROOT, "Modifier profile: %d frames in %.1f s (%.1f fps), per frame:", this.frames, seconds, this.frames / seconds));

        for (Section section : Section.values())
        {
            long count = this.counts[section.ordinal()];

            builder.append(String.format(Locale.ROOT, "\n  %-22s %10.1f", section.label, count / frames));

            if (section.timed)
            {
                builder.append(String.format(Locale.ROOT, "  %8.3f ms", this.nanos[section.ordinal()] / frames / 1_000_000D));
            }
        }

        return builder.toString();
    }

    /** What is counted. Walk times include the rules they prepare. */
    public enum Section
    {
        POSE_WALK("pose walks", true),
        CAPABILITY_WALK("capability walks", true),
        CAPABILITIES_REUSED("capability tables reused", false),
        RULES("rule preparations", true),
        RULES_REUSED("rule results reused", false),
        KEYED_READ("keyed reads", false),
        PATH_BUILD("keyframe paths built", false),
        MOTION_EVALUATED("motion evaluations", true);

        public final String label;
        public final boolean timed;

        Section(String label, boolean timed)
        {
            this.label = label;
            this.timed = timed;
        }
    }
}
