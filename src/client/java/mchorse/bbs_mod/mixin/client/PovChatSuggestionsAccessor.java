package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screen.ChatInputSuggestor;
import net.minecraft.client.util.math.Rect2i;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.mojang.brigadier.suggestion.Suggestion;

import java.util.List;

@Mixin(ChatInputSuggestor.SuggestionWindow.class)
public interface PovChatSuggestionsAccessor
{
    @Accessor("suggestions")
    List<Suggestion> bbs$getPovSuggestions();

    @Accessor("area")
    Rect2i bbs$getPovArea();

    @Accessor("selection")
    int bbs$getPovSelection();

    @Accessor("inWindowIndex")
    int bbs$getPovOffset();
}
