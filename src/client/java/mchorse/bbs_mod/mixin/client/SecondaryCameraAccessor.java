package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.world.BlockView;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Initializes a separate camera without invoking the core's global camera controller.
 */
@Mixin(Camera.class)
public interface SecondaryCameraAccessor
{
    @Accessor("area")
    void bbs$setArea(BlockView area);

    @Accessor("focusedEntity")
    void bbs$setEntity(Entity entity);

    @Accessor("ready")
    void bbs$setReady(boolean ready);
}
