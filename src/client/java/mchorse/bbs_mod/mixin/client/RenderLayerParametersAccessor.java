package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderPhase;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The texture phase of the parameters of a layer (see {@link RenderLayerMultiPhaseAccessor}). */
@Mixin(RenderLayer.MultiPhaseParameters.class)
public interface RenderLayerParametersAccessor
{
    @Accessor("texture")
    RenderPhase.TextureBase bbs$texture();
}
