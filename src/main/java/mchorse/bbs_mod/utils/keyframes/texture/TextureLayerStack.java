package mchorse.bbs_mod.utils.keyframes.texture;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The layers laid over one texture, bottom first: the ones of a film replay, then the ones of animation states, each with who
 * laid it, so that laying again in the same frame changes the layer instead of adding one more.
 */
public final class TextureLayerStack
{
    private final List<Object> owners = new ArrayList<>(2);
    private final List<TextureLayer> layers = new ArrayList<>(2);
    private final List<TextureLayer> view = Collections.unmodifiableList(this.layers);

    /* How many of them, from the bottom, belong to the film replay */
    private int replayCount;

    /** Lays the layer of {@code owner} in the film replay or the animation state part, or changes it when it is there. */
    public void put(boolean state, Object owner, TextureLayer layer)
    {
        int from = state ? this.replayCount : 0;
        int to = state ? this.owners.size() : this.replayCount;

        for (int i = from; i < to; i++)
        {
            if (this.owners.get(i) == owner)
            {
                this.layers.set(i, layer);

                return;
            }
        }

        this.owners.add(to, owner);
        this.layers.add(to, layer);

        if (!state)
        {
            this.replayCount += 1;
        }
    }

    /** Takes away the layers of the film replay or of the animation states. */
    public void clear(boolean state)
    {
        int from = state ? this.replayCount : 0;
        int to = state ? this.owners.size() : this.replayCount;

        this.owners.subList(from, to).clear();
        this.layers.subList(from, to).clear();

        if (!state)
        {
            this.replayCount = 0;
        }
    }

    public boolean isEmpty()
    {
        return this.layers.isEmpty();
    }

    /** The layers, bottom first. It is a view of the live list: it is not to be kept. */
    public List<TextureLayer> layers()
    {
        return this.view;
    }
}
