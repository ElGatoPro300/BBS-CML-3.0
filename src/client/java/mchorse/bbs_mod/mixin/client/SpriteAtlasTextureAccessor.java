package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.util.Identifier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

/** The sprites of an atlas, which the outline looks through to find the one a recorded quad reads. */
@Mixin(SpriteAtlasTexture.class)
public interface SpriteAtlasTextureAccessor
{
    @Accessor("sprites")
    Map<Identifier, Sprite> bbs$sprites();
}
