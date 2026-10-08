package mchorse.bbs_mod.actions.types.item;

import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.utils.clips.Clip;

/** Item lifecycle state is sampled by the faithful playback adapter, never by world events. */
public final class WorldItemActionClip extends SpawnActionClip
{
    public final ValueBoolean removed = new ValueBoolean("removed", false);

    public WorldItemActionClip()
    {
        this.add(this.removed);
    }

    @Override
    protected Clip create()
    {
        return new WorldItemActionClip();
    }
}
