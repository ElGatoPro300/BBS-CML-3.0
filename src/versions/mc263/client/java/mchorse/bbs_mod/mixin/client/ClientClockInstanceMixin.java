package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.bridge.IClientClockInstance;
import mchorse.bbs_mod.client.BBSRendering;

import net.minecraft.client.ClientClockManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Overrides the overworld time of day while a camera work curve drives it. */
@Mixin(ClientClockManager.ClientClockInstance.class)
public class ClientClockInstanceMixin implements IClientClockInstance
{
    @Unique
    private boolean bbs$overworld;

    @Override
    public void bbs$setOverworld(boolean overworld)
    {
        this.bbs$overworld = overworld;
    }

    @Override
    public boolean bbs$isOverworld()
    {
        return this.bbs$overworld;
    }

    @Inject(method = "totalTicks", at = @At("HEAD"), cancellable = true)
    public void onTotalTicks(CallbackInfoReturnable<Long> info)
    {
        if (!this.bbs$overworld)
        {
            return;
        }

        Long timeOfDay = BBSRendering.getTimeOfDay();

        if (timeOfDay != null)
        {
            info.setReturnValue(timeOfDay);
        }
    }

    @Inject(method = "partialTick", at = @At("HEAD"), cancellable = true)
    public void onPartialTick(CallbackInfoReturnable<Float> info)
    {
        if (this.bbs$overworld && BBSRendering.getTimeOfDay() != null)
        {
            info.setReturnValue(0F);
        }
    }
}
