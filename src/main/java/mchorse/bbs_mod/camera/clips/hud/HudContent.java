package mchorse.bbs_mod.camera.clips.hud;

import mchorse.bbs_mod.settings.values.core.ValueGroup;

import java.util.List;

/** Common content sampling contract; each HUD defines its own properties. */
public abstract class HudContent extends ValueGroup
{
    protected HudContent(String id)
    {
        super(id);
    }

    public abstract List<? extends HudProperty<?>> properties();
}
