package mchorse.bbs_mod.spike;

import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

import com.mojang.logging.LogUtils;

import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL33;

import org.slf4j.Logger;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Temporary, see {@link ShaderSpike}: what each kind of test form costs, on the GPU and on the CPU, for one form in one pass. Shown over the hotbar and logged every 5 seconds. */
final class SpikeTimer
{
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final long PERIOD = 5_000_000_000L;

    private static final class Total
    {
        private long gpu;
        private long cpu;
        private int forms;
    }

    private record Span(String key, int from, int to)
    {}

    private static final Map<String, Total> TOTALS = new TreeMap<>();
    private static final Deque<Span> PENDING = new ArrayDeque<>();
    private static final Deque<Integer> FREE = new ArrayDeque<>();
    private static long last = System.nanoTime();

    private SpikeTimer()
    {}

    static void form(String key)
    {
        TOTALS.computeIfAbsent(key, (k) -> new Total()).forms += 1;
    }

    static void time(String key, Runnable draw)
    {
        if (PENDING.size() > 8192)
        {
            draw.run();

            return;
        }

        int from = query();
        int to = query();
        long start = System.nanoTime();

        GL33.glQueryCounter(from, GL33.GL_TIMESTAMP);
        draw.run();
        GL33.glQueryCounter(to, GL33.GL_TIMESTAMP);
        TOTALS.computeIfAbsent(key, (k) -> new Total()).cpu += System.nanoTime() - start;
        PENDING.add(new Span(key, from, to));
    }

    private static int query()
    {
        return FREE.isEmpty() ? GL15.glGenQueries() : FREE.poll();
    }

    /** Once per frame: takes the results that are ready, without waiting for the GPU. */
    static void frame()
    {
        while (!PENDING.isEmpty() && GL15.glGetQueryObjecti(PENDING.peek().to(), GL15.GL_QUERY_RESULT_AVAILABLE) != 0)
        {
            Span span = PENDING.poll();

            TOTALS.computeIfAbsent(span.key(), (k) -> new Total()).gpu += GL33.glGetQueryObjecti64(span.to(), GL15.GL_QUERY_RESULT) - GL33.glGetQueryObjecti64(span.from(), GL15.GL_QUERY_RESULT);
            FREE.add(span.from());
            FREE.add(span.to());
        }

        long now = System.nanoTime();

        if (now - last < PERIOD)
        {
            return;
        }

        last = now;

        StringBuilder text = new StringBuilder();

        for (Map.Entry<String, Total> entry : TOTALS.entrySet())
        {
            Total total = entry.getValue();

            if (total.forms == 0)
            {
                continue;
            }

            double gpu = total.gpu / 1.0E6D / total.forms;
            double cpu = total.cpu / 1.0E6D / total.forms;

            text.append(text.isEmpty() ? "" : "  |  ").append(String.format(Locale.ROOT, "%s %.3f", entry.getKey(), gpu));
            LOGGER.info("[ShaderSpike] Cost of {}: {} ms GPU, {} ms CPU for each form ({} forms)", entry.getKey(), String.format(Locale.ROOT, "%.4f", gpu), String.format(Locale.ROOT, "%.4f", cpu), total.forms);
        }

        TOTALS.clear();

        MinecraftClient client = MinecraftClient.getInstance();

        if (!text.isEmpty() && client.inGameHud != null)
        {
            client.inGameHud.setOverlayMessage(Text.literal("GPU ms: " + text), false);
        }
    }
}
