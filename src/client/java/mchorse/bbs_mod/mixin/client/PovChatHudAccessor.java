package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(ChatComponent.class)
public interface PovChatHudAccessor
{
    @Accessor("allMessages")
    List<GuiMessage> bbs$getPovMessages();

    @Accessor("chatScrollbarPos")
    int bbs$getPovChatScroll();
}
