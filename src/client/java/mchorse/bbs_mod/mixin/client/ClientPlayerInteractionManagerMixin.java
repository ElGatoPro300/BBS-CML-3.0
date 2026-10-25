package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.ItemUseRenderState;

import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.player.PlayerEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayerInteractionManager.class)
public class ClientPlayerInteractionManagerMixin
{
    @Inject(method = "stopUsingItem", at = @At("HEAD"), cancellable = true)
    private void bbs$keepFirstPersonReplayItemUse(PlayerEntity player, CallbackInfo info)
    {
        if (ItemUseRenderState.isDrivingLocalPlayerUse())
        {
            info.cancel();
        }
    }
}
