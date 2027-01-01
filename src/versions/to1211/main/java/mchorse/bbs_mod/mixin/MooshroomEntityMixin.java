package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.BBSMod;

import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.cow.MushroomCow;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

/** The cow that a sheared mooshroom becomes is not a birth for the capture: vanilla does not convert it with MobEntity#convertTo. */
@Mixin(MushroomCow.class)
public class MooshroomEntityMixin
{
    @WrapMethod(method = "shear(Lnet/minecraft/sounds/SoundSource;)V")
    private void bbs$shear(SoundSource category, Operation<Void> original)
    {
        BBSMod.getActions().transformMob((Entity) (Object) this, () -> original.call(category));
    }
}
