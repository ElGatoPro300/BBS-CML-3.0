package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.rendering.holes.HoleSources;

import net.minecraft.client.ResourceLoadStateTracker;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ResourceLoadStateTracker.class)
public class HoleSourcesReloadMixin
{
    @Inject(method = "finishReload", at = @At("TAIL"))
    private void onReloaded(CallbackInfo info)
    {
        /* The programs are compiled again, maybe from other sources */
        HoleSources.retry();
    }
}
