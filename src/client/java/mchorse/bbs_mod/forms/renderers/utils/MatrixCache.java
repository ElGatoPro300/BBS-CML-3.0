package mchorse.bbs_mod.forms.renderers.utils;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public class MatrixCache
{
    private static final MatrixCacheEntry EMPTY = new MatrixCacheEntry(null, null);

    private Map<String, MatrixCacheEntry> entries = new HashMap<>();
    private boolean framebufferContentRaw;
    private boolean unsolved;

    /**
     * Asks for the forms inside a framebuffer form as they stand in its own space, and not flattened on the quad it shows them on
     * (that has no depth, so what stands in it cannot be taken back). It is for who needs the layout of the forms among themselves.
     */
    public MatrixCache framebufferContentRaw(boolean raw)
    {
        this.framebufferContentRaw = raw;

        return this;
    }

    public boolean isFramebufferContentRaw()
    {
        return this.framebufferContentRaw;
    }

    /**
     * Asks for the bones as the animation and the pose leave them, without the IK and the limits that go after. It is for who measures what
     * a change of the pose does: a foot that is held by its target would seem to never move.
     */
    public MatrixCache unsolved(boolean unsolved)
    {
        this.unsolved = unsolved;

        return this;
    }

    public boolean isUnsolved()
    {
        return this.unsolved;
    }

    /** @return what puts back the matrices there are now */
    public Runnable keep()
    {
        Map<String, MatrixCacheEntry> kept = new HashMap<>(this.entries);

        return () ->
        {
            this.entries.clear();
            this.entries.putAll(kept);
        };
    }

    public void clear()
    {
        this.entries.clear();
    }

    public boolean has(String path)
    {
        return this.entries.containsKey(path);
    }

    public MatrixCacheEntry get(String path)
    {
        return this.entries.getOrDefault(path, EMPTY);
    }

    public void put(String path, Matrix4f matrix, Matrix4f origin)
    {
        this.entries.put(path, new MatrixCacheEntry(matrix, origin));
    }

    public void put(String path, Matrix4f matrix, Matrix4f origin, Vector3f evaluatedRotation)
    {
        this.entries.put(path, new MatrixCacheEntry(matrix, origin, evaluatedRotation));
    }

    public void put(String path, MatrixCacheEntry entry)
    {
        this.entries.put(path, entry);
    }

    public Set<String> keySet()
    {
        return this.entries.keySet();
    }

    public Iterable<Map.Entry<String, MatrixCacheEntry>> entrySet()
    {
        return this.entries.entrySet();
    }
}
