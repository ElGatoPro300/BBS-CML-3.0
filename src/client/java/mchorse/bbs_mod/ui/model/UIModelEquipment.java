package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.cubic.model.ArmorType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.models.editor.ModelAttachment;
import mchorse.bbs_mod.models.editor.ModelSettings;
import mchorse.bbs_mod.settings.values.core.ValueList;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIItemStack;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.utils.UITabStrip;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;

/** Armor, held items and first-person hands: one selected attachment and one inspector per page. */
final class UIModelEquipment
{
    private final IModelSettingsHost panel;
    private final UIScrollView view;
    private ModelSettings settings;
    private int page;
    private boolean offHand;
    private int armorIndex;
    private int itemIndex;
    private boolean active;

    UIModelEquipment(IModelSettingsHost panel, UIScrollView view)
    {
        this.panel = panel;
        this.view = view;
    }

    void activatePreview()
    {
        this.active = true;
        this.panel.preview().setFirstPerson(this.page == 2, this.offHand);
        this.applyEquipment();
    }

    void deactivatePreview()
    {
        this.active = false;
        this.panel.preview().setFirstPerson(false, false);
        this.applyEquipment();
    }

    void fill(ModelSettings settings)
    {
        this.settings = settings;
        double scroll = this.view.scroll.getScroll();
        this.view.removeAll();
        if (settings == null)
        {
            return;
        }
        this.view.add(this.tabs(new IKey[]{UIKeys.MODELS_ARMOR, UIKeys.MODELS_ITEMS, UIKeys.MODELS_FIRST_PERSON}, this.page, index ->
        {
            this.page = index;
            this.view.scroll.setScroll(0);
            this.fill(this.settings);
        }));
        if (this.page != 0)
        {
            this.view.add(this.tabs(new IKey[]{UIKeys.MODELS_ITEMS_MAIN, UIKeys.MODELS_ITEMS_OFF}, this.offHand ? 1 : 0, index ->
            {
                this.offHand = index == 1;
                this.itemIndex = 0;
                this.fill(this.settings);
            }));
        }
        this.panel.preview().setFirstPerson(this.active && this.page == 2, this.offHand);
        this.previewEquipment();
        if (this.page == 0)
        {
            this.armor();
        }
        else if (this.page == 1)
        {
            this.items();
        }
        else
        {
            ModelAttachment slot = this.offHand ? settings.fpOff : settings.fpMain;
            this.view.add(new UIModelAttachmentEditor(this.panel, this.handLabel(), slot, () -> slot.fromData(new MapType())));
        }
        this.view.resize();
        this.view.scroll.setScroll(scroll);
    }

    private UITabStrip tabs(IKey[] labels, int active, IntConsumer select)
    {
        UITabStrip tabs = new UITabStrip(ScrollDirection.HORIZONTAL).active(() -> active);
        tabs.h(22);
        for (int i = 0; i < labels.length; i++)
        {
            int index = i;
            UIButton button = new UIButton(labels[i], b -> select.accept(index));
            button.background(false).w(100).h(22);
            button.tooltip(labels[i]);
            tabs.addTab(button);
        }
        return tabs;
    }

    private IKey handLabel()
    {
        return this.offHand ? UIKeys.MODELS_ITEMS_OFF : UIKeys.MODELS_ITEMS_MAIN;
    }

    private void armor()
    {
        ArmorType[] types = ArmorType.values();
        List<String> labels = new ArrayList<>();
        for (ArmorType type : types)
        {
            labels.add(UIModelSettingsPanel.armorLabel(type).get());
        }
        UIStringList list = new UIStringList(selected ->
        {
            this.armorIndex = labels.indexOf(selected.get(0));
            this.fill(this.settings);
        });
        list.setList(labels);
        list.setIndex(this.armorIndex);
        list.h(140);
        this.view.add(list);
        ArmorType type = types[this.armorIndex];
        String id = type.name().toLowerCase(Locale.ROOT);
        ModelAttachment slot = (ModelAttachment) this.settings.armor.get(id);
        if (slot == null)
        {
            this.view.add(new UIButton(UIKeys.GENERAL_ADD, b ->
            {
                this.panel.change(() -> this.settings.armor.add(new ModelAttachment(id)));
                this.fill(this.settings);
            }));
        }
        else
        {
            this.view.add(new UIModelAttachmentEditor(this.panel, UIModelSettingsPanel.armorLabel(type), slot, () -> this.settings.armor.remove(slot)));
        }
    }

    private void items()
    {
        ValueList<ModelAttachment> slots = this.offHand ? this.settings.off : this.settings.main;
        this.itemIndex = Math.max(0, Math.min(this.itemIndex, slots.getList().size() - 1));
        UIIcon add = new UIIcon(Icons.ADD, b ->
        {
            this.panel.change(() -> slots.add(new ModelAttachment(String.valueOf(slots.getList().size()))));
            this.itemIndex = slots.getList().size() - 1;
            this.fill(this.settings);
        });
        add.tooltip(UIKeys.GENERAL_ADD);
        UIIcon duplicate = new UIIcon(Icons.DUPE, b ->
        {
            this.panel.change(() ->
            {
                ModelAttachment copy = new ModelAttachment(String.valueOf(slots.getList().size()));
                copy.fromData(slots.getList().get(this.itemIndex).toData());
                slots.add(copy);
            });
            this.itemIndex = slots.getList().size() - 1;
            this.fill(this.settings);
        });
        duplicate.tooltip(UIKeys.GENERAL_DUPE);
        duplicate.setEnabled(!slots.getList().isEmpty());
        this.view.add(UI.row(add, duplicate));
        UIList<ModelAttachment> list = new UIList<>(selected ->
        {
            this.itemIndex = slots.getList().indexOf(selected.get(0));
            this.fill(this.settings);
        })
        {
            @Override
            protected String elementToString(UIContext context, int index, ModelAttachment slot)
            {
                return slot.group.get().isEmpty() ? UIKeys.GENERAL_NONE.get() : slot.group.get();
            }
        };
        list.setList(new ArrayList<>(slots.getList()));
        list.setIndex(this.itemIndex);
        list.h(100);
        this.view.add(list);
        if (!slots.getList().isEmpty())
        {
            ModelAttachment slot = slots.getList().get(this.itemIndex);
            this.view.add(new UIModelAttachmentEditor(this.panel, this.handLabel(), slot, () ->
            {
                slots.getAllTyped().remove(slot);
                slots.sync();
            }));
        }
    }

    private void previewEquipment()
    {
        this.applyEquipment();
        if (this.page == 1)
        {
            EquipmentSlot slot = this.offHand ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND;
            UIItemStack item = new UIItemStack(stack -> this.panel.preview().getEntity().setEquipmentStack(slot, stack));
            item.setStack(this.panel.preview().getEntity().getEquipmentStack(slot));
            this.view.add(UI.label(UIKeys.FILM_WORKSPACE_PREVIEW), item);
        }
    }

    private void applyEquipment()
    {
        EquipmentSlot[] armor = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        ItemStack[] defaults = {new ItemStack(Items.DIAMOND_HELMET), new ItemStack(Items.DIAMOND_CHESTPLATE), new ItemStack(Items.DIAMOND_LEGGINGS), new ItemStack(Items.DIAMOND_BOOTS)};
        for (int i = 0; i < armor.length; i++)
        {
            this.panel.preview().getEntity().setEquipmentStack(armor[i], this.active && this.page == 0 ? defaults[i] : ItemStack.EMPTY);
        }
        this.panel.preview().getEntity().setEquipmentStack(EquipmentSlot.MAINHAND, this.active && this.page == 1 ? new ItemStack(Items.DIAMOND_SWORD) : ItemStack.EMPTY);
        this.panel.preview().getEntity().setEquipmentStack(EquipmentSlot.OFFHAND, this.active && this.page == 1 ? new ItemStack(Items.SHIELD) : ItemStack.EMPTY);
    }
}
