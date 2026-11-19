package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screen.ingame.HorseScreen;
import net.minecraft.entity.passive.AbstractHorseEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(HorseScreen.class)
public interface PovHorseScreenAccessor
{
    @Accessor("entity")
    AbstractHorseEntity bbs$getPovHorse();

    @Accessor("slotColumnCount")
    int bbs$getPovHorseColumns();
}
