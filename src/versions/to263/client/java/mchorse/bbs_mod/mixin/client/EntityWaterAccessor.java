package mchorse.bbs_mod.mixin.client;

import net.minecraft.world.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Whether the entity is in water: the renderers of fish and others read it to pose the mob (a fish out of the water lies on its side). */
@Mixin(Entity.class)
public interface EntityWaterAccessor
{
    @Accessor("wasTouchingWater")
    boolean bbs$isTouchingWater();

    @Accessor("wasTouchingWater")
    void bbs$setTouchingWater(boolean touchingWater);
}
