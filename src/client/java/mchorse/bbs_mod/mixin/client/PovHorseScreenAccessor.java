package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screen.ingame.MountScreen;
import net.minecraft.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MountScreen.class)
public interface PovHorseScreenAccessor
{
    @Accessor("mount")
    LivingEntity bbs$getPovMount();

    @Accessor("slotColumnCount")
    int bbs$getPovHorseColumns();
}
