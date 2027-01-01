package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.rendertype.RenderType;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The texture phase of the parameters of a layer (see {@link RenderLayerMultiPhaseAccessor}). */
@Mixin(RenderType.CompositeState.class)
public interface RenderLayerParametersAccessor
{
    @Accessor("textureState")
    RenderStateShard.EmptyTextureStateShard bbs$texture();
}
