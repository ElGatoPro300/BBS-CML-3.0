package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.BBSMod;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.passive.PigEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.server.world.ServerWorld;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

/** What a lightning makes of a pig or a villager is not a birth for the capture: vanilla does not convert them with MobEntity#convertTo. */
@Mixin({PigEntity.class, VillagerEntity.class})
public class LightningConversionMixin
{
    @WrapMethod(method = "onStruckByLightning(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/entity/LightningEntity;)V")
    private void bbs$strike(ServerWorld world, LightningEntity lightning, Operation<Void> original)
    {
        BBSMod.getActions().transformMob((Entity) (Object) this, () -> original.call(world, lightning));
    }
}
