package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.SpriteContents;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The image of a sprite with all its frames (the strip of an animated one), which the outline reads to get the silhouette of every frame. */
@Mixin(SpriteContents.class)
public interface SpriteContentsAccessor
{
    @Accessor("image")
    NativeImage bbs$image();
}
