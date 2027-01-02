package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.rendering.holes.PlacedFormats;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.opengl.GlBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;

/** Gives the attribute of the place of the holes what the vertices with room for it have there. */
@Mixin(targets = {"com.mojang.blaze3d.opengl.VertexArrayCache$Separate", "com.mojang.blaze3d.opengl.VertexArrayCache$Emulated"})
public class VertexPlaceMixin
{
    @Inject(method = "bindVertexArray(Lcom/mojang/blaze3d/vertex/VertexFormat;Lcom/mojang/blaze3d/opengl/GlBuffer;)V", at = @At("RETURN"))
    private void bbs$connectPlace(VertexFormat format, GlBuffer buffer, CallbackInfo info)
    {
        if (buffer != null && PlacedFormats.isPlaced(format))
        {
            PlacedFormats.connect(format, ((GlGpuBufferAccessor) buffer).bbs$getId());
        }
    }
}
