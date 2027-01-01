package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.util.FormattedCharSequence;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

@Mixin(CommandSuggestions.class)
public interface PovChatSuggestorAccessor
{
    @Accessor("suggestions")
    CommandSuggestions.SuggestionsList bbs$getPovWindow();

    @Accessor("commandUsage")
    List<FormattedCharSequence> bbs$getPovMessages();

    @Invoker("formatChat")
    FormattedCharSequence bbs$formatPovInput(String text, int start);
}
