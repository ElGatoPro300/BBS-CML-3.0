package mchorse.bbs_mod.ui.forms.editors.panels.widgets;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.UI;

import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.item.PotionItem;
import net.minecraft.item.TippedArrowItem;
import net.minecraft.item.trim.ArmorTrim;
import net.minecraft.item.trim.ArmorTrimMaterial;
import net.minecraft.item.trim.ArmorTrimPattern;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.potion.PotionUtil;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;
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
            int rgb = PotionUtil.getColor(this.stack);

            this.dyeColor.setColor(rgb & 0xFFFFFF);
        }
        else
        {
            NbtCompound display = this.stack.getSubNbt(ItemStack.DISPLAY_KEY);

            this.dyeColor.setColor(display != null && display.contains(ItemStack.COLOR_KEY, 99)
                ? display.getInt(ItemStack.COLOR_KEY) & 0xFFFFFF : 0xA06540);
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
            updated.getOrCreateNbt().putInt("CustomPotionColor", rgb);
        }
        else
        {
            updated.getOrCreateSubNbt(ItemStack.DISPLAY_KEY).putInt(ItemStack.COLOR_KEY, rgb);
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
            updated.removeSubNbt("CustomPotionColor");
        }
        else
        {
            NbtCompound display = updated.getSubNbt(ItemStack.DISPLAY_KEY);

            if (display != null)
            {
                display.remove(ItemStack.COLOR_KEY);
            }
        }

        this.commit(updated);
    }

    private void openTrimPatternPicker()
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc.world == null || this.stack.isEmpty())
        {
            return;
        }

        Registry<ArmorTrimPattern> patterns = mc.world.getRegistryManager().get(RegistryKeys.TRIM_PATTERN);
        Registry<ArmorTrimMaterial> materials = mc.world.getRegistryManager().get(RegistryKeys.TRIM_MATERIAL);
        List<String> ids = new ArrayList<>();

        patterns.getIds().forEach((id) -> ids.add(id.toString()));
        ids.sort(String::compareToIgnoreCase);

        UIListOverlayPanel overlay = new UIListOverlayPanel(UIKeys.FORMS_EDITORS_ITEM_TRIM_PATTERN, (value) ->
        {
            Identifier id = Identifier.tryParse(value);
            RegistryEntry<ArmorTrimPattern> patternEntry = id == null ? null : patterns.getEntry(RegistryKey.of(RegistryKeys.TRIM_PATTERN, id)).orElse(null);

            if (patternEntry == null)
            {
                return;
            }

            ArmorTrim existing = ArmorTrim.getTrim(mc.world.getRegistryManager(), this.stack, true).orElse(null);
            RegistryEntry<ArmorTrimMaterial> materialEntry = existing != null
                ? existing.getMaterial()
                : materials.streamEntries().findFirst().orElse(null);

            if (materialEntry != null)
            {
                ItemStack updated = this.stack.copy();

                ArmorTrim.apply(mc.world.getRegistryManager(), updated, new ArmorTrim(materialEntry, patternEntry));
                this.commit(updated);
            }
        });

        overlay.addValues(ids);

        ArmorTrim existing = ArmorTrim.getTrim(mc.world.getRegistryManager(), this.stack, true).orElse(null);

        if (existing != null && existing.getPattern().getKey().isPresent())
        {
            overlay.setValue(existing.getPattern().getKey().get().getValue().toString());
        }

        UIOverlay.addOverlay(this.getContext(), overlay, 0.35F, 0.5F);
    }

    private void openTrimMaterialPicker()
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc.world == null || this.stack.isEmpty())
        {
            return;
        }

        Registry<ArmorTrimPattern> patterns = mc.world.getRegistryManager().get(RegistryKeys.TRIM_PATTERN);
        Registry<ArmorTrimMaterial> materials = mc.world.getRegistryManager().get(RegistryKeys.TRIM_MATERIAL);
        List<String> ids = new ArrayList<>();

        materials.getIds().forEach((id) -> ids.add(id.toString()));
        ids.sort(String::compareToIgnoreCase);

        UIListOverlayPanel overlay = new UIListOverlayPanel(UIKeys.FORMS_EDITORS_ITEM_TRIM_MATERIAL, (value) ->
        {
            Identifier id = Identifier.tryParse(value);
            RegistryEntry<ArmorTrimMaterial> materialEntry = id == null ? null : materials.getEntry(RegistryKey.of(RegistryKeys.TRIM_MATERIAL, id)).orElse(null);

            if (materialEntry == null)
            {
                return;
            }

            ArmorTrim existing = ArmorTrim.getTrim(mc.world.getRegistryManager(), this.stack, true).orElse(null);
            RegistryEntry<ArmorTrimPattern> patternEntry = existing != null
                ? existing.getPattern()
                : patterns.streamEntries().findFirst().orElse(null);

            if (patternEntry != null)
            {
                ItemStack updated = this.stack.copy();

                ArmorTrim.apply(mc.world.getRegistryManager(), updated, new ArmorTrim(materialEntry, patternEntry));
                this.commit(updated);
            }
        });

        overlay.addValues(ids);

        ArmorTrim existing = ArmorTrim.getTrim(mc.world.getRegistryManager(), this.stack, true).orElse(null);

        if (existing != null && existing.getMaterial().getKey().isPresent())
        {
            overlay.setValue(existing.getMaterial().getKey().get().getValue().toString());
        }

        UIOverlay.addOverlay(this.getContext(), overlay, 0.35F, 0.5F);
    }

    private void clearArmorTrim()
    {
        if (this.stack.isEmpty())
        {
            return;
        }

        ItemStack updated = this.stack.copy();

        updated.removeSubNbt(ArmorTrim.NBT_KEY);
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
