package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.renderer.rendertype.RenderType;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The phases of a layer made of phases, whose texture tells the mask by alpha of the glint that replaces it (see {@code GlintLayers#maskedLayerOf}). */
@Mixin(targets = "net.minecraft.client.renderer.rendertype.RenderType$CompositeRenderType")
public interface RenderLayerMultiPhaseAccessor
{
    @Accessor("state")
    RenderType.CompositeState bbs$phases();
}
