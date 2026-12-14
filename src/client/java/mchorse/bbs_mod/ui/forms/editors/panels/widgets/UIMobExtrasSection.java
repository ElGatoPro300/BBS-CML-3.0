package mchorse.bbs_mod.ui.forms.editors.panels.widgets;

import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;

/**
 * Always-active visual states, quick wool/collar/shulker dye selector, and
 * 6 equipment slots for {@link MobForm} without hand-writing NBT.
 */
public class UIMobExtrasSection extends UIElement
{
    private final UIToggle onFire;
    private final UITrackpad frozen;
    private final UIToggle hurt;
    private final UIToggle aggressive;
    private final UIToggle sneaking;
    private final UITrackpad swimming;
    private final UIToggle charged;
    private final UIButton dyeColor;

    private final UIItemStack mainHand;
    private final UIItemStack offHand;
    private final UIItemStack head;
    private final UIItemStack chest;
    private final UIItemStack legs;
    private final UIItemStack feet;

    private MobForm form;

    public UIMobExtrasSection()
    {
        this.column(5).vertical().stretch();

        this.onFire = new UIToggle(UIKeys.FORMS_EDITORS_MOB_ON_FIRE, (t) -> this.form.mobOnFire.set(t.getValue()));
        this.frozen = new UITrackpad((v) -> this.form.mobFrozen.set(v.floatValue())).limit(0, 1).increment(0.05D);
        this.hurt = new UIToggle(UIKeys.FORMS_EDITORS_MOB_HURT, (t) -> this.form.mobHurt.set(t.getValue()));
        this.aggressive = new UIToggle(UIKeys.FORMS_EDITORS_MOB_AGGRESSIVE, (t) -> this.form.mobAggressive.set(t.getValue()));
        this.sneaking = new UIToggle(UIKeys.FORMS_EDITORS_MOB_SNEAKING, (t) -> this.form.mobSneaking.set(t.getValue()));
        this.swimming = new UITrackpad((v) -> this.form.mobSwimming.set(v.floatValue())).limit(0, 1).increment(0.05D);
        this.charged = new UIToggle(UIKeys.FORMS_EDITORS_MOB_CHARGED, (t) -> this.form.mobCharged.set(t.getValue()));
        this.dyeColor = new UIButton(UIKeys.FORMS_EDITORS_MOB_DYE_DEFAULT, (b) -> this.openDyeMenu());

        this.mainHand = new UIItemStack((s) -> this.form.mainHand.set(s.copy()));
        this.offHand = new UIItemStack((s) -> this.form.offHand.set(s.copy()));
        this.head = new UIItemStack((s) -> this.form.armorHead.set(s.copy()));
        this.chest = new UIItemStack((s) -> this.form.armorChest.set(s.copy()));
        this.legs = new UIItemStack((s) -> this.form.armorLegs.set(s.copy()));
        this.feet = new UIItemStack((s) -> this.form.armorFeet.set(s.copy()));

        this.mainHand.tooltip(UIKeys.FORMS_EDITORS_MOB_SLOT_MAIN_HAND);
        this.offHand.tooltip(UIKeys.FORMS_EDITORS_MOB_SLOT_OFF_HAND);
        this.head.tooltip(UIKeys.FORMS_EDITORS_MOB_SLOT_HEAD);
        this.chest.tooltip(UIKeys.FORMS_EDITORS_MOB_SLOT_CHEST);
        this.legs.tooltip(UIKeys.FORMS_EDITORS_MOB_SLOT_LEGS);
        this.feet.tooltip(UIKeys.FORMS_EDITORS_MOB_SLOT_FEET);

        this.add(
            this.onFire,
            this.hurt,
            this.aggressive,
            this.sneaking,
            this.charged,
            UI.label(UIKeys.FORMS_EDITORS_MOB_FROZEN),
            this.frozen,
            UI.label(UIKeys.FORMS_EDITORS_MOB_SWIMMING),
            this.swimming,
            UI.label(UIKeys.FORMS_EDITORS_MOB_DYE_COLOR),
            this.dyeColor,
            UI.label(UIKeys.FORMS_EDITORS_MOB_EQUIPMENT).marginTop(4),
            UI.row(this.mainHand, this.offHand),
            UI.row(this.head, this.chest),
            UI.row(this.legs, this.feet)
        );
    }

    public void setForm(MobForm form)
    {
        this.form = form;

        this.onFire.setValue(form.mobOnFire.get());
        this.frozen.setValue(form.mobFrozen.get());
        this.hurt.setValue(form.mobHurt.get());
        this.aggressive.setValue(form.mobAggressive.get());
        this.sneaking.setValue(form.mobSneaking.get());
        this.swimming.setValue(form.mobSwimming.get());
        this.charged.setValue(form.mobCharged.get());
        this.dyeColor.label = labelForDye(form.mobDyeColor.get());

        this.mainHand.setStack(form.mainHand.get());
        this.offHand.setStack(form.offHand.get());
        this.head.setStack(form.armorHead.get());
        this.chest.setStack(form.armorChest.get());
        this.legs.setStack(form.armorLegs.get());
        this.feet.setStack(form.armorFeet.get());
    }

    private void openDyeMenu()
    {
        if (this.form == null)
        {
            return;
        }

        this.getContext().replaceContextMenu((menu) ->
        {
            int current = this.form.mobDyeColor.get();

            menu.action(Icons.CLOSE, UIKeys.FORMS_EDITORS_MOB_DYE_DEFAULT, current < 0, () -> this.selectDye(-1));

            for (DyeColor dye : DyeColor.values())
            {
                int id = dye.getId();

                menu.action(Icons.BUCKET, labelForDye(id), current == id, () -> this.selectDye(id));
            }
        });
    }

    private void selectDye(int id)
    {
        this.form.mobDyeColor.set(id);
        this.dyeColor.label = labelForDye(id);
    }

    private static IKey labelForDye(int id)
    {
        if (id < 0 || id > 15)
        {
            return UIKeys.FORMS_EDITORS_MOB_DYE_DEFAULT;
        }

        String key = "color.minecraft." + DyeColor.byId(id).getName();

        return () -> Component.translatable(key).getString();
    }
}
