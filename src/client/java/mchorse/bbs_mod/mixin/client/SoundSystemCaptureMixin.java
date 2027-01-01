package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.audio.capture.GameAudioEngine;
import mchorse.bbs_mod.audio.capture.GameAudioSystem;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundEngineExecutor;
import net.minecraft.world.phys.Vec3;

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

import com.mojang.blaze3d.audio.Library;
import com.mojang.blaze3d.audio.Listener;

import org.lwjgl.openal.AL10;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

@Mixin(SoundEngine.class)
public abstract class SoundSystemCaptureMixin implements GameAudioSystem
{
    @Shadow @Final private Library library;
    @Shadow @Final private SoundEngineExecutor executor;
    @Shadow @Final private Map<SoundInstance, ChannelAccess.ChannelHandle> instanceToChannel;
    @Shadow private boolean loaded;
    @Shadow public abstract void reload();
    @Shadow public abstract void play(SoundInstance sound);
    @Unique private List<SoundInstance> bbs$previousSounds;
    @Unique private final List<CompletableFuture<?>> bbs$pendingSounds = new ArrayList<>();

    @Override
    public boolean bbs$isCapturing()
    {
        return ((GameAudioEngine) this.library).bbs$isCapturing();
    }

    @Override
    public void bbs$beginCapture()
    {
        GameAudioEngine engine = (GameAudioEngine) this.library;

        if (engine.bbs$isCapturing())
        {
            throw new IllegalStateException("Audio capture is already active");
        }

        this.bbs$previousSounds = new ArrayList<>(this.instanceToChannel.keySet());
        this.bbs$reloadCaptureDevice(true);

        if (!this.loaded)
        {
            throw new IllegalStateException("Minecraft audio capture did not initialize");
        }

        this.bbs$previousSounds.forEach(this::play);
    }

    @WrapOperation(method = "play(Lnet/minecraft/client/resources/sounds/SoundInstance;)V", at = @At(value = "INVOKE", target = "Ljava/util/concurrent/CompletableFuture;thenAccept(Ljava/util/function/Consumer;)Ljava/util/concurrent/CompletableFuture;", remap = false))
    private CompletableFuture<Void> bbs$trackLoad(CompletableFuture<Object> future, Consumer<Object> consumer, Operation<CompletableFuture<Void>> original)
    {
        CompletableFuture<Void> applied = original.call(future, consumer);

        if (((GameAudioEngine) this.library).bbs$isCapturing())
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
        CompletableFuture.runAsync(() -> ((GameAudioEngine) this.library).bbs$renderSamples(buffer, samples), this.executor).join();
    }

    @Override
    public void bbs$endCapture()
    {
        GameAudioEngine engine = (GameAudioEngine) this.library;

        if (!engine.bbs$isCapturing())
        {
            return;
        }

        this.bbs$pendingSounds.forEach(future -> future.handle((result, error) -> null).join());
        this.bbs$pendingSounds.clear();
        CompletableFuture.runAsync(() -> {}, this.executor).join();

        if (!this.loaded)
        {
            this.library.cleanup();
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
        Listener listener = this.library.getListener();
        Vec3 position = listener.getListenerPosition();
        float[] orientation = {0F, 0F, -1F, 0F, 1F, 0F};

        if (this.loaded)
        {
            CompletableFuture.runAsync(() -> AL10.alGetListenerfv(AL10.AL_ORIENTATION, orientation), this.executor).join();
        }

        ((GameAudioEngine) this.library).bbs$setCapture(capture);
        this.reload();

        if (this.loaded)
        {
            CompletableFuture.runAsync(() -> {
                Listener restored = this.library.getListener();

                restored.setListenerPosition(position);
                restored.setListenerOrientation(new Vector3f(orientation[0], orientation[1], orientation[2]),
                    new Vector3f(orientation[3], orientation[4], orientation[5]));
            }, this.executor).join();
        }
    }

    @Inject(method = "shouldChangeDevice", at = @At("HEAD"), cancellable = true)
    private void bbs$keepCaptureDevice(CallbackInfoReturnable<Boolean> info)
    {
        if (((GameAudioEngine) this.library).bbs$isCapturing())
        {
            info.setReturnValue(false);
        }
    }
}
