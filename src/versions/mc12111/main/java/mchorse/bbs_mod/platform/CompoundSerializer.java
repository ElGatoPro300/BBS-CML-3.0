package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.BBSMod;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricTrackedDataRegistry;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.syncher.EntityDataSerializer;

/** Sends compounds in the tracked data of the entities, which the game does not do by itself since 1.21.9. */
final class CompoundSerializer implements EntityDataSerializer<CompoundTag>
{
    private CompoundSerializer()
    {}

    static EntityDataSerializer<CompoundTag> register()
    {
        CompoundSerializer serializer = new CompoundSerializer();

        FabricTrackedDataRegistry.register(Ids.of(BBSMod.MOD_ID, "compound"), serializer);

        return serializer;
    }

    @Override
    public StreamCodec<? super RegistryFriendlyByteBuf, CompoundTag> codec()
    {
        return ByteBufCodecs.COMPOUND_TAG;
    }

    @Override
    public CompoundTag copy(CompoundTag value)
    {
        return value.copy();
    }
}
