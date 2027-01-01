package mchorse.bbs_mod.platform;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.DyeableArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

/** The data an item stack carries, which is in its components since 1.20.5 and in its NBT before. */
public final class Stacks
{
    private Stacks()
    {}

    /** The key of the glint a stack is drawn with, which the mixin of the stack reads. */
    public static final String GLINT = "bbs_render_glint";

    private static final String BLOCK_ENTITY = "BlockEntityTag";
    private static final String BLOCK_STATE = "BlockStateTag";

    /** Whether both are the same item with the same data, whatever their counts. */
    public static boolean same(ItemStack a, ItemStack b)
    {
        return ItemStack.isSameItemSameTags(a, b);
    }

    /** @return the stack of the data, or an empty one */
    public static ItemStack read(HolderLookup.Provider registries, CompoundTag data)
    {
        return ItemStack.of(data);
    }

    public static int useDuration(ItemStack stack, LivingEntity user)
    {
        return stack.getUseDuration();
    }

    public static int chargeDuration(ItemStack crossbow, LivingEntity user)
    {
        return CrossbowItem.getChargeDuration(crossbow);
    }

    public static boolean isFood(ItemStack stack)
    {
        return stack.isEdible();
    }

    /** @return a copy of what other mods or commands left in the stack, or {@code null}; here all its data is together */
    public static CompoundTag customData(ItemStack stack)
    {
        return stack.getTag() == null ? null : stack.getTag().copy();
    }

    public static void setCustomData(ItemStack stack, CompoundTag data)
    {
        stack.setTag(data);
    }

    /** @return a copy of the data of the block entity the stack places, or {@code null} */
    public static CompoundTag blockEntity(ItemStack stack)
    {
        CompoundTag data = stack.getTagElement(BLOCK_ENTITY);

        return data == null ? null : data.copy();
    }

    public static void setBlockEntity(ItemStack stack, CompoundTag data)
    {
        stack.addTagElement(BLOCK_ENTITY, data);
    }

    /** Gives a property of its block to the stack. */
    public static void setBlockProperty(ItemStack stack, String name, String value)
    {
        CompoundTag state = new CompoundTag();

        state.putString(name, value);
        stack.addTagElement(BLOCK_STATE, state);
    }

    /** @return the state with the properties the stack has for its block */
    public static BlockState withBlockProperties(BlockState state, ItemStack stack)
    {
        CompoundTag tag = stack.getTagElement(BLOCK_STATE);

        if (tag == null)
        {
            return state;
        }

        for (String key : tag.getAllKeys())
        {
            Property<?> property = state.getBlock().getStateDefinition().getProperty(key);

            if (property != null)
            {
                state = withProperty(state, property, tag.getString(key));
            }
        }

        return state;
    }

    private static <T extends Comparable<T>> BlockState withProperty(BlockState state, Property<T> property, String value)
    {
        return property.getValue(value).map((parsed) -> state.setValue(property, parsed)).orElse(state);
    }

    public static void setCustomModel(ItemStack stack, int model)
    {
        stack.getOrCreateTag().putInt("CustomModelData", model);
    }

    /** Draws the stack with glint or without it, whatever it has. */
    public static void setGlint(ItemStack stack, boolean glint)
    {
        stack.getOrCreateTag().putBoolean(GLINT, glint);
    }

    public static boolean hasName(ItemStack stack)
    {
        return stack.hasCustomHoverName();
    }

    /** @param name {@code null} for the one of the item */
    public static void setName(ItemStack stack, Component name)
    {
        stack.setHoverName(name);
    }

    public static void copyName(ItemStack from, ItemStack to)
    {
        to.setHoverName(from.getHoverName());
    }

    /** @return the color of a piece of armor that can be dyed, or {@code null} when it cannot */
    public static Integer armorColor(ArmorItem item, ItemStack stack)
    {
        return item instanceof DyeableArmorItem dyeable ? dyeable.getColor(stack) : null;
    }

    /** @return the color the stack was dyed with, without alpha, or the one of the leather */
    public static int dye(ItemStack stack)
    {
        CompoundTag display = stack.getTagElement(ItemStack.TAG_DISPLAY);

        return display != null && display.contains(ItemStack.TAG_COLOR, Tag.TAG_ANY_NUMERIC) ? display.getInt(ItemStack.TAG_COLOR) & 0xFFFFFF : 0xA06540;
    }

    public static void setDye(ItemStack stack, int rgb)
    {
        stack.getOrCreateTagElement(ItemStack.TAG_DISPLAY).putInt(ItemStack.TAG_COLOR, rgb);
    }

    public static void removeDye(ItemStack stack)
    {
        CompoundTag display = stack.getTagElement(ItemStack.TAG_DISPLAY);

        if (display != null)
        {
            display.remove(ItemStack.TAG_COLOR);
        }
    }

    public static int potionColor(ItemStack stack)
    {
        return PotionUtils.getColor(stack);
    }

    public static void setPotionColor(ItemStack stack, int rgb)
    {
        stack.getOrCreateTag().putInt("CustomPotionColor", rgb);
    }

    public static void removePotionColor(ItemStack stack)
    {
        stack.removeTagKey("CustomPotionColor");
    }
}
