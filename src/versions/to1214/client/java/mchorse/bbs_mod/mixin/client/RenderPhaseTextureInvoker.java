package mchorse.bbs_mod.mixin.client;

import net.minecraft.resources.Identifier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Optional;

/** The identifier of the texture of a texture phase, which the class keeps protected (see {@link RenderLayerParametersAccessor}). */
@Mixin(targets = "net.minecraft.client.renderer.RenderStateShard$EmptyTextureStateShard")
public interface RenderPhaseTextureInvoker
{
    @Invoker("cutoutTexture")
    Optional<Identifier> bbs$id();
}
