package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.renderer.item.CastRod;
import mchorse.bbs_mod.client.renderer.item.FishingRods;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.properties.conditional.FishingRodCast;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

/** The rods of a film with their line out take the model of the cast one, the one of the resource packs included. */
@Mixin(FishingRodCast.class)
public class CastRodPredicateMixin
{
    @ModifyReturnValue(method = "get", at = @At("RETURN"))
    private boolean bbs$castRod(boolean original, ItemStack stack, ClientLevel world, LivingEntity entity, int seed, ItemDisplayContext mode)
    {
        return original || (FishingRods.is(stack) && CastRod.isCast(entity, stack));
    }
}
