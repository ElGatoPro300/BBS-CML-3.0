package mchorse.bbs_mod.mixin.client;

import net.minecraft.resources.Identifier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.client.renderer.rendertype.RenderSetup$TextureBinding")
public interface RenderSetupTextureAccessor
{
    @Accessor("location")
    Identifier bbs$getLocation();
}
