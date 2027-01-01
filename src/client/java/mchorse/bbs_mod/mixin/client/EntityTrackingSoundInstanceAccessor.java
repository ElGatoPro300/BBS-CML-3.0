package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.resources.sounds.EntityBoundSoundInstance;
import net.minecraft.world.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Which entity a sound follows: the game keeps it in a private field. */
@Mixin(EntityBoundSoundInstance.class)
public interface EntityTrackingSoundInstanceAccessor
{
    @Accessor("entity")
    Entity bbs$getEntity();
}
