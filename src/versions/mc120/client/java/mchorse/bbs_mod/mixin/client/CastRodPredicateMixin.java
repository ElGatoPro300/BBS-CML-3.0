package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.renderer.item.CastRod;
import mchorse.bbs_mod.client.renderer.item.FishingRods;

import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.renderer.item.ItemPropertyFunction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

/** The rods of a film with their line out take the model of the cast one, the one of the resource packs included. */
@Mixin(ItemProperties.class)
public class CastRodPredicateMixin
{
    @ModifyReturnValue(method = "getProperty", at = @At("RETURN"))
    private static ItemPropertyFunction bbs$castRod(ItemPropertyFunction original, Item item, ResourceLocation id)
    {
        if (original == null || !FishingRods.is(item.getDefaultInstance()) || !id.getPath().equals("cast"))
        {
            return original;
        }

        return (stack, world, entity, seed) -> CastRod.isCast(entity, stack)
            ? 1F : original.call(stack, world, entity, seed);
    }
}
