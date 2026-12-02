package mchorse.bbs_mod.settings.values.core;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

public class ValueLink extends BaseKeyframeFactoryValue<Link>
{
    /** Who lays an image over the value; the one of an animation state is above the one of a film replay. */
    public enum Layer
    {
        REPLAY, STATE
    }

    /* Images a Texture Overlay shows instead of the value for the length of a frame; never stored, never copied */
    private transient Link replayLayer;
    private transient Link stateLayer;

    public ValueLink(String id, Link defaultValue)
    {
        super(id, KeyframeFactories.LINK, defaultValue);
    }

    /**
     * Lays an image over the value, or takes it away with {@code null}. The value and the runtime value of its tracks stay as they
     * are underneath.
     */
    public void setLayer(Layer layer, Link link)
    {
        if (layer == Layer.STATE)
        {
            this.stateLayer = link;
        }
        else
        {
            this.replayLayer = link;
        }
    }

    @Override
    public Link get()
    {
        if (this.stateLayer != null)
        {
            return this.stateLayer;
        }

        return this.replayLayer != null ? this.replayLayer : super.get();
    }

    @Override
    public String toString()
    {
        return this.value == null ? "" : this.value.toString();
    }
}
