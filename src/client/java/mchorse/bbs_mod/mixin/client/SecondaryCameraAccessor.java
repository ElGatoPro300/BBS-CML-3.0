package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Initializes a separate camera without invoking the core's global camera controller.
 */
@Mixin(Camera.class)
public interface SecondaryCameraAccessor
{
    @Accessor("level")
    void bbs$setArea(BlockGetter area);

    @Accessor("entity")
    void bbs$setEntity(Entity entity);

    @Accessor("initialized")
    void bbs$setReady(boolean ready);
}
