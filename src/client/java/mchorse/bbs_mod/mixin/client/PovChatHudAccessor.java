package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(ChatComponent.class)
public interface PovChatHudAccessor
{
    @Accessor("messages")
    List<GuiMessage> bbs$getPovMessages();

    @Accessor("scrolledLines")
    int bbs$getPovChatScroll();
}
