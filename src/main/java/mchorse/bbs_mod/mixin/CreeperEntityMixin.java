package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.BBSMod;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Creeper;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A creeper that explodes is gone without being damaged: it is saved before, so it comes back with the world. */
@Mixin(Creeper.class)
public class CreeperEntityMixin
{
    @Inject(method = "explodeCreeper()V", at = @At("HEAD"))
    private void bbs$saveBeforeExploding(CallbackInfo info)
    {
        Entity creeper = (Entity) (Object) this;

        if (!creeper.level().isClientSide())
        {
            BBSMod.getActions().changedEntity(creeper);
        }
    }
}
