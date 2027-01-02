package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.platform.PlatformItemRenderer;

import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.renderer.special.SpecialModelRenderers;
import net.minecraft.core.WritableRegistry;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.serialization.MapCodec;

@Mixin(SpecialModelRenderers.class)
public class SpecialModelRenderersMixin
{
    @Inject(method = "bootstrap", at = @At("TAIL"))
    private static void bbs$registerModSpecialModels(WritableRegistry<MapCodec<? extends SpecialModelRenderer.Unbaked<?>>> registry, CallbackInfo ci)
    {
        PlatformItemRenderer.fill(registry);
    }
}
