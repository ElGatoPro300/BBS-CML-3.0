package mchorse.bbs_mod.settings.values.core;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.keyframes.texture.TextureLayer;
import mchorse.bbs_mod.utils.keyframes.texture.TextureLayerStack;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenBridge;

public class ValueLink extends BaseKeyframeFactoryValue<Link>
{
    /** Who lays an image over the value; the one of an animation state is above the one of a film replay. */
    public enum Layer
    {
        REPLAY, STATE
    }

    /* Images a Texture Overlay lays over the value for the length of a frame; never stored, never copied */
    private transient TextureLayerStack layers;

    public ValueLink(String id, Link defaultValue)
    {
        super(id, KeyframeFactories.LINK, defaultValue);
    }

    /**
     * Lays an image over the value. The value and the runtime value of its tracks stay as they are underneath. A later layer of
     * the same kind goes on top; laying again for the same {@code owner} changes its layer.
     */
    public void putLayer(Layer kind, Object owner, TextureLayer layer)
    {
        if (this.layers == null)
        {
            this.layers = new TextureLayerStack();
        }

        this.layers.put(kind == Layer.STATE, owner, layer);
    }

    /** Takes away every layer of one kind. */
    public void clearLayers(Layer kind)
    {
        if (this.layers != null)
        {
            this.layers.clear(kind == Layer.STATE);
        }
    }

    /** The value with no image laid over it: what it is on its own and its tracks make it. */
    public Link getUnlayered()
    {
        return super.get();
    }

    @Override
    public Link get()
    {
        Link below = super.get();

        if (this.layers == null || this.layers.isEmpty())
        {
            return below;
        }

        return TextureTweenBridge.compose(this, below, this.layers.layers()).link();
    }

    /**
     * The image {@link #get()} is a variant of: the one that covers everything when a single one does, else what is under the
     * layers that mix. Without layers it is the value.
     */
    public Link getFoundation()
    {
        Link below = super.get();

        if (this.layers == null || this.layers.isEmpty())
        {
            return below;
        }

        return TextureTweenBridge.compose(this, below, this.layers.layers()).foundation();
    }

    @Override
    public String toString()
    {
        return this.value == null ? "" : this.value.toString();
    }
}
