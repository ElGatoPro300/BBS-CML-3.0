package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;

/**
 * Ephemeral per-form evaluation request for the current render/update frame.
 * Not a {@code Value} — never serialized. Callers set film/state context before
 * draw; the model renderer applies onto a pose <em>copy</em>.
 */
public final class ModifierPlaybackFrame
{
    private ModifierKeyframeContext context = ModifierKeyframeContext.FORM_DEFAULTS;
    private ModifierKeyframeMaps maps;
    private float tick;
    private boolean explicit;

    public void set(ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        this.context = context == null ? ModifierKeyframeContext.FORM_DEFAULTS : context;
        this.maps = maps;
        this.tick = tick;
        this.explicit = true;
    }

    public void clear()
    {
        this.context = ModifierKeyframeContext.FORM_DEFAULTS;
        this.maps = null;
        this.tick = 0F;
        this.explicit = false;
    }

    public boolean isExplicit()
    {
        return this.explicit;
    }

    public ModifierKeyframeContext getContext()
    {
        return this.context;
    }

    public ModifierKeyframeMaps getMaps()
    {
        return this.maps;
    }

    public float getTick()
    {
        return this.tick;
    }
}
