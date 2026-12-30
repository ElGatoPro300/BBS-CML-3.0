package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.font.FontSet;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.mojang.blaze3d.font.GlyphProvider;

import java.util.List;

@Mixin(FontSet.class)
public interface FontStorageAccessor
{
    @Accessor("activeProviders")
    List<GlyphProvider> bbs$getAvailableFonts();
}
