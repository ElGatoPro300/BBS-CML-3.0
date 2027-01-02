package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.renderers.mob.EntityWaterOverride;

import net.minecraft.world.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Allows mob form rendering to temporarily override {@link Entity#isInWater()} without mutating fluid trackers. */
@Mixin(Entity.class)
public abstract class EntityWaterMixin implements EntityWaterOverride
{
    @Unique
    private Boolean bbs$waterOverride;

    @Override
    public Boolean bbs$getWaterOverride()
    {
        return this.bbs$waterOverride;
    }

    @Override
    public void bbs$setWaterOverride(Boolean touchingWater)
    {
        this.bbs$waterOverride = touchingWater;
    }

    @Inject(method = "isInWater", at = @At("HEAD"), cancellable = true)
    private void bbs$overrideIsInWater(CallbackInfoReturnable<Boolean> info)
    {
        if (this.bbs$waterOverride != null)
        {
            info.setReturnValue(this.bbs$waterOverride);
        }
    }
}
