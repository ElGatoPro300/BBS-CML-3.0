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
    CommandSuggestions.SuggestionsList bbs$getWindow();

    @Accessor("commandUsage")
    List<FormattedCharSequence> bbs$getMessages();

    @Invoker("formatChat")
    FormattedCharSequence bbs$provideRenderText(String original, int firstCharacterIndex);
}
