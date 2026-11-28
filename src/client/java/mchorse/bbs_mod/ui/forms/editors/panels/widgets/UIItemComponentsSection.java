package mchorse.bbs_mod.ui.forms.editors.panels.widgets;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.UI;

import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.DyedColorComponent;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.item.PotionItem;
import net.minecraft.item.TippedArrowItem;
import net.minecraft.item.equipment.trim.ArmorTrim;
import net.minecraft.item.equipment.trim.ArmorTrimMaterial;
import net.minecraft.item.equipment.trim.ArmorTrimPattern;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Identifier;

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
            PotionContentsComponent contents = this.stack.get(DataComponentTypes.POTION_CONTENTS);
            int rgb = contents != null ? contents.getColor() : 0x385DC6;

            this.dyeColor.setColor(rgb & 0xFFFFFF);
        }
        else
        {
            DyedColorComponent dyed = this.stack.get(DataComponentTypes.DYED_COLOR);

            this.dyeColor.setColor(dyed != null ? (dyed.rgb() & 0xFFFFFF) : DyedColorComponent.DEFAULT_COLOR);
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
            PotionContentsComponent existing = updated.getOrDefault(DataComponentTypes.POTION_CONTENTS, PotionContentsComponent.DEFAULT);

            updated.set(DataComponentTypes.POTION_CONTENTS, new PotionContentsComponent(existing.potion(), Optional.of(rgb), existing.customEffects(), existing.customName()));
        }
        else
        {
            updated.set(DataComponentTypes.DYED_COLOR, new DyedColorComponent(rgb, true));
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
            PotionContentsComponent existing = updated.get(DataComponentTypes.POTION_CONTENTS);

            if (existing != null)
            {
                updated.set(DataComponentTypes.POTION_CONTENTS, new PotionContentsComponent(existing.potion(), Optional.empty(), existing.customEffects(), existing.customName()));
            }
        }
        else
        {
            updated.remove(DataComponentTypes.DYED_COLOR);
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

        Registry<ArmorTrimPattern> patterns = mc.world.getRegistryManager().getOrThrow(RegistryKeys.TRIM_PATTERN);
        Registry<ArmorTrimMaterial> materials = mc.world.getRegistryManager().getOrThrow(RegistryKeys.TRIM_MATERIAL);
        List<String> ids = new ArrayList<>();

        patterns.getIds().forEach((id) -> ids.add(id.toString()));
        ids.sort(String::compareToIgnoreCase);

        UIListOverlayPanel overlay = new UIListOverlayPanel(UIKeys.FORMS_EDITORS_ITEM_TRIM_PATTERN, (value) ->
        {
            Identifier id = Identifier.tryParse(value);
            RegistryEntry<ArmorTrimPattern> patternEntry = id == null ? null : patterns.getEntry(id).orElse(null);

            if (patternEntry == null)
            {
                return;
            }

            ArmorTrim existing = this.stack.get(DataComponentTypes.TRIM);
            RegistryEntry<ArmorTrimMaterial> materialEntry = existing != null
                ? existing.material()
                : materials.streamEntries().findFirst().orElse(null);

            if (materialEntry != null)
            {
                ItemStack updated = this.stack.copy();

                updated.set(DataComponentTypes.TRIM, new ArmorTrim(materialEntry, patternEntry));
                this.commit(updated);
            }
        });

        overlay.addValues(ids);

        ArmorTrim existing = this.stack.get(DataComponentTypes.TRIM);

        if (existing != null && existing.pattern().getKey().isPresent())
        {
            overlay.setValue(existing.pattern().getKey().get().getValue().toString());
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

        Registry<ArmorTrimPattern> patterns = mc.world.getRegistryManager().getOrThrow(RegistryKeys.TRIM_PATTERN);
        Registry<ArmorTrimMaterial> materials = mc.world.getRegistryManager().getOrThrow(RegistryKeys.TRIM_MATERIAL);
        List<String> ids = new ArrayList<>();

        materials.getIds().forEach((id) -> ids.add(id.toString()));
        ids.sort(String::compareToIgnoreCase);

        UIListOverlayPanel overlay = new UIListOverlayPanel(UIKeys.FORMS_EDITORS_ITEM_TRIM_MATERIAL, (value) ->
        {
            Identifier id = Identifier.tryParse(value);
            RegistryEntry<ArmorTrimMaterial> materialEntry = id == null ? null : materials.getEntry(id).orElse(null);

            if (materialEntry == null)
            {
                return;
            }

            ArmorTrim existing = this.stack.get(DataComponentTypes.TRIM);
            RegistryEntry<ArmorTrimPattern> patternEntry = existing != null
                ? existing.pattern()
                : patterns.streamEntries().findFirst().orElse(null);

            if (patternEntry != null)
            {
                ItemStack updated = this.stack.copy();

                updated.set(DataComponentTypes.TRIM, new ArmorTrim(materialEntry, patternEntry));
                this.commit(updated);
            }
        });

        overlay.addValues(ids);

        ArmorTrim existing = this.stack.get(DataComponentTypes.TRIM);

        if (existing != null && existing.material().getKey().isPresent())
        {
            overlay.setValue(existing.material().getKey().get().getValue().toString());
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

        updated.remove(DataComponentTypes.TRIM);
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
