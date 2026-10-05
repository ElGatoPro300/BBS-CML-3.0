package mchorse.bbs_mod.ui.film.clips.actions;

import mchorse.bbs_mod.actions.types.item.ItemDropActionClip;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;

public class UIItemDropActionClip extends UISpawnActionClip<ItemDropActionClip>
{
    public UIToggle consumeOwnership;

    public UIItemDropActionClip(ItemDropActionClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    @Override
    protected void registerUI()
    {
        super.registerUI();
        this.consumeOwnership = new UIToggle(UIKeys.ACTIONS_ITEM_CONSUMED,
            value -> this.editor.editMultiple(this.clip.consumeOwnership, ownership -> ownership.set(value.getValue())));
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();
        this.itemStackSection.addFields(this.consumeOwnership);
    }

    @Override
    public void fillData()
    {
        super.fillData();
        this.consumeOwnership.setValue(this.clip.consumeOwnership.get());
    }
}
