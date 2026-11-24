package mchorse.bbs_mod.mixin.client;

import net.minecraft.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Whether the entity is in water: the renderers of fish and others read it to pose the mob (a fish out of the water lies on its side). */
@Mixin(Entity.class)
public interface EntityWaterAccessor
{
    @Accessor("touchingWater")
    boolean bbs$isTouchingWater();

    @Accessor("touchingWater")
    void bbs$setTouchingWater(boolean touchingWater);
}
