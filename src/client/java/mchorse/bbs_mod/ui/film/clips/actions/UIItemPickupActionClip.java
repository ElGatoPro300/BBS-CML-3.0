package mchorse.bbs_mod.ui.film.clips.actions;

import mchorse.bbs_mod.actions.types.item.ItemPickupActionClip;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIInventorySlots;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIItemStack;
import mchorse.bbs_mod.ui.framework.elements.UISection;

public class UIItemPickupActionClip extends UIActionClip<ItemPickupActionClip>
{
    private UIEntityActionTarget target;
    private UIItemStack stack;

    public UIItemPickupActionClip(ItemPickupActionClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    @Override
    protected void registerUI()
    {
        super.registerUI();
        this.target = new UIEntityActionTarget(this.clip.target, this.editor);
        this.stack = new UIItemStack(value -> this.editor.editMultiple(this.clip.itemStack, field -> field.set(value)));
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();
        this.panels.add(this.target, new UISection(UIKeys.ACTIONS_ITEM_STACK, new UIInventorySlots(this.stack.inventorySlot())));
    }

    @Override
    public void fillData()
    {
        super.fillData();
        this.target.fill();
        this.stack.setStack(this.clip.itemStack.get());
    }
}
