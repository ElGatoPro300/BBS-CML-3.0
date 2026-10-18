package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.audio.capture.GameAudioCapture;
import mchorse.bbs_mod.audio.capture.GameAudioEngine;

import net.minecraft.client.sound.SoundEngine;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.lwjgl.openal.ALC;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.SOFTHRTF;
import org.lwjgl.openal.SOFTLoopback;
import org.lwjgl.system.MemoryStack;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;

@Mixin(SoundEngine.class)
public abstract class SoundEngineCaptureMixin implements GameAudioEngine
{
    @Shadow private long devicePointer;
    @Unique private boolean bbs$capture;
    @Unique private boolean bbs$directionalAudio;

    @Override
    public void bbs$setCapture(boolean capture)
    {
        this.bbs$capture = capture;
    }

    @Override
    public boolean bbs$isCapturing()
    {
        return this.bbs$capture;
    }

    @WrapOperation(method = "init", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/sound/SoundEngine;openDeviceOrFallback(Ljava/lang/String;)J"))
    private long bbs$openDevice(String name, Operation<Long> original)
    {
        if (!this.bbs$capture)
        {
            return original.call(name);
        }

        if (!ALC.getCapabilities().ALC_SOFT_loopback)
        {
            throw new IllegalStateException("OpenAL loopback is unavailable");
        }

        long device = SOFTLoopback.alcLoopbackOpenDeviceSOFT((ByteBuffer) null);

        if (device == 0L)
        {
            throw new IllegalStateException("Cannot open OpenAL loopback device");
        }

        return device;
    }

    @Inject(method = "setDirectionalAudio", at = @At("HEAD"), cancellable = true)
    private void bbs$keepLoopbackFormat(boolean enabled, CallbackInfo info)
    {
        if (this.bbs$capture)
        {
            this.bbs$directionalAudio = enabled;
            info.cancel();
        }
    }

    @WrapOperation(method = "init", at = @At(value = "INVOKE", target = "Lorg/lwjgl/openal/ALC10;alcCreateContext(JLjava/nio/IntBuffer;)J", remap = false))
    private long bbs$createContext(long device, IntBuffer attributes, Operation<Long> original)
    {
        if (!this.bbs$capture)
        {
            return original.call(device, attributes);
        }

        try (MemoryStack stack = MemoryStack.stackPush())
        {
            IntBuffer captureAttributes = stack.mallocInt(9)
                .put(ALC10.ALC_FREQUENCY).put(GameAudioCapture.SAMPLE_RATE)
                .put(SOFTLoopback.ALC_FORMAT_CHANNELS_SOFT).put(SOFTLoopback.ALC_STEREO_SOFT)
                .put(SOFTLoopback.ALC_FORMAT_TYPE_SOFT).put(SOFTLoopback.ALC_SHORT_SOFT);

            if (ALC10.alcIsExtensionPresent(device, "ALC_SOFT_HRTF"))
            {
                captureAttributes.put(SOFTHRTF.ALC_HRTF_SOFT).put(this.bbs$directionalAudio ? 1 : 0);
            }

            captureAttributes.put(0).flip();

            return original.call(device, captureAttributes);
        }
    }

    @Override
    public void bbs$renderSamples(ByteBuffer buffer, int samples)
    {
        SOFTLoopback.alcRenderSamplesSOFT(this.devicePointer, buffer, samples);

        if (ALC10.alcGetError(this.devicePointer) != ALC10.ALC_NO_ERROR)
        {
            throw new IllegalStateException("OpenAL loopback rendering failed");
        }
    }
}
