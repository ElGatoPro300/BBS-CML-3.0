package mchorse.bbs_mod.mixin.client;

import net.minecraft.block.entity.ShulkerBoxBlockEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ShulkerBoxBlockEntity.class)
public interface ShulkerBoxBlockEntityAccessor
{
    @Accessor("animationProgress")
    void bbs$setAnimationProgress(float progress);

    @Accessor("prevAnimationProgress")
    void bbs$setPrevAnimationProgress(float prevProgress);
}
