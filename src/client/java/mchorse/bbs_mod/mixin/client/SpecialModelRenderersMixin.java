package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.client.renderer.item.GunItemRenderer;
import mchorse.bbs_mod.client.renderer.item.ModelBlockItemRenderer;

import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.renderer.special.SpecialModelRenderers;
import net.minecraft.core.Registry;
import net.minecraft.core.WritableRegistry;
import net.minecraft.resources.Identifier;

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
        MapCodec<? extends SpecialModelRenderer.Unbaked<?>> gunCodec = GunItemRenderer.Unbaked.CODEC;
        MapCodec<? extends SpecialModelRenderer.Unbaked<?>> modelBlockCodec = ModelBlockItemRenderer.Unbaked.CODEC;

        Registry.register(registry, Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "gun"), gunCodec);
        Registry.register(registry, Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "model_block"), modelBlockCodec);
    }
}
