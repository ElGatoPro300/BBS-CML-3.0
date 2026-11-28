package mchorse.bbs_mod.mixin.client;

import net.minecraft.util.Identifier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.client.render.RenderSetup$TextureSpec")
public interface RenderSetupTextureAccessor
{
    @Accessor("location")
    Identifier bbs$getLocation();
}
