package mchorse.bbs_mod.api.adapter.hud;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.DynamicOps;

/** Keeps full item components, including typed NBT arrays, across the portable string boundary. */
public final class HotbarItems
{
    private HotbarItems()
    {}

    public static String encode(ItemStack stack)
    {
        return encode(stack, NbtOps.INSTANCE);
    }

    public static String encode(ItemStack stack, HolderLookup.Provider registries)
    {
        return encode(stack, RegistryOps.create(NbtOps.INSTANCE, registries));
    }

    private static String encode(ItemStack stack, DynamicOps<Tag> operations)
    {
        if (stack == null || stack.isEmpty())
        {
            return "";
        }
        return ItemStack.CODEC.encodeStart(operations, stack).result().map(Object::toString).orElse("");
    }

    public static ItemStack decode(String data)
    {
        return decode(data, NbtOps.INSTANCE);
    }

    public static ItemStack decode(String data, HolderLookup.Provider registries)
    {
        return decode(data, RegistryOps.create(NbtOps.INSTANCE, registries));
    }

    private static ItemStack decode(String data, DynamicOps<Tag> operations)
    {
        if (data == null || data.isBlank())
        {
            return ItemStack.EMPTY;
        }
        try
        {
            return ItemStack.CODEC.parse(operations, TagParser.parseTag(data)).result().orElse(ItemStack.EMPTY);
        }
        catch (CommandSyntaxException | RuntimeException exception)
        {
            return ItemStack.EMPTY;
        }
    }
}
