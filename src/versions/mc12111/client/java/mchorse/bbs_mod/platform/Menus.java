package mchorse.bbs_mod.platform;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.trading.MerchantOffers;

import java.util.Collection;
import java.util.List;

/** The trades and the effects of the screens of the game, as the films keep them. */
public final class Menus
{
    private Menus()
    {}

    public static void writeOffers(CompoundTag data, MerchantOffers offers, HolderLookup.Provider registries)
    {
        data.put("offers", MerchantOffers.CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), offers).getOrThrow());
    }

    public static MerchantOffers readOffers(CompoundTag data, HolderLookup.Provider registries)
    {
        return MerchantOffers.CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE), Tags.getCompound(data, "offers")).result().orElseGet(MerchantOffers::new);
    }

    public static void writeEffects(CompoundTag data, Collection<MobEffectInstance> effects, HolderLookup.Provider registries)
    {
        data.put("values", MobEffectInstance.CODEC.listOf().encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), List.copyOf(effects)).getOrThrow());
    }

    public static List<MobEffectInstance> readEffects(CompoundTag data, HolderLookup.Provider registries)
    {
        return data.contains("values")
            ? MobEffectInstance.CODEC.listOf().parse(registries.createSerializationContext(NbtOps.INSTANCE), data.get("values")).result().orElseGet(List::of)
            : List.of();
    }
}
