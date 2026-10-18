package mchorse.bbs_mod.graphics;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;

import com.mojang.renderpearl.api.buffers.GpuBufferSlice;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * CPU copies of projection matrices keyed by the uniform slice they were uploaded to,
 * so reading the active projection does not stall on a GPU buffer readback.
 */
public final class ProjectionCache
{
    private static final int MAX_TRANSIENT = 256;

    /* Engine-owned projection buffers live for the session and re-upload only when resized. */
    private static final Map<GpuBufferSlice, Matrix4f> PERSISTENT = new HashMap<>();

    /* Dynamic-uniform slices rotate through a ring buffer; keep only the most recent uploads. */
    private static final Map<GpuBufferSlice, Matrix4f> TRANSIENT = new LinkedHashMap<>(64, 0.75F, true)
    {
        @Override
        protected boolean removeEldestEntry(Map.Entry<GpuBufferSlice, Matrix4f> eldest)
        {
            return this.size() > MAX_TRANSIENT;
        }
    };

    /** Records a matrix uploaded to a long-lived engine projection buffer. */
    public static void recordPersistent(GpuBufferSlice slice, Matrix4fc matrix)
    {
        store(PERSISTENT, slice, matrix);
    }

    /** Records a matrix written to a reusable dynamic-uniform slice. */
    public static void recordTransient(GpuBufferSlice slice, Matrix4fc matrix)
    {
        store(TRANSIENT, slice, matrix);
    }

    /** Returns a copy of the matrix last uploaded to the slice, or null when it was written elsewhere. */
    public static Matrix4f get(GpuBufferSlice slice)
    {
        if (slice == null)
        {
            return null;
        }

        Matrix4f matrix = TRANSIENT.get(slice);

        if (matrix == null)
        {
            matrix = PERSISTENT.get(slice);
        }

        return matrix == null ? null : new Matrix4f(matrix);
    }

    private static void store(Map<GpuBufferSlice, Matrix4f> map, GpuBufferSlice slice, Matrix4fc matrix)
    {
        if (slice != null && matrix != null)
        {
            map.computeIfAbsent(slice, (key) -> new Matrix4f()).set(matrix);
        }
    }

    private ProjectionCache()
    {}
}
