package mchorse.bbs_mod.mixin.client;

import net.minecraft.util.Identifier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Optional;

/** The identifier of the texture of a texture phase, which the class keeps protected (see {@link RenderLayerParametersAccessor}). */
@Mixin(targets = "net.minecraft.client.render.RenderPhase$TextureBase")
public interface RenderPhaseTextureInvoker
{
    @Invoker("getId")
    Optional<Identifier> bbs$id();
}
