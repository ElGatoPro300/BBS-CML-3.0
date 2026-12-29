package mchorse.bbs_mod.modifiers.geometry.mesh;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/** Keeps the last pictures of the holes of a form: all its copies share one, and it is the same in all the poses. Render thread only. Zero-UI. */
public final class HolePictures
{
    private static final int MOST = 16;

    private final int most;
    private final Map<GeometryKey, HolePicture> known = new LinkedHashMap<>(MOST, 0.75F, true)
    {
        @Override
        protected boolean removeEldestEntry(Map.Entry<GeometryKey, HolePicture> eldest)
        {
            return this.size() > HolePictures.this.most;
        }
    };

    /** The one that was made last. */
    private HolePicture last;

    public HolePictures()
    {
        this(MOST);
    }

    /** @param most how many of them are kept, for something that has several at once */
    public HolePictures(int most)
    {
        this.most = most;
    }

    /** The same for the faces of one mesh: it is given the last one that was made, whose tiles usually serve. */
    public HolePicture get(GeometryKey key, UnaryOperator<HolePicture> made)
    {
        return this.get(key, () ->
        {
            HolePicture picture = made.apply(this.last);

            this.last = picture == null ? this.last : picture;

            return picture;
        });
    }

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
