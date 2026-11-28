package mchorse.bbs_mod.ui.forms.editors.panels.widgets;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.UI;

import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.TippedArrowItem;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimPattern;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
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
            PotionContents contents = this.stack.get(DataComponents.POTION_CONTENTS);
            int rgb = contents != null ? contents.getColor() : 0x385DC6;

            this.dyeColor.setColor(rgb & 0xFFFFFF);
        }
        else
        {
            DyedItemColor dyed = this.stack.get(DataComponents.DYED_COLOR);

            this.dyeColor.setColor(dyed != null ? (dyed.rgb() & 0xFFFFFF) : DyedItemColor.LEATHER_COLOR);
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
            PotionContents existing = updated.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);

            updated.set(DataComponents.POTION_CONTENTS, new PotionContents(existing.potion(), Optional.of(rgb), existing.customEffects(), existing.customName()));
        }
        else
        {
            updated.set(DataComponents.DYED_COLOR, new DyedItemColor(rgb));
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
            PotionContents existing = updated.get(DataComponents.POTION_CONTENTS);

            if (existing != null)
            {
                updated.set(DataComponents.POTION_CONTENTS, new PotionContents(existing.potion(), Optional.empty(), existing.customEffects(), existing.customName()));
            }
        }
        else
        {
            updated.remove(DataComponents.DYED_COLOR);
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

        Registry<TrimPattern> patterns = mc.level.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN);
        Registry<TrimMaterial> materials = mc.level.registryAccess().lookupOrThrow(Registries.TRIM_MATERIAL);
        List<String> ids = new ArrayList<>();

        patterns.keySet().forEach((id) -> ids.add(id.toString()));
        ids.sort(String::compareToIgnoreCase);

        UIListOverlayPanel overlay = new UIListOverlayPanel(UIKeys.FORMS_EDITORS_ITEM_TRIM_PATTERN, (value) ->
        {
            Identifier id = Identifier.tryParse(value);
            Holder<TrimPattern> patternEntry = id == null ? null : patterns.get(id).orElse(null);

            if (patternEntry == null)
            {
                return;
            }

            ArmorTrim existing = this.stack.get(DataComponents.TRIM);
            Holder<TrimMaterial> materialEntry = existing != null
                ? existing.material()
                : materials.listElements().findFirst().orElse(null);

            if (materialEntry != null)
            {
                ItemStack updated = this.stack.copy();

                updated.set(DataComponents.TRIM, new ArmorTrim(materialEntry, patternEntry));
                this.commit(updated);
            }
        });

        overlay.addValues(ids);

        ArmorTrim existing = this.stack.get(DataComponents.TRIM);

        if (existing != null && existing.pattern().unwrapKey().isPresent())
        {
            overlay.setValue(existing.pattern().unwrapKey().get().identifier().toString());
        }

        UIOverlay.addOverlay(this.getContext(), overlay, 0.35F, 0.5F);
    }

    private void openTrimMaterialPicker()
    {
        Minecraft mc = Minecraft.getInstance();

        if (mc.level == null || this.stack.isEmpty())
        {
            return;
        }

        Registry<TrimPattern> patterns = mc.level.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN);
        Registry<TrimMaterial> materials = mc.level.registryAccess().lookupOrThrow(Registries.TRIM_MATERIAL);
        List<String> ids = new ArrayList<>();

        materials.keySet().forEach((id) -> ids.add(id.toString()));
        ids.sort(String::compareToIgnoreCase);

        UIListOverlayPanel overlay = new UIListOverlayPanel(UIKeys.FORMS_EDITORS_ITEM_TRIM_MATERIAL, (value) ->
        {
            Identifier id = Identifier.tryParse(value);
            Holder<TrimMaterial> materialEntry = id == null ? null : materials.get(id).orElse(null);

            if (materialEntry == null)
            {
                return;
            }

            ArmorTrim existing = this.stack.get(DataComponents.TRIM);
            Holder<TrimPattern> patternEntry = existing != null
                ? existing.pattern()
                : patterns.listElements().findFirst().orElse(null);

            if (patternEntry != null)
            {
                ItemStack updated = this.stack.copy();

                updated.set(DataComponents.TRIM, new ArmorTrim(materialEntry, patternEntry));
                this.commit(updated);
            }
        });

        overlay.addValues(ids);

        ArmorTrim existing = this.stack.get(DataComponents.TRIM);

        if (existing != null && existing.material().unwrapKey().isPresent())
        {
            overlay.setValue(existing.material().unwrapKey().get().identifier().toString());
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

        updated.remove(DataComponents.TRIM);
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
