package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.graphics.LightDirections;

import net.minecraft.client.render.DiffuseLighting;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import org.joml.Vector3f;

import com.mojang.blaze3d.buffers.GpuBuffer;

/** Remembers where the lights of the game point: they only exist in a buffer of the graphics card. */
@Mixin(DiffuseLighting.class)
public class DiffuseLightingMixin
{
    @Shadow @Final private GpuBuffer buffer;
    @Shadow @Final private long roundedUboSize;

    @Inject(method = "updateBuffer", at = @At("RETURN"))
    private void bbs$recordLights(DiffuseLighting.Type type, Vector3f first, Vector3f second, CallbackInfo info)
    {
        /* The same slice the game binds: its length is the one of the lights, not the padded one, or it is never found */
        LightDirections.recordPersistent(this.buffer.slice(type.ordinal() * this.roundedUboSize, DiffuseLighting.UBO_SIZE), first, second);
    }
}
