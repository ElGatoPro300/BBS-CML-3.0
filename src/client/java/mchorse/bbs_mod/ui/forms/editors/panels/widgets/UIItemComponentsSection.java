package mchorse.bbs_mod.ui.forms.editors.panels.widgets;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.utils.UITrimOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.utils.UI;

import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.TippedArrowItem;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.armortrim.ArmorTrim;
import net.minecraft.world.item.armortrim.TrimMaterial;
import net.minecraft.world.item.armortrim.TrimPattern;

import java.util.function.Consumer;

/**
 * Quick NBT editor for {@link ItemStack}: dye / potion tint color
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
            int rgb = PotionUtils.getColor(this.stack);

            this.dyeColor.setColor(rgb & 0xFFFFFF);
        }
        else
        {
            CompoundTag display = this.stack.getTagElement(ItemStack.TAG_DISPLAY);

            this.dyeColor.setColor(display != null && display.contains(ItemStack.TAG_COLOR, 99)
                ? display.getInt(ItemStack.TAG_COLOR) & 0xFFFFFF : 0xA06540);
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
            updated.getOrCreateTag().putInt("CustomPotionColor", rgb);
        }
        else
        {
            updated.getOrCreateTagElement(ItemStack.TAG_DISPLAY).putInt(ItemStack.TAG_COLOR, rgb);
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
            updated.removeTagKey("CustomPotionColor");
        }
        else
        {
            CompoundTag display = updated.getTagElement(ItemStack.TAG_DISPLAY);

            if (display != null)
            {
                display.remove(ItemStack.TAG_COLOR);
            }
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

        Registry<TrimPattern> patterns = mc.level.registryAccess().registryOrThrow(Registries.TRIM_PATTERN);
        Registry<TrimMaterial> materials = mc.level.registryAccess().registryOrThrow(Registries.TRIM_MATERIAL);
        ArmorTrim existing = ArmorTrim.getTrim(mc.level.registryAccess(), this.stack, true).orElse(null);
        String currentId = existing != null && existing.pattern().unwrapKey().isPresent()
            ? existing.pattern().unwrapKey().get().location().toString()
            : "";

        UITrimOverlayPanel.openPattern(this.getContext(), patterns, currentId, (value) ->
        {
            ResourceLocation id = ResourceLocation.tryParse(value);
            Holder<TrimPattern> patternEntry = id == null ? null : patterns.getHolder(ResourceKey.create(Registries.TRIM_PATTERN, id)).orElse(null);

            if (patternEntry == null)
            {
                return;
            }

            ArmorTrim currentTrim = ArmorTrim.getTrim(mc.level.registryAccess(), this.stack, true).orElse(null);
            Holder<TrimMaterial> materialEntry = currentTrim != null
                ? currentTrim.material()
                : materials.holders().findFirst().orElse(null);

            if (materialEntry != null)
            {
                ItemStack updated = this.stack.copy();

                ArmorTrim.setTrim(mc.level.registryAccess(), updated, new ArmorTrim(materialEntry, patternEntry));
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

        Registry<TrimPattern> patterns = mc.level.registryAccess().registryOrThrow(Registries.TRIM_PATTERN);
        Registry<TrimMaterial> materials = mc.level.registryAccess().registryOrThrow(Registries.TRIM_MATERIAL);
        ArmorTrim existing = ArmorTrim.getTrim(mc.level.registryAccess(), this.stack, true).orElse(null);
        String currentId = existing != null && existing.material().unwrapKey().isPresent()
            ? existing.material().unwrapKey().get().location().toString()
            : "";

        UITrimOverlayPanel.openMaterial(this.getContext(), materials, currentId, (value) ->
        {
            ResourceLocation id = ResourceLocation.tryParse(value);
            Holder<TrimMaterial> materialEntry = id == null ? null : materials.getHolder(ResourceKey.create(Registries.TRIM_MATERIAL, id)).orElse(null);

            if (materialEntry == null)
            {
                return;
            }

            ArmorTrim currentTrim = ArmorTrim.getTrim(mc.level.registryAccess(), this.stack, true).orElse(null);
            Holder<TrimPattern> patternEntry = currentTrim != null
                ? currentTrim.pattern()
                : patterns.holders().findFirst().orElse(null);

            if (patternEntry != null)
            {
                ItemStack updated = this.stack.copy();

                ArmorTrim.setTrim(mc.level.registryAccess(), updated, new ArmorTrim(materialEntry, patternEntry));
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

        updated.removeTagKey(ArmorTrim.TAG_TRIM_ID);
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
