package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.ItemUseRenderState;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiPlayerGameMode.class)
public class ClientPlayerInteractionManagerMixin
{
    @Inject(method = "releaseUsingItem", at = @At("HEAD"), cancellable = true)
    private void bbs$keepFirstPersonReplayItemUse(Player player, CallbackInfo info)
    {
        if (ItemUseRenderState.isDrivingLocalPlayerUse())
        {
            info.cancel();
        }
    }
}
