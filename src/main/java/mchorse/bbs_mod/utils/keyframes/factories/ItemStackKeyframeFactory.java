package mchorse.bbs_mod.utils.keyframes.factories;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.platform.Stacks;
import mchorse.bbs_mod.utils.interps.IInterp;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.DynamicOps;

import java.util.Optional;

/**
 * Saves item stacks with the registries of the world: the components of a stack that point into a registry
 * (enchantments, armor trims) cannot be encoded or decoded with plain NBT operations and would be dropped.
 */
public class ItemStackKeyframeFactory implements IKeyframeFactory<ItemStack>
{
    @Override
    public ItemStack fromData(BaseType data)
    {
        return this.fromData(data, BBSMod.getRegistryManager());
    }

    public ItemStack fromData(BaseType data, HolderLookup.Provider registries)
    {
        if (data == null)
        {
            return ItemStack.EMPTY;
        }

        Tag nbt = DataStorageUtils.toNbt(data);
        HolderLookup.Provider lookup = registries != null ? registries : BBSMod.getRegistryManager();

        if (lookup == null)
        {
            /* Before the world is joined only plain stacks can be read. */
            return ItemStack.CODEC.decode(NbtOps.INSTANCE, nbt).result().map(Pair::getFirst).orElse(ItemStack.EMPTY);
        }

        DynamicOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, lookup);
        Optional<ItemStack> decoded = ItemStack.CODEC.decode(ops, nbt).result().map(Pair::getFirst);

        if (decoded.isPresent())
        {
            return decoded.get();
        }

        /* Older or partly damaged entries still often decode this way. */
        if (nbt instanceof CompoundTag compound)
        {
            return Stacks.read(lookup, compound);
        }

        return ItemStack.EMPTY;
    }

    @Override
    public BaseType toData(ItemStack value)
    {
        return this.toData(value, BBSMod.getRegistryManager());
    }

    public BaseType toData(ItemStack value, HolderLookup.Provider registries)
    {
        if (value == null || value.isEmpty())
        {
            return new MapType();
        }

        HolderLookup.Provider lookup = registries != null ? registries : BBSMod.getRegistryManager();
        DynamicOps<Tag> ops = lookup == null ? NbtOps.INSTANCE : RegistryOps.create(NbtOps.INSTANCE, lookup);
        Optional<Tag> result = ItemStack.CODEC.encodeStart(ops, value).result();

        return result.map(DataStorageUtils::fromNbt).orElse(new MapType());
    }

    @Override
    public ItemStack createEmpty()
    {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean compare(Object a, Object b)
    {
        if (a instanceof ItemStack itemA && b instanceof ItemStack itemB)
        {
            return ItemStack.matches(itemA, itemB);
        }

        return false;
    }

    @Override
    public ItemStack copy(ItemStack value)
    {
        return value.copy();
    }

    @Override
    public ItemStack interpolate(ItemStack preA, ItemStack a, ItemStack b, ItemStack postB, IInterp interpolation, float x)
    {
        return a;
    }
}
