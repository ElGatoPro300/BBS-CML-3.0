package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.Hud;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Hud.class)
public interface PovHudEffectAccessor
{
    @Accessor("scopeScale")
    float bbs$getPovSpyglassScale();
}
