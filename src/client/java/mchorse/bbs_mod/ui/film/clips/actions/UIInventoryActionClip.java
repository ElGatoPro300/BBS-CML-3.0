package mchorse.bbs_mod.ui.film.clips.actions;

import mchorse.bbs_mod.actions.types.item.InventoryActionClip;
import mchorse.bbs_mod.actions.values.InventoryChanges;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIInventorySlots;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIItemStack;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;

/** Editable sparse mutations share the existing clip undo and property layout. */
public final class UIInventoryActionClip extends UIActionClip<InventoryActionClip>
{
    private UIToggle baseline;
    private UITrackpad selected;
    private UIElement slots;

    public UIInventoryActionClip(InventoryActionClip clip, IUIClipsDelegate editor)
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
        this.baseline = new UIToggle(UIKeys.ACTIONS_INVENTORY_BASELINE,
            toggle -> this.editor.editMultiple(this.clip.baseline, value -> value.set(toggle.getValue())));
        this.selected = new UITrackpad(value -> this.editor.editMultiple(this.clip.selectedSlot, slot -> slot.set(value.intValue())));
        this.selected.limit(-1D, 8D).integer().tooltip(UIKeys.ACTIONS_INVENTORY_SELECTED);
        this.slots = new UIElement();
        this.slots.column(5).vertical().stretch();
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();
        UIButton add = new UIButton(UIKeys.GENERAL_ADD, button ->
        {
            this.editor.editMultiple(this.clip.changes, changes ->
            {
                changes.add(new InventoryChanges.Slot(String.valueOf(changes.getList().size())));
                changes.sync();
            });
            this.fillSlots();
        });
        this.panels.add(new UISection(UIKeys.ACTIONS_INVENTORY, this.baseline,
            UI.label(UIKeys.ACTIONS_INVENTORY_SELECTED), this.selected, this.slots, add));
    }

    @Override
    public void fillData()
    {
        super.fillData();
        this.baseline.setValue(this.clip.baseline.get());
        this.selected.setValue(this.clip.selectedSlot.get());
        this.fillSlots();
    }

    private void fillSlots()
    {
        this.slots.removeAll();
        for (InventoryChanges.Slot slot : this.clip.changes.getList())
        {
            UITrackpad index = new UITrackpad(value -> this.editor.editMultiple(slot.index, field -> field.set(value.intValue())));
            index.integer().limit(0D, 40D).tooltip(UIKeys.ACTIONS_INVENTORY_SLOT);
            index.setValue(slot.index.get());
            UIItemStack before = new UIItemStack(value -> this.editor.editMultiple(slot.before, field -> field.set(value)));
            before.inventorySlot().tooltip(UIKeys.ACTIONS_INVENTORY_BEFORE);
            before.setStack(slot.before.get());
            UIItemStack after = new UIItemStack(value -> this.editor.editMultiple(slot.after, field -> field.set(value)));
            after.inventorySlot().tooltip(UIKeys.ACTIONS_INVENTORY_AFTER);
            after.setStack(slot.after.get());
            UIButton remove = new UIButton(UIKeys.GENERAL_REMOVE, button ->
            {
                this.editor.editMultiple(this.clip.changes, changes ->
                {
                    int i = Integer.parseInt(slot.getId());
                    if (i < changes.getAllTyped().size())
                    {
                        changes.getAllTyped().remove(i);
                        changes.sync();
                    }
                });
                this.fillSlots();
            });
            this.slots.add(UI.label(UIKeys.ACTIONS_INVENTORY_SLOT), index, new UIInventorySlots(before, after), remove);
        }
    }
}
