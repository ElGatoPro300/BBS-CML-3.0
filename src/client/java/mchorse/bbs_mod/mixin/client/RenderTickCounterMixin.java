package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.utils.VideoRecorder;

import net.minecraft.client.Timer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Timer.class)
public class RenderTickCounterMixin
{
    @Shadow
    public float partialTick;

    @Shadow
    public float tickDelta;

    @Shadow
    private long lastMs;

    private int heldFrames;

    @Inject(method = "advanceTime", at = @At("HEAD"), cancellable = true)
    public void onBeginRenderTick(long timeMillis, CallbackInfoReturnable<Integer> info)
    {
        VideoRecorder videoRecorder = BBSModClient.getVideoRecorder();

        if (videoRecorder.isRecording())
        {
            if (videoRecorder.getCounter() == 0)
            {
                this.partialTick = 0;
                this.tickDelta = 0F;
                this.lastMs = timeMillis;
                BBSRendering.canRender = true;
                info.setReturnValue(0);
                return;
            }

            if (this.heldFrames == 0)
            {
                this.tickDelta = 20F / (float) BBSRendering.getVideoFrameRate();
                this.lastMs = timeMillis;
                this.partialTick += this.tickDelta;

                int i = (int) this.partialTick;

                this.partialTick -= (float) i;

                videoRecorder.serverTicks += i;
                BBSRendering.canRender = true;

                info.setReturnValue(i);
            }
            else
            {
                BBSRendering.canRender = false;

                info.setReturnValue(0);
            }

            this.heldFrames += 1;

            if (this.heldFrames >= BBSSettings.videoSettings.heldFrames.get())
            {
                this.heldFrames = 0;
            }
        }
        else
        {
            this.heldFrames = 0;
        }
    }
}
