package mchorse.bbs_mod.platform;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.block.Block;

import java.util.Optional;
import java.util.stream.Stream;

/** What is asked to the registries of the game. */
public final class GameRegistries
{
    private GameRegistries()
    {}

    /** @return the value of the id, or the default one of the registry, which can be {@code null} */
    public static <T> T value(Registry<T> registry, ResourceLocation id)
    {
        return registry.get(id);
    }

    public static <T> Optional<Holder.Reference<T>> holder(Registry<T> registry, ResourceLocation id)
    {
        return registry.getHolder(ResourceKey.create(registry.key(), id));
    }

    public static <T> Stream<Holder.Reference<T>> holders(Registry<T> registry)
    {
        return registry.holders();
    }

    /** @return a registry that comes with the world */
    public static <T> Registry<T> ofWorld(RegistryAccess registries, ResourceKey<? extends Registry<? extends T>> key)
    {
        return registries.registryOrThrow(key);
    }

    public static HolderLookup<Block> blocks()
    {
        return BuiltInRegistries.BLOCK.asLookup();
    }

    public static ResourceLocation id(SoundEvent sound)
    {
        return sound.getLocation();
    }
}
