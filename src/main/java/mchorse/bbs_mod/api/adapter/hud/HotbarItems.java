package mchorse.bbs_mod.api.adapter.hud;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringNbtReader;
import net.minecraft.registry.RegistryOps;
import net.minecraft.registry.RegistryWrapper;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.DynamicOps;

/** Keeps full item NBT, including typed arrays, across the portable string boundary. */
public final class HotbarItems
{
    private HotbarItems()
    {}

    public static String encode(ItemStack stack)
    {
        return encode(stack, NbtOps.INSTANCE);
    }

    public static String encode(ItemStack stack, RegistryWrapper.WrapperLookup registries)
    {
        return encode(stack, RegistryOps.of(NbtOps.INSTANCE, registries));
    }

    private static String encode(ItemStack stack, DynamicOps<NbtElement> operations)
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

    public static ItemStack decode(String data, RegistryWrapper.WrapperLookup registries)
    {
        return decode(data, RegistryOps.of(NbtOps.INSTANCE, registries));
    }

    private static ItemStack decode(String data, DynamicOps<NbtElement> operations)
    {
        if (data == null || data.isBlank())
        {
            return ItemStack.EMPTY;
        }
        try
        {
            return ItemStack.CODEC.parse(operations, StringNbtReader.parse(data)).result().orElse(ItemStack.EMPTY);
        }
        catch (CommandSyntaxException | RuntimeException exception)
        {
            return ItemStack.EMPTY;
        }
    }
}
