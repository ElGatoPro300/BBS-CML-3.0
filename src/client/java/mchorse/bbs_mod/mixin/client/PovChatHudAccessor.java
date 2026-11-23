package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.client.gui.hud.ChatHudLine;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(ChatHud.class)
public interface PovChatHudAccessor
{
    @Accessor("messages")
    List<ChatHudLine> bbs$getPovMessages();

    @Accessor("scrolledLines")
    int bbs$getPovChatScroll();
}
