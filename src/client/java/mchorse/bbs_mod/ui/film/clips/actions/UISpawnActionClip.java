package mchorse.bbs_mod.ui.film.clips.actions;

import mchorse.bbs_mod.actions.types.item.SpawnActionClip;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIInventorySlots;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIItemStack;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.UITransformRow;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;

public class UISpawnActionClip<T extends SpawnActionClip> extends UIActionClip<T>
{
    public UITrackpad posX;
    public UITrackpad posY;
    public UITrackpad posZ;
    public UITrackpad velocityX;
    public UITrackpad velocityY;
    public UITrackpad velocityZ;
    public UIToggle relative;
    public UIItemStack itemStack;

    public UITextbox entityData;
    private UITextbox identity;

    public UISection positionSection;
    public UISection velocitySection;
    public UISection itemStackSection;

    public UISpawnActionClip(T clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    protected boolean showStack()
    {
        return true;
    }

    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.identity = new UITextbox(64, text -> this.editor.editMultiple(this.clip.recordedIdentity, value -> value.set(text)));
        this.identity.placeholder(UIKeys.ACTIONS_ENTITY_TARGET);
        this.entityData = new UITextbox(65536, text -> this.editor.editMultiple(this.clip.entityData, data -> data.set(text)));
        this.posX = new UITrackpad((v) -> this.editor.editMultiple(this.clip.posX, (posX) -> posX.set(v)));
        this.posY = new UITrackpad((v) -> this.editor.editMultiple(this.clip.posY, (posY) -> posY.set(v)));
        this.posZ = new UITrackpad((v) -> this.editor.editMultiple(this.clip.posZ, (posZ) -> posZ.set(v)));
        this.velocityX = new UITrackpad((v) -> this.editor.editMultiple(this.clip.velocityX, (velocityX) -> velocityX.set(v.floatValue())));
        this.velocityY = new UITrackpad((v) -> this.editor.editMultiple(this.clip.velocityY, (velocityY) -> velocityY.set(v.floatValue())));
        this.velocityZ = new UITrackpad((v) -> this.editor.editMultiple(this.clip.velocityZ, (velocityZ) -> velocityZ.set(v.floatValue())));
        this.relative = new UIToggle(UIKeys.CAMERA_PANELS_RELATIVE, (v) -> this.editor.editMultiple(this.clip.relative, (relative) -> relative.set(v.getValue())));
        this.itemStack = new UIItemStack((stack) -> this.editor.editMultiple(this.clip.itemStack, (itemStack) -> itemStack.set(stack)));
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.positionSection = new UISection(UIKeys.ACTIONS_ITEM_POSITION, new UITransformRow(this.posX, this.posY, this.posZ), this.relative);
        this.velocitySection = new UISection(UIKeys.ACTIONS_ITEM_VELOCITY, new UITransformRow(this.velocityX, this.velocityY, this.velocityZ));
        this.itemStackSection = new UISection(UIKeys.ACTIONS_ITEM_STACK, new UIInventorySlots(this.itemStack.inventorySlot()));

        this.panels.add(this.positionSection, this.velocitySection);

        if (this.showStack())
        {
            this.panels.add(this.itemStackSection);
        }

        this.panels.add(new UISection(UIKeys.ACTIONS_ENTITY_DATA, this.identity, this.entityData));
    }

    @Override
    public void fillData()
    {
        super.fillData();

        this.identity.setText(this.clip.recordedIdentity.get());
        this.entityData.setText(this.clip.entityData.get());
        this.posX.setValue(this.clip.posX.get());
        this.posY.setValue(this.clip.posY.get());
        this.posZ.setValue(this.clip.posZ.get());
        this.velocityX.setValue(this.clip.velocityX.get());
        this.velocityY.setValue(this.clip.velocityY.get());
        this.velocityZ.setValue(this.clip.velocityZ.get());
        this.relative.setValue(this.clip.relative.get());
        this.itemStack.setStack(this.clip.itemStack.get());
    }
}
