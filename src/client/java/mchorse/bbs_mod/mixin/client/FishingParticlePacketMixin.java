package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.capture.MobCaptureHooks;

import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.ParticleS2CPacket;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The particles of the server, read by a take: they are the only word of what a fish does at a bobber. */
@Mixin(ClientPlayNetworkHandler.class)
public class FishingParticlePacketMixin
{
    /* After the packet moved to the thread of the client: before that it runs on the one of the network */
    @Inject(method = "onParticle", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
        target = "Lnet/minecraft/network/NetworkThreadUtils;forceMainThread(Lnet/minecraft/network/packet/Packet;Lnet/minecraft/network/listener/PacketListener;Lnet/minecraft/util/thread/ThreadExecutor;)V"))
    private void bbs$readParticles(ParticleS2CPacket packet, CallbackInfo info)
    {
        MobCaptureHooks.onParticlePacket(packet);
    }

    @Inject(method = "onParticle", at = @At("RETURN"))
    private void bbs$particlesDone(ParticleS2CPacket packet, CallbackInfo info)
    {
        MobCaptureHooks.onParticlePacketDone();
    }
}
