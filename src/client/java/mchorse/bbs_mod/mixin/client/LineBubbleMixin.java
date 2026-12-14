package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.particles.BubbleParticle;
import mchorse.bbs_mod.forms.particles.ManagedVanillaParticle;

import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

/**
 * The bubbles of the game die out of the water by themselves. The ones of a fishing line live where
 * its own rule says, so for them the water is not asked.
 */
@Mixin(targets = {
    "net.minecraft.client.particle.BubbleParticle",
    "net.minecraft.client.particle.BubbleColumnUpParticle",
    "net.minecraft.client.particle.WaterCurrentDownParticle"
})
public class LineBubbleMixin implements BubbleParticle
{
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/material/FluidState;is(Lnet/minecraft/tags/TagKey;)Z"))
    private boolean bbs$lineBubble(FluidState fluid, TagKey<Fluid> tag, Operation<Boolean> original)
    {
        return ((ManagedVanillaParticle) (Object) this).bbs$isFreeOfWater() || original.call(fluid, tag);
    }
}
