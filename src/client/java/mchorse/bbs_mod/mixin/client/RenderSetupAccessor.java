package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.TextureTransform;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

/** Exposes the per-layer transforms vanilla applies when a render type draws. */
@Mixin(RenderSetup.class)
public interface RenderSetupAccessor
{
    @Accessor("layeringTransform")
    LayeringTransform bbs$getLayeringTransform();

    @Accessor("textureTransform")
    TextureTransform bbs$getTextureTransform();

    @Accessor("textures")
    Map<String, ?> bbs$getTextures();
}
