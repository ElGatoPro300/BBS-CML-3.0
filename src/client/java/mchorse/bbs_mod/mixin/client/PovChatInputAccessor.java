package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screen.ChatInputSuggestor;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.widget.TextFieldWidget;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ChatScreen.class)
public interface PovChatInputAccessor
{
    @Accessor("chatField")
    TextFieldWidget bbs$getPovChatInput();

    @Accessor("chatInputSuggestor")
    ChatInputSuggestor bbs$getPovChatSuggestor();
}
