package mchorse.bbs_mod.ui.film.clips.actions;

import mchorse.bbs_mod.actions.values.EntityActionTarget;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.UITransformRow;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.hit.EntityHitResult;

public class UIEntityActionTarget extends UISection
{
    private final EntityActionTarget target;
    private final UITextbox uuid;
    private final UITextbox type;
    private final UITrackpad x;
    private final UITrackpad y;
    private final UITrackpad z;
    private final UITrackpad radius;

    public UIEntityActionTarget(EntityActionTarget target, IUIClipsDelegate editor)
    {
        super(UIKeys.ACTIONS_ENTITY_TARGET);
        this.target = target;
        this.uuid = new UITextbox(64, text -> editor.editMultiple(target.uuid, value -> value.set(text)));
        this.type = new UITextbox(256, text -> editor.editMultiple(target.type, value -> value.set(text)));
        this.type.placeholder(UIKeys.ACTIONS_ENTITY_TYPE);
        this.x = new UITrackpad(value -> editor.editMultiple(target.x, field -> field.set(value)));
        this.y = new UITrackpad(value -> editor.editMultiple(target.y, field -> field.set(value)));
        this.z = new UITrackpad(value -> editor.editMultiple(target.z, field -> field.set(value)));
        this.radius = new UITrackpad(value -> editor.editMultiple(target.radius, field -> field.set(value)));
        this.radius.limit(0D, 64D).tooltip(UIKeys.ACTIONS_ENTITY_RADIUS);
        UIButton pick = new UIButton(UIKeys.GENERAL_PICK, button ->
        {
            if (MinecraftClient.getInstance().crosshairTarget instanceof EntityHitResult hit)
            {
                editor.editMultiple(target, field -> field.capture(hit.getEntity()));
                this.fill();
            }
        });
        this.addFields(this.uuid, this.type, new UITransformRow(this.x, this.y, this.z), this.radius, pick);
    }

    public void fill()
    {
        this.uuid.setText(this.target.uuid.get());
        this.type.setText(this.target.type.get());
        this.x.setValue(this.target.x.get());
        this.y.setValue(this.target.y.get());
        this.z.setValue(this.target.z.get());
        this.radius.setValue(this.target.radius.get());
    }
}
