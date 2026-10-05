package mchorse.bbs_mod.ui.film.clips.actions;

import mchorse.bbs_mod.actions.types.item.ProjectileActionClip;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;

public class UIProjectileActionClip extends UISpawnActionClip<ProjectileActionClip>
{
    public UIProjectileActionClip(ProjectileActionClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    @Override
    protected boolean showStack()
    {
        return false;
    }
}
