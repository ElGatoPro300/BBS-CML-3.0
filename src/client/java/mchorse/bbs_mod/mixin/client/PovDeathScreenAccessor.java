package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screen.DeathScreen;
import net.minecraft.text.Text;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(DeathScreen.class)
public interface PovDeathScreenAccessor
{
    @Accessor("message")
    Text bbs$getPovDeathMessage();

    @Accessor("scoreText")
    Text bbs$getPovScoreText();
}
