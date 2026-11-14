package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screen.ChatInputSuggestor;
import net.minecraft.text.OrderedText;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

@Mixin(ChatInputSuggestor.class)
public interface PovChatSuggestorAccessor
{
    @Accessor("window")
    ChatInputSuggestor.SuggestionWindow bbs$getPovWindow();

    @Accessor("messages")
    List<OrderedText> bbs$getPovMessages();

    @Invoker("provideRenderText")
    OrderedText bbs$formatPovInput(String text, int start);
}
