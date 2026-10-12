package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.audio.capture.GameAudioEngine;
import mchorse.bbs_mod.audio.capture.GameAudioSystem;

import net.minecraft.client.sound.Channel;
import net.minecraft.client.sound.SoundEngine;
import net.minecraft.client.sound.SoundExecutor;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundListener;
import net.minecraft.client.sound.SoundSystem;
import net.minecraft.util.math.Vec3d;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.joml.Vector3f;

import org.lwjgl.openal.AL10;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

@Mixin(SoundSystem.class)
public abstract class SoundSystemCaptureMixin implements GameAudioSystem
{
    @Shadow @Final private SoundEngine soundEngine;
    @Shadow @Final private SoundExecutor taskQueue;
    @Shadow @Final private Map<SoundInstance, Channel.SourceManager> sources;
    @Shadow private boolean started;
    @Shadow public abstract void reloadSounds();
    @Shadow public abstract void play(SoundInstance sound);
    @Unique private List<SoundInstance> bbs$previousSounds;
    @Unique private final List<CompletableFuture<?>> bbs$pendingSounds = new ArrayList<>();

    @Override
    public boolean bbs$isCapturing()
    {
        return ((GameAudioEngine) this.soundEngine).bbs$isCapturing();
    }

    @Override
    public void bbs$beginCapture()
    {
        GameAudioEngine engine = (GameAudioEngine) this.soundEngine;

        if (engine.bbs$isCapturing())
        {
            throw new IllegalStateException("Audio capture is already active");
        }

        this.bbs$previousSounds = new ArrayList<>(this.sources.keySet());
        this.bbs$reloadCaptureDevice(true);

        if (!this.started)
        {
            throw new IllegalStateException("Minecraft audio capture did not initialize");
        }

        this.bbs$previousSounds.forEach(this::play);
    }

    @WrapOperation(method = "play(Lnet/minecraft/client/sound/SoundInstance;)V", at = @At(value = "INVOKE", target = "Ljava/util/concurrent/CompletableFuture;thenAccept(Ljava/util/function/Consumer;)Ljava/util/concurrent/CompletableFuture;", remap = false))
    private CompletableFuture<Void> bbs$trackLoad(CompletableFuture<Object> future, Consumer<Object> consumer, Operation<CompletableFuture<Void>> original)
    {
        CompletableFuture<Void> applied = original.call(future, consumer);

        if (((GameAudioEngine) this.soundEngine).bbs$isCapturing())
        {
            this.bbs$pendingSounds.add(applied);
        }

        return applied;
    }

    @Override
    public void bbs$renderSamples(ByteBuffer buffer, int samples)
    {
        CompletableFuture.allOf(this.bbs$pendingSounds.toArray(new CompletableFuture<?>[0])).join();
        this.bbs$pendingSounds.clear();
        CompletableFuture.runAsync(() -> ((GameAudioEngine) this.soundEngine).bbs$renderSamples(buffer, samples), this.taskQueue).join();
    }

    @Override
    public void bbs$endCapture()
    {
        GameAudioEngine engine = (GameAudioEngine) this.soundEngine;

        if (!engine.bbs$isCapturing())
        {
            return;
        }

        this.bbs$pendingSounds.forEach(future -> future.handle((result, error) -> null).join());
        this.bbs$pendingSounds.clear();
        CompletableFuture.runAsync(() -> {}, this.taskQueue).join();

        if (!this.started)
        {
            this.soundEngine.close();
        }

        this.bbs$reloadCaptureDevice(false);

        if (this.bbs$previousSounds != null)
        {
            this.bbs$previousSounds.forEach(this::play);
            this.bbs$previousSounds = null;
        }
    }

    @Unique
    private void bbs$reloadCaptureDevice(boolean capture)
    {
        SoundListener listener = this.soundEngine.getListener();
        Vec3d position = listener.getPos();
        float[] orientation = {0F, 0F, -1F, 0F, 1F, 0F};

        if (this.started)
        {
            CompletableFuture.runAsync(() -> AL10.alGetListenerfv(AL10.AL_ORIENTATION, orientation), this.taskQueue).join();
        }

        ((GameAudioEngine) this.soundEngine).bbs$setCapture(capture);
        this.reloadSounds();

        if (this.started)
        {
            CompletableFuture.runAsync(() -> {
                SoundListener restored = this.soundEngine.getListener();

                restored.setPosition(position);
                restored.setOrientation(new Vector3f(orientation[0], orientation[1], orientation[2]),
                    new Vector3f(orientation[3], orientation[4], orientation[5]));
            }, this.taskQueue).join();
        }
    }

    @Inject(method = "shouldReloadSounds", at = @At("HEAD"), cancellable = true)
    private void bbs$keepCaptureDevice(CallbackInfoReturnable<Boolean> info)
    {
        if (((GameAudioEngine) this.soundEngine).bbs$isCapturing())
        {
            info.setReturnValue(false);
        }
    }
}
