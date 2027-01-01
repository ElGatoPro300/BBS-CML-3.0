package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.BBSMod;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.cow.MushroomCow;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

/** The cow that a sheared mooshroom becomes is not a birth for the capture: vanilla does not convert it with MobEntity#convertTo. */
@Mixin(MushroomCow.class)
public class MooshroomEntityMixin
{
    @WrapMethod(method = "shear(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/sounds/SoundSource;Lnet/minecraft/world/item/ItemStack;)V")
    private void bbs$shear(ServerLevel world, SoundSource category, ItemStack shears, Operation<Void> original)
    {
        BBSMod.getActions().transformMob((Entity) (Object) this, () -> original.call(world, category, shears));
    }
}
