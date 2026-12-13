package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.renderer.item.CastRod;
import mchorse.bbs_mod.client.renderer.item.FishingRods;

import net.minecraft.client.render.item.property.bool.FishingRodCastProperty;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ModelTransformationMode;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

/** The rods of a film with their line out take the model of the cast one, the one of the resource packs included. */
@Mixin(FishingRodCastProperty.class)
public class CastRodPredicateMixin
{
    @ModifyReturnValue(method = "getValue", at = @At("RETURN"))
    private boolean bbs$castRod(boolean original, ItemStack stack, ClientWorld world, LivingEntity entity, int seed, ModelTransformationMode mode)
    {
        return original || (FishingRods.is(stack) && CastRod.isCast(entity, stack));
    }
}
