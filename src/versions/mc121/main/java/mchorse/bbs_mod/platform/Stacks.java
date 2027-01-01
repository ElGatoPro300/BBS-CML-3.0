package mchorse.bbs_mod.platform;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;
import java.util.Optional;

/** The data an item stack carries, which is in its components since 1.20.5 and in its NBT before. */
public final class Stacks
{
    private Stacks()
    {}

    /** Whether both are the same item with the same data, whatever their counts. */
    public static boolean same(ItemStack a, ItemStack b)
    {
        return ItemStack.isSameItemSameComponents(a, b);
    }

    /** @return the stack of the data, or an empty one */
    public static ItemStack read(HolderLookup.Provider registries, CompoundTag data)
    {
        return ItemStack.parseOptional(registries, data);
    }

    public static int useDuration(ItemStack stack, LivingEntity user)
    {
        return stack.getUseDuration(user);
    }

    public static int chargeDuration(ItemStack crossbow, LivingEntity user)
    {
        return CrossbowItem.getChargeDuration(crossbow, user);
    }

    public static boolean isFood(ItemStack stack)
    {
        return stack.has(DataComponents.FOOD);
    }

    /** @return a copy of what other mods or commands left in the stack, or {@code null} */
    public static CompoundTag customData(ItemStack stack)
    {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);

        return data == null ? null : data.copyTag();
    }

    public static void setCustomData(ItemStack stack, CompoundTag data)
    {
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
    }

    /** @return a copy of the data of the block entity the stack places, or {@code null} */
    public static CompoundTag blockEntity(ItemStack stack)
    {
        CustomData data = stack.get(DataComponents.BLOCK_ENTITY_DATA);

        return data == null ? null : data.copyTag();
    }

    public static void setBlockEntity(ItemStack stack, CompoundTag data)
    {
        stack.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(data));
    }

    /** Gives a property of its block to the stack. */
    public static void setBlockProperty(ItemStack stack, String name, String value)
    {
        stack.set(DataComponents.BLOCK_STATE, new BlockItemStateProperties(Map.of(name, value)));
    }

    /** @return the state with the properties the stack has for its block */
    public static BlockState withBlockProperties(BlockState state, ItemStack stack)
    {
        return stack.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY).apply(state);
    }

    public static void setCustomModel(ItemStack stack, int model)
    {
        stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(model));
    }

    /** Draws the stack with glint or without it, whatever it has. */
    public static void setGlint(ItemStack stack, boolean glint)
    {
        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, glint);
    }

    public static boolean hasName(ItemStack stack)
    {
        return stack.has(DataComponents.CUSTOM_NAME);
    }

    /** @param name {@code null} for the one of the item */
    public static void setName(ItemStack stack, Component name)
    {
        stack.set(DataComponents.CUSTOM_NAME, name);
    }

    public static void copyName(ItemStack from, ItemStack to)
    {
        to.set(DataComponents.CUSTOM_NAME, from.get(DataComponents.CUSTOM_NAME));
    }

    /** @return the color of a piece of armor that is dyed, or {@code null} when it has none */
    public static Integer armorColor(ArmorItem item, ItemStack stack)
    {
        DyedItemColor dyed = stack.get(DataComponents.DYED_COLOR);

        return dyed == null ? null : dyed.rgb();
    }

    /** @return the color the stack was dyed with, without alpha, or the one of the leather */
    public static int dye(ItemStack stack)
    {
        DyedItemColor dyed = stack.get(DataComponents.DYED_COLOR);

        return dyed != null ? dyed.rgb() & 0xFFFFFF : DyedItemColor.LEATHER_COLOR;
    }

    public static void setDye(ItemStack stack, int rgb)
    {
        stack.set(DataComponents.DYED_COLOR, new DyedItemColor(rgb, true));
    }

    public static void removeDye(ItemStack stack)
    {
        stack.remove(DataComponents.DYED_COLOR);
    }

    public static int potionColor(ItemStack stack)
    {
        PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);

        return contents != null ? contents.getColor() : 0x385DC6;
    }

    public static void setPotionColor(ItemStack stack, int rgb)
    {
        PotionContents contents = stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);

        stack.set(DataComponents.POTION_CONTENTS, new PotionContents(contents.potion(), Optional.of(rgb), contents.customEffects()));
    }

    public static void removePotionColor(ItemStack stack)
    {
        PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);

        if (contents != null)
        {
            stack.set(DataComponents.POTION_CONTENTS, new PotionContents(contents.potion(), Optional.empty(), contents.customEffects()));
        }
    }
}
