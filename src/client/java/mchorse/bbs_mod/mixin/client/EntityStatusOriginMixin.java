package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.capture.ParticleOrigin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.entity.Entity;
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Marks the particles an entity makes when the server sends it a status, so a take can tell whose they are. */
@Mixin(ClientPlayNetworkHandler.class)
public class EntityStatusOriginMixin
{
    /* After the packet moved to the thread of the client: before that it runs on the one of the network */
    @Inject(method = "onEntityStatus", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
        target = "Lnet/minecraft/network/NetworkThreadUtils;forceMainThread(Lnet/minecraft/network/packet/Packet;Lnet/minecraft/network/listener/PacketListener;Lnet/minecraft/network/PacketApplyBatcher;)V"))
    private void bbs$enterStatus(EntityStatusS2CPacket packet, CallbackInfo info)
    {
        Entity entity = MinecraftClient.getInstance().world == null ? null : packet.getEntity(MinecraftClient.getInstance().world);

        if (entity != null)
        {
            ParticleOrigin.enterStatus(entity, packet.getStatus());
        }
    }

    @Inject(method = "onEntityStatus", at = @At("RETURN"))
    private void bbs$exitStatus(EntityStatusS2CPacket packet, CallbackInfo info)
    {
        ParticleOrigin.exitStatus();
    }
}
