package mchorse.bbs_mod.forms.renderers.outline;

import org.lwjgl.opengl.ARBTimerQuery;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL15;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;

/**
 * GPU time per phase of the outline, for measuring before optimizing. Off unless the JVM runs with
 * {@code -Dbbs.outline.profile=true}; then it logs the average of the last few seconds. Timer queries cannot nest, so a phase
 * is measured only when no other one is open, and results are read a few frames later so the GPU is never waited on.
 */
final class OutlineProfiler
{
    enum Phase
    {
        CLEAR, MASK, DEPTH_COPY, TILES, HORIZONTAL, COMPOSITE
    }

    private static final Logger LOGGER = LoggerFactory.getLogger("BBS Outline");
    private static final boolean ENABLED = Boolean.getBoolean("bbs.outline.profile");
    private static final long WINDOW_NANOS = 5_000_000_000L;
    private static final int MAX_PENDING = 512;

    private static final Deque<Integer> FREE = new ArrayDeque<>();
    private static final Deque<Pending> PENDING = new ArrayDeque<>();
    private static final long[] TOTAL = new long[Phase.values().length];
    private static final int[] SAMPLES = new int[Phase.values().length];

    private static Boolean supported;
    private static Pending open;
    private static int views;
    private static long windowStart;

    private static final class Pending
    {
        private final int query;
        private final Phase phase;

        private Pending(int query, Phase phase)
        {
            this.query = query;
            this.phase = phase;
        }
    }

    static boolean isEnabled()
    {
        return ENABLED && isSupported();
    }

    private static boolean isSupported()
    {
        if (supported == null)
        {
            supported = GL.getCapabilities().GL_ARB_timer_query;

            if (!supported)
            {
                LOGGER.warn("GL_ARB_timer_query is not available: the outline profiler stays off");
            }
        }

        return supported;
    }

    /** Starts timing a phase; pair it with {@link #end()}. Does nothing when off or when another phase is open. */
    static void begin(Phase phase)
    {
        if (!isEnabled() || open != null || PENDING.size() >= MAX_PENDING)
        {
            return;
        }

        Integer free = FREE.pollFirst();
        int query = free != null ? free : GL15.glGenQueries();

        GL15.glBeginQuery(ARBTimerQuery.GL_TIME_ELAPSED, query);
        open = new Pending(query, phase);
    }

    static void end()
    {
        if (open == null)
        {
            return;
        }

        GL15.glEndQuery(ARBTimerQuery.GL_TIME_ELAPSED);
        PENDING.addLast(open);
        open = null;
    }

    /** Runs a phase and times it. */
    static void time(Phase phase, Runnable work)
    {
        begin(phase);

        try
        {
            work.run();
        }
        finally
        {
            end();
        }
    }

    /** Called once per finished view: collects the results that are ready and logs the window when it is over. */
    static void viewDone()
    {
        if (!isEnabled())
        {
            return;
        }

        views++;

        while (!PENDING.isEmpty())
        {
            Pending head = PENDING.peekFirst();

            if (GL15.glGetQueryObjecti(head.query, GL15.GL_QUERY_RESULT_AVAILABLE) == 0)
            {
                break;
            }

            PENDING.pollFirst();
            TOTAL[head.phase.ordinal()] += ARBTimerQuery.glGetQueryObjectui64(head.query, GL15.GL_QUERY_RESULT);
            SAMPLES[head.phase.ordinal()]++;
            FREE.addLast(head.query);
        }

        long now = System.nanoTime();

        if (windowStart == 0L)
        {
            windowStart = now;
        }
        else if (now - windowStart >= WINDOW_NANOS)
        {
            log(now - windowStart);
            windowStart = now;
        }
    }

    private static void log(long elapsed)
    {
        StringBuilder out = new StringBuilder("GPU ms per second (draws per second) over ");

        out.append(String.format("%.1f", elapsed / 1_000_000_000D)).append("s, views ").append(views);

        double seconds = elapsed / 1_000_000_000D;
        double sum = 0D;

        for (Phase phase : Phase.values())
        {
            double ms = TOTAL[phase.ordinal()] / 1_000_000D / seconds;

            sum += ms;
            out.append(" | ").append(phase.name()).append(' ').append(String.format("%.3f", ms))
                .append(" (").append(Math.round(SAMPLES[phase.ordinal()] / seconds)).append(')');
        }

        out.append(" | TOTAL ").append(String.format("%.3f", sum));
        LOGGER.info(out.toString());

        Arrays.fill(TOTAL, 0L);
        Arrays.fill(SAMPLES, 0);
        views = 0;
    }

    private OutlineProfiler()
    {}
}
