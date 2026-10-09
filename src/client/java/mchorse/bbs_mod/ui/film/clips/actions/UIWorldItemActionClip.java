package mchorse.bbs_mod.ui.film.clips.actions;

import mchorse.bbs_mod.actions.types.item.WorldItemActionClip;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;

public final class UIWorldItemActionClip extends UISpawnActionClip<WorldItemActionClip>
{
    private UIToggle removed;

    public UIWorldItemActionClip(WorldItemActionClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    @Override
    protected boolean hasExecutionSettings()
    {
        return false;
    }

    @Override
    protected void registerUI()
    {
        super.registerUI();
        this.removed = new UIToggle(UIKeys.ACTIONS_WORLD_ITEM_REMOVED,
            toggle -> this.editor.editMultiple(this.clip.removed, field -> field.set(toggle.getValue())));
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();
        this.itemStackSection.addFields(this.removed);
    }

    @Override
    public void fillData()
    {
        super.fillData();
        this.removed.setValue(this.clip.removed.get());
    }
}
