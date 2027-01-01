package mchorse.bbs_mod.ui.forms.editors.panels.widgets;

import mchorse.bbs_mod.platform.StackLooks;
import mchorse.bbs_mod.platform.Stacks;
import mchorse.bbs_mod.platform.TrimChoices;
import mchorse.bbs_mod.platform.Trims;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.utils.UITrimOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.utils.UI;

import net.minecraft.client.Minecraft;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.TippedArrowItem;

import java.util.function.Consumer;

/**
 * Quick 1.21 data-component editor for {@link ItemStack}: dye / potion tint color
 * and armor trim pattern + material without hand-authoring SNBT.
 */
public class UIItemComponentsSection extends UIElement
{
    private final Consumer<ItemStack> callback;
    private final UIColor dyeColor;
    private final UIButton clearDye;
    private final UIButton trimPattern;
    private final UIButton trimMaterial;
    private final UIButton clearTrim;

    private ItemStack stack = ItemStack.EMPTY;

    public UIItemComponentsSection(Consumer<ItemStack> callback)
    {
        this.callback = callback;
        this.column(4).vertical().stretch();

        this.dyeColor = new UIColor(this::applyDyeColor);
        this.clearDye = new UIButton(UIKeys.FORMS_EDITORS_ITEM_CLEAR_DYE, (b) -> this.clearDyeColor());
        this.trimPattern = new UIButton(UIKeys.FORMS_EDITORS_ITEM_TRIM_PATTERN, (b) -> this.openTrimPatternPicker());
        this.trimMaterial = new UIButton(UIKeys.FORMS_EDITORS_ITEM_TRIM_MATERIAL, (b) -> this.openTrimMaterialPicker());
        this.clearTrim = new UIButton(UIKeys.FORMS_EDITORS_ITEM_CLEAR_TRIM, (b) -> this.clearArmorTrim());

        this.add(
            UI.label(UIKeys.FORMS_EDITORS_ITEM_DYE_COLOR),
            UI.row(this.dyeColor, this.clearDye),
            UI.label(UIKeys.FORMS_EDITORS_ITEM_ARMOR_TRIM).marginTop(4),
            this.trimPattern,
            this.trimMaterial,
            this.clearTrim
        );
    }

    public void setStack(ItemStack stack)
    {
        this.stack = stack == null ? ItemStack.EMPTY : stack.copy();

        if (this.isPotionColored(this.stack))
        {
            this.dyeColor.setColor(Stacks.potionColor(this.stack) & 0xFFFFFF);
        }
        else
        {
            this.dyeColor.setColor(Stacks.dye(this.stack) & 0xFFFFFF);
        }
    }

    private boolean isPotionColored(ItemStack target)
    {
        return target.getItem() instanceof PotionItem || target.getItem() instanceof TippedArrowItem;
    }

    private void applyDyeColor(int color)
    {
        if (this.stack.isEmpty())
        {
            return;
        }

        int rgb = color & 0xFFFFFF;
        ItemStack updated = this.stack.copy();

        if (this.isPotionColored(updated))
        {
            StackLooks.setPotionColor(updated, rgb);
        }
        else
        {
            Stacks.setDye(updated, rgb);
        }

        this.commit(updated);
    }

    private void clearDyeColor()
    {
        if (this.stack.isEmpty())
        {
            return;
        }

        ItemStack updated = this.stack.copy();

        if (this.isPotionColored(updated))
        {
            StackLooks.removePotionColor(updated);
        }
        else
        {
            Stacks.removeDye(updated);
        }

        this.commit(updated);
    }

    private void openTrimPatternPicker()
    {
        Minecraft mc = Minecraft.getInstance();

        if (mc.level == null || this.stack.isEmpty())
        {
            return;
        }

        RegistryAccess registries = mc.level.registryAccess();

        UITrimOverlayPanel.openPattern(this.getContext(), TrimChoices.patterns(registries), TrimChoices.pattern(this.stack, registries), (value) ->
        {
            ItemStack updated = this.stack.copy();

            if (TrimChoices.setPattern(updated, ResourceLocation.tryParse(value), registries))
            {
                this.commit(updated);
            }
        });
    }

    private void openTrimMaterialPicker()
    {
        Minecraft mc = Minecraft.getInstance();

        if (mc.level == null || this.stack.isEmpty())
        {
            return;
        }

        RegistryAccess registries = mc.level.registryAccess();

        UITrimOverlayPanel.openMaterial(this.getContext(), TrimChoices.materials(registries), TrimChoices.material(this.stack, registries), (value) ->
        {
            ItemStack updated = this.stack.copy();

            if (TrimChoices.setMaterial(updated, ResourceLocation.tryParse(value), registries))
            {
                this.commit(updated);
            }
        });
    }

    private void clearArmorTrim()
    {
        if (this.stack.isEmpty())
        {
            return;
        }

        ItemStack updated = this.stack.copy();

        Trims.remove(updated);
        this.commit(updated);
    }

    private void commit(ItemStack updated)
    {
        this.setStack(updated);

        if (this.callback != null)
        {
            this.callback.accept(updated.copy());
        }
    }
}
