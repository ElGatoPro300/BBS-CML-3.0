package mchorse.bbs_mod.mixin.client;

import net.minecraft.world.level.block.entity.ChestLidController;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ChestLidController.class)
public interface ChestLidAnimatorAccessor
{
    @Accessor("openness")
    void bbs$setProgress(float progress);

    @Accessor("oOpenness")
    void bbs$setLastProgress(float lastProgress);
}
