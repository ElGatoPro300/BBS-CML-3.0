package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.capture.ParticleOrigin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.world.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Marks the particles an entity makes when the server sends it a status, so a take can tell whose they are. */
@Mixin(ClientPacketListener.class)
public class EntityStatusOriginMixin
{
    /* After the packet moved to the thread of the client: before that it runs on the one of the network */
    @Inject(method = "handleEntityEvent", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
        target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/util/thread/BlockableEventLoop;)V"))
    private void bbs$enterStatus(ClientboundEntityEventPacket packet, CallbackInfo info)
    {
        Entity entity = Minecraft.getInstance().level == null ? null : packet.getEntity(Minecraft.getInstance().level);

        if (entity != null)
        {
            ParticleOrigin.enterStatus(entity, packet.getEventId());
        }
    }

    @Inject(method = "handleEntityEvent", at = @At("RETURN"))
    private void bbs$exitStatus(ClientboundEntityEventPacket packet, CallbackInfo info)
    {
        ParticleOrigin.exitStatus();
    }
}
