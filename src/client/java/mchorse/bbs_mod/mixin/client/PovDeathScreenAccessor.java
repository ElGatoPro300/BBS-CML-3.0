package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.network.chat.Component;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(DeathScreen.class)
public interface PovDeathScreenAccessor
{
    @Accessor("causeOfDeath")
    Component bbs$getPovDeathMessage();

    @Accessor("deathScore")
    Component bbs$getPovScoreText();
}
