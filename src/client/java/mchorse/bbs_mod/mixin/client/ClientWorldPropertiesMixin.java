package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.bridge.IClientClockInstance;

import net.minecraft.client.ClientClockManager;
import net.minecraft.core.Holder;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.clock.WorldClocks;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Tags the overworld clock instance so {@link ClientClockInstanceMixin} can override its time of day. */
@Mixin(ClientClockManager.class)
public class ClientWorldPropertiesMixin
{
    @Inject(method = "getInstance(Lnet/minecraft/core/Holder;)Lnet/minecraft/client/ClientClockManager$ClientClockInstance;", at = @At("RETURN"))
    public void onGetInstance(Holder<WorldClock> clock, CallbackInfoReturnable<ClientClockManager.ClientClockInstance> info)
    {
        if (info.getReturnValue() instanceof IClientClockInstance instance && clock.is(WorldClocks.OVERWORLD))
        {
            instance.bbs$setOverworld(true);
        }
    }
}
