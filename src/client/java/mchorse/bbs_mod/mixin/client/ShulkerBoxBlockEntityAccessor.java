package mchorse.bbs_mod.mixin.client;

import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ShulkerBoxBlockEntity.class)
public interface ShulkerBoxBlockEntityAccessor
{
    @Accessor("progress")
    void bbs$setAnimationProgress(float progress);

    @Accessor("progressOld")
    void bbs$setPrevAnimationProgress(float prevProgress);
}
