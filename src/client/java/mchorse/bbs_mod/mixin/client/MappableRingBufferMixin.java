package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.renderer.MappableRingBuffer;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.GpuFence;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;

/**
 * The GUI renderer rotates this ring after every submit, and BBS submits the GUI around each
 * 3D preview. With three buffers, the fourth submit in a frame waited for the first one, which
 * sits behind the whole world frame on the GPU. Growing the ring when the next buffer is still
 * in use keeps those submits from serializing the CPU with the GPU.
 */
@Mixin(MappableRingBuffer.class)
public class MappableRingBufferMixin
{
    @Unique
    private static final int BBS_MAX_BUFFERS = 32;

    @Shadow @Final private GpuBuffer[] buffers;

    @Unique private final List<GpuBuffer> bbs$buffers = new ArrayList<>();
    @Unique private final List<GpuFence> bbs$fences = new ArrayList<>();
    @Unique private Supplier<String> bbs$label;
    @Unique private int bbs$usage;
    @Unique private int bbs$size;
    @Unique private int bbs$current;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void bbs$init(Supplier<String> label, int usage, int size, CallbackInfo info)
    {
        this.bbs$label = label;
        this.bbs$usage = usage;
        this.bbs$size = size;

        Collections.addAll(this.bbs$buffers, this.buffers);

        for (int i = 0; i < this.buffers.length; i++)
        {
            this.bbs$fences.add(null);
        }
    }

    @Inject(method = "currentBuffer", at = @At("HEAD"), cancellable = true)
    private void bbs$currentBuffer(CallbackInfoReturnable<GpuBuffer> info)
    {
        GpuFence fence = this.bbs$fences.get(this.bbs$current);

        if (fence != null)
        {
            if (!fence.awaitCompletion(0L) && this.bbs$buffers.size() < BBS_MAX_BUFFERS)
            {
                /* The pending buffer shifts forward and stays the oldest entry of the ring. */
                int index = this.bbs$buffers.size();

                this.bbs$buffers.add(this.bbs$current, RenderSystem.getDevice().createBuffer(() -> this.bbs$label.get() + " #" + index, this.bbs$usage, this.bbs$size));
                this.bbs$fences.add(this.bbs$current, null);
            }
            else
            {
                fence.awaitCompletion(Long.MAX_VALUE);
                fence.close();
                this.bbs$fences.set(this.bbs$current, null);
            }
        }

        info.setReturnValue(this.bbs$buffers.get(this.bbs$current));
    }

    @Inject(method = "rotate", at = @At("HEAD"), cancellable = true)
    private void bbs$rotate(CallbackInfo info)
    {
        GpuFence fence = this.bbs$fences.get(this.bbs$current);

        if (fence != null)
        {
            fence.close();
        }

        this.bbs$fences.set(this.bbs$current, RenderSystem.getDevice().createCommandEncoder().createFence());
        this.bbs$current = (this.bbs$current + 1) % this.bbs$buffers.size();
        info.cancel();
    }

    @Inject(method = "close", at = @At("HEAD"), cancellable = true)
    private void bbs$close(CallbackInfo info)
    {
        for (GpuBuffer buffer : this.bbs$buffers)
        {
            buffer.close();
        }

        for (GpuFence fence : this.bbs$fences)
        {
            if (fence != null)
            {
                fence.close();
            }
        }

        this.bbs$buffers.clear();
        this.bbs$fences.clear();
        info.cancel();
    }
}
