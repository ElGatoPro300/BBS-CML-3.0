package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.capture.MobCaptureHooks;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The particles of the server, read by a take: they are the only word of what a fish does at a bobber. */
@Mixin(ClientPacketListener.class)
public class FishingParticlePacketMixin
{
    /* After the packet moved to the thread of the client: before that it runs on the one of the network */
    @Inject(method = "handleParticleEvent", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
        target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/util/thread/BlockableEventLoop;)V"))
    private void bbs$readParticles(ClientboundLevelParticlesPacket packet, CallbackInfo info)
    {
        MobCaptureHooks.onParticlePacket(packet);
    }

    @Inject(method = "handleParticleEvent", at = @At("RETURN"))
    private void bbs$particlesDone(ClientboundLevelParticlesPacket packet, CallbackInfo info)
    {
        MobCaptureHooks.onParticlePacketDone();
    }
}
