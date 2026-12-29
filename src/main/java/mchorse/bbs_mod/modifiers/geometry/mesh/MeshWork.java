package mchorse.bbs_mod.modifiers.geometry.mesh;

import java.util.stream.IntStream;

/** Shares a long loop of a mesh between the cores. Each turn of it only writes what is its own, so the result is the same as in one go. Zero-UI. */
public final class MeshWork
{
    /** Turns that are worth giving to another core. */
    private static final int CHUNK = 4096;

    @FunctionalInterface
    public interface Range
    {
        /** @param end is not done */
        void run(int from, int end);
    }

    private MeshWork()
    {}

    public static void run(int count, Range range)
    {
        int chunks = (count + CHUNK - 1) / CHUNK;

        if (chunks < 2)
        {
            range.run(0, count);
        }
        else
        {
            IntStream.range(0, chunks).parallel().forEach((chunk) -> range.run(chunk * CHUNK, Math.min(count, (chunk + 1) * CHUNK)));
        }
    }
}
