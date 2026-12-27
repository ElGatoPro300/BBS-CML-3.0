package mchorse.bbs_mod.graphics;

import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.mojang.renderpearl.api.buffers.GpuBufferSlice;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** CPU copies of the two light directions, by the uniform slice they were uploaded to (as {@link ProjectionCache} does with the projections). */
public final class LightDirections
{
    private static final int MAX_TRANSIENT = 256;

    private static final Map<GpuBufferSlice, Vector3f[]> PERSISTENT = new HashMap<>();
    private static final Map<GpuBufferSlice, Vector3f[]> TRANSIENT = new LinkedHashMap<>(64, 0.75F, true)
    {
        @Override
        protected boolean removeEldestEntry(Map.Entry<GpuBufferSlice, Vector3f[]> eldest)
        {
            return this.size() > MAX_TRANSIENT;
        }
    };

    /** The lights of the game, whose buffer lives as long as it does. */
    public static void recordPersistent(GpuBufferSlice slice, Vector3fc first, Vector3fc second)
    {
        PERSISTENT.put(slice, copy(first, second));
    }

    /** The lights of a slice that is written again and again. */
    public static void recordTransient(GpuBufferSlice slice, Vector3fc first, Vector3fc second)
    {
        TRANSIENT.put(slice, copy(first, second));
    }

    /** @return copies of the directions in a slice, or {@code null} when they were written somewhere else */
    public static Vector3f[] get(GpuBufferSlice slice)
    {
        if (slice == null)
        {
            return null;
        }

        Vector3f[] lights = TRANSIENT.get(slice);

        if (lights == null)
        {
            lights = PERSISTENT.get(slice);
        }

        return lights == null ? null : copy(lights[0], lights[1]);
    }

    private static Vector3f[] copy(Vector3fc first, Vector3fc second)
    {
        return new Vector3f[] {new Vector3f(first), new Vector3f(second)};
    }

    private LightDirections()
    {}
}
