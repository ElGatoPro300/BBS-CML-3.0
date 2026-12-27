package mchorse.bbs_mod.modifiers.geometry.mesh;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Keeps the last pictures of the holes of a form: all its copies share one, and it is the same in all the poses. Render thread only. Zero-UI. */
public final class HolePictures
{
    private static final int MOST = 16;

    private final Map<GeometryKey, HolePicture> known = new LinkedHashMap<>(MOST, 0.75F, true)
    {
        @Override
        protected boolean removeEldestEntry(Map.Entry<GeometryKey, HolePicture> eldest)
        {
            return this.size() > MOST;
        }
    };

    /** @param made gives {@code null} when there are too many blocks for a picture */
    public HolePicture get(GeometryKey key, Supplier<HolePicture> made)
    {
        if (!this.known.containsKey(key))
        {
            this.known.put(key, made.get());
        }

        return this.known.get(key);
    }
}
