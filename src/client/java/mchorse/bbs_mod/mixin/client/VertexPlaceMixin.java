package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.rendering.holes.PlacedFormats;

import net.minecraft.client.gl.GlGpuBuffer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.VertexFormat;

/** Gives the attribute of the place of the holes what the vertices with room for it have there. */
@Mixin(targets = {"net.minecraft.client.gl.VertexBufferManager$ARBVertexBufferManager", "net.minecraft.client.gl.VertexBufferManager$DefaultVertexBufferManager"})
public class VertexPlaceMixin
{
    @Inject(method = "setupBuffer(Lcom/mojang/blaze3d/vertex/VertexFormat;Lnet/minecraft/client/gl/GlGpuBuffer;)V", at = @At("RETURN"))
    private void bbs$connectPlace(VertexFormat format, GlGpuBuffer buffer, CallbackInfo info)
    {
        if (buffer != null && PlacedFormats.isPlaced(format))
        {
            PlacedFormats.connect(format, ((GlGpuBufferAccessor) buffer).bbs$getId());
        }
    }
}
