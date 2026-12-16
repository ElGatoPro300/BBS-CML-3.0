package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.client.renderer.ModelBlockEntityRenderer;

import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.WritableRegistry;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockEntityRenderers.class)
public class BlockEntityRenderersMixin
{
    @Inject(method = "bootstrap", at = @At("TAIL"))
    private static void bbs$registerModBlockEntities(WritableRegistry<BlockEntityRendererProvider<?, ?>> registry, CallbackInfo ci)
    {
        BlockEntityRenderers.register(registry, BBSMod.MODEL_BLOCK_ENTITY, ModelBlockEntityRenderer::new);
    }
}
