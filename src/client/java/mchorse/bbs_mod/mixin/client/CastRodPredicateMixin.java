package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.renderer.item.CastRod;
import mchorse.bbs_mod.client.renderer.item.FishingRods;

import net.minecraft.client.item.ModelPredicateProvider;
import net.minecraft.client.item.ModelPredicateProviderRegistry;
import net.minecraft.item.Item;
import net.minecraft.util.Identifier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

/** The rods of a film with their line out take the model of the cast one, the one of the resource packs included. */
@Mixin(ModelPredicateProviderRegistry.class)
public class CastRodPredicateMixin
{
    @ModifyReturnValue(method = "get", at = @At("RETURN"))
    private static ModelPredicateProvider bbs$castRod(ModelPredicateProvider original, Item item, Identifier id)
    {
        if (original == null || !FishingRods.is(item) || !id.getPath().equals("cast"))
        {
            return original;
        }

        return (stack, world, entity, seed) -> CastRod.isCast(entity, stack)
            ? 1F : original.call(stack, world, entity, seed);
    }
}
