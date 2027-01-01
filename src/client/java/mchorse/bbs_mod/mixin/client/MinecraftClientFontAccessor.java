package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.font.FontManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Minecraft.class)
public interface MinecraftClientFontAccessor
{
    @Accessor("fontManager")
    FontManager bbs$getFontManager();
}
