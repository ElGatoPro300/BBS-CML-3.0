package mchorse.bbs_mod.ui.film.clips.actions;

import mchorse.bbs_mod.actions.types.InteractEntityActionClip;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIInventorySlots;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIItemStack;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.UITransformRow;

public class UIInteractEntityActionClip extends UIActionClip<InteractEntityActionClip>
{
    private UIEntityActionTarget target;
    private UIItemStack stack;
    private UIToggle hand;
    private UIToggle precise;
    private UITrackpad hitX;
    private UITrackpad hitY;
    private UITrackpad hitZ;

    public UIInteractEntityActionClip(InteractEntityActionClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    @Override
    protected void registerUI()
    {
        super.registerUI();
        this.target = new UIEntityActionTarget(this.clip.target, this.editor);
        this.stack = new UIItemStack(value -> this.editor.editMultiple(this.clip.itemStack, field -> field.set(value)));
        this.hand = new UIToggle(UIKeys.ACTIONS_ITEM_MAIN_HAND, value -> this.editor.editMultiple(this.clip.hand, field -> field.set(value.getValue())));
        this.precise = new UIToggle(UIKeys.ACTIONS_ENTITY_PRECISE, value -> this.editor.editMultiple(this.clip.precise, field -> field.set(value.getValue())));
        this.hitX = new UITrackpad(value -> this.editor.editMultiple(this.clip.hitX, field -> field.set(value)));
        this.hitY = new UITrackpad(value -> this.editor.editMultiple(this.clip.hitY, field -> field.set(value)));
        this.hitZ = new UITrackpad(value -> this.editor.editMultiple(this.clip.hitZ, field -> field.set(value)));
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();
        this.panels.add(this.target, new UISection(UIKeys.ACTIONS_BLOCK_HIT, this.precise, new UITransformRow(this.hitX, this.hitY, this.hitZ)),
            new UISection(UIKeys.ACTIONS_ITEM_STACK, this.hand, new UIInventorySlots(this.stack.inventorySlot())));
    }

    @Override
    public void fillData()
    {
        super.fillData();
        this.target.fill();
        this.stack.setStack(this.clip.itemStack.get());
        this.hand.setValue(this.clip.hand.get());
        this.precise.setValue(this.clip.precise.get());
        this.hitX.setValue(this.clip.hitX.get());
        this.hitY.setValue(this.clip.hitY.get());
        this.hitZ.setValue(this.clip.hitZ.get());
    }
}
