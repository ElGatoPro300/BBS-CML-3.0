package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.hud.InGameHud;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(InGameHud.class)
public interface PovHudEffectAccessor
{
    @Accessor("spyglassScale")
    float bbs$getPovSpyglassScale();
}
