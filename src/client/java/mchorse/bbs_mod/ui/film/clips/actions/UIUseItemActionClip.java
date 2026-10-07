package mchorse.bbs_mod.ui.film.clips.actions;

import mchorse.bbs_mod.actions.types.item.UseItemActionClip;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIInventorySlots;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIItemStack;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIDropdown;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;

public class UIUseItemActionClip extends UIActionClip<UseItemActionClip>
{
    public UIDropdown phase;
    public UITrackpad remainingTicks;
    public UIToggle capturedProjectiles;
    public UIToggle capturedDrops;
    public UIToggle creative;
    public UIItemStack resultStack;
    public UIToggle hand;
    public UIItemStack itemStack;
    public UISection itemStackSection;

    public UIUseItemActionClip(UseItemActionClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.phase = new UIDropdown(value -> this.editor.editMultiple(this.clip.phase, field -> field.set(value.getValue())));
        this.phase.addLabel(UIKeys.ACTIONS_USE_START);
        this.phase.addLabel(UIKeys.ACTIONS_USE_RELEASE);
        this.phase.addLabel(UIKeys.ACTIONS_USE_FINISH);
        this.remainingTicks = new UITrackpad(value -> this.editor.editMultiple(this.clip.remainingTicks, field -> field.set(value.intValue())));
        this.remainingTicks.limit(0).integer().tooltip(UIKeys.ACTIONS_USE_REMAINING);
        this.capturedProjectiles = new UIToggle(UIKeys.ACTIONS_USE_CAPTURED_PROJECTILES, value -> this.editor.editMultiple(this.clip.capturedProjectiles, field -> field.set(value.getValue())));
        this.capturedDrops = new UIToggle(UIKeys.ACTIONS_USE_CAPTURED_DROPS, value -> this.editor.editMultiple(this.clip.capturedDrops, field -> field.set(value.getValue())));
        this.creative = new UIToggle(UIKeys.ACTIONS_ITEM_CREATIVE, value -> this.editor.editMultiple(this.clip.creative, field -> field.set(value.getValue())));
        this.resultStack = new UIItemStack(value ->
        {
            this.editor.editMultiple(this.clip.resultStack, field -> field.set(value));
            this.editor.editMultiple(this.clip.recordedResult, field -> field.set(true));
        });
        this.hand = new UIToggle(UIKeys.ACTIONS_ITEM_MAIN_HAND, (b) -> this.clip.hand.set(b.getValue()));
        this.itemStack = new UIItemStack((stack) -> this.clip.itemStack.set(stack));
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.itemStackSection = new UISection(UIKeys.ACTIONS_ITEM_STACK, this.hand, new UIInventorySlots(this.itemStack.inventorySlot()));
        this.panels.add(new UISection(UIKeys.ACTIONS_USE_PHASE, this.phase, this.remainingTicks, this.capturedProjectiles, this.capturedDrops, this.creative), this.itemStackSection, new UISection(UIKeys.ACTIONS_ITEM_RESULT, new UIInventorySlots(this.resultStack.inventorySlot())));
    }

    @Override
    public void fillData()
    {
        super.fillData();

        this.phase.setValue(this.clip.phase.get());
        this.remainingTicks.setValue(this.clip.remainingTicks.get());
        this.capturedProjectiles.setValue(this.clip.capturedProjectiles.get());
        this.capturedDrops.setValue(this.clip.capturedDrops.get());
        this.creative.setValue(this.clip.creative.get());
        this.resultStack.setStack(this.clip.resultStack.get());
        this.hand.setValue(this.clip.hand.get());
        this.itemStack.setStack(this.clip.itemStack.get());
    }
}
