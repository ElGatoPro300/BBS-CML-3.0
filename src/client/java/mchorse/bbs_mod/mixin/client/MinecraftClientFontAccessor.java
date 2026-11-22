package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.FontManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MinecraftClient.class)
public interface MinecraftClientFontAccessor
{
    @Accessor("fontManager")
    FontManager bbs$getFontManager();
}
