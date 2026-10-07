package mchorse.bbs_mod.ui.film.clips.actions;

import mchorse.bbs_mod.actions.types.item.SpawnEntityActionClip;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;

public class UISpawnEntityActionClip extends UISpawnActionClip<SpawnEntityActionClip>
{
    public UISpawnEntityActionClip(SpawnEntityActionClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    @Override
    protected boolean showStack()
    {
        return false;
    }
}
