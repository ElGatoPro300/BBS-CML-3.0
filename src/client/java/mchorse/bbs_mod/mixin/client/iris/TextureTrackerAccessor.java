package mchorse.bbs_mod.mixin.client.iris;

import net.minecraft.client.renderer.texture.AbstractTexture;

import net.irisshaders.iris.pbr.TextureTracker;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.mojang.renderpearl.api.textures.GpuTexture;

import java.util.Map;

@Mixin(TextureTracker.class)
public interface TextureTrackerAccessor
{
    @Accessor(value = "textures", remap = false)
    Map<GpuTexture, AbstractTexture> bbs$getTextures();
}
