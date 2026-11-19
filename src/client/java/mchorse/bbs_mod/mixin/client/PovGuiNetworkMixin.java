package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.pov.gui.PovGuiPlayer;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.Packet;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Native screen initialization can notify recipe/creative listeners; GUI playback cannot send these packets. */
@Mixin(ClientPlayNetworkHandler.class)
public abstract class PovGuiNetworkMixin
{
    @Shadow @Final private MinecraftClient client;

    @Inject(method = "sendPacket", at = @At("HEAD"), cancellable = true)
    private void bbs$blockGuiReplayPacket(Packet<?> packet, CallbackInfo info)
    {
        if (this.client.isOnThread() && this.client.player instanceof PovGuiPlayer player)
        {
            player.blockPacket();
            info.cancel();
        }
    }
}
