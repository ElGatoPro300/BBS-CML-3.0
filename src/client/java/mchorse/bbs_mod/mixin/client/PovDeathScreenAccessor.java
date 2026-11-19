package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.network.chat.Component;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(DeathScreen.class)
public interface PovDeathScreenAccessor
{
    @Accessor("message")
    Component bbs$getPovDeathMessage();

    @Accessor("scoreText")
    Component bbs$getPovScoreText();
}
