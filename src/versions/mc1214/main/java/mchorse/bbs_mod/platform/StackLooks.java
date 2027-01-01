package mchorse.bbs_mod.platform;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.CustomModelData;

import java.util.List;
import java.util.Optional;

/** How the stacks of an item look, which their data says in another way in each version of the game. */
public final class StackLooks
{
    private StackLooks()
    {}

    public static void setCustomModel(ItemStack stack, int model)
    {
        stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of((float) model), List.of(), List.of(), List.of()));
    }

    public static void setPotionColor(ItemStack stack, int rgb)
    {
        PotionContents contents = stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);

        stack.set(DataComponents.POTION_CONTENTS, new PotionContents(contents.potion(), Optional.of(rgb), contents.customEffects(), contents.customName()));
    }

    public static void removePotionColor(ItemStack stack)
    {
        PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);

        if (contents != null)
        {
            stack.set(DataComponents.POTION_CONTENTS, new PotionContents(contents.potion(), Optional.empty(), contents.customEffects(), contents.customName()));
        }
    }
}
