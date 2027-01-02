package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.pov.gui.PovGuiPlayer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.Packet;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Native screen initialization can notify recipe/creative listeners; GUI playback cannot send these packets. */
@Mixin(ClientPacketListener.class)
public abstract class PovGuiNetworkMixin
{
    @Shadow @Final private Minecraft minecraft;

    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"), cancellable = true)
    private void bbs$blockGuiReplayPacket(Packet<?> packet, CallbackInfo info)
    {
        if (this.minecraft.isSameThread() && this.minecraft.player instanceof PovGuiPlayer player)
        {
            player.blockPacket();
            info.cancel();
        }
    }
}
