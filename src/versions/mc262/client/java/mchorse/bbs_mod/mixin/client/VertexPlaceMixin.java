package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.rendering.holes.PlacedFormats;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.opengl.VertexArrayCache;
import com.mojang.blaze3d.vertex.VertexFormat;

/** Gives the attribute of the place of the holes what the vertices with room for it have there. */
@Mixin(targets = {"com.mojang.blaze3d.opengl.VertexArrayCache$Separate", "com.mojang.blaze3d.opengl.VertexArrayCache$Emulated"})
public class VertexPlaceMixin
{
    @Inject(method = "bindVertexArray", at = @At("RETURN"))
    private void bbs$connectPlace(VertexFormat[] formats, GpuBufferSlice[] buffers, VertexArrayCache.VertexArray last, CallbackInfoReturnable<VertexArrayCache.VertexArray> info)
    {
        for (int i = 0; i < formats.length; i++)
        {
            if (formats[i] != null && buffers[i] != null && PlacedFormats.isPlaced(formats[i]))
            {
                PlacedFormats.connect(formats[i], ((GlGpuBufferAccessor) buffers[i].buffer()).bbs$getId(), buffers[i].offset());
            }
        }
    }
}
