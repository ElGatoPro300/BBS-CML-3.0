package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.renderer.Rect2i;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.mojang.brigadier.suggestion.Suggestion;

import java.util.List;

@Mixin(CommandSuggestions.SuggestionsList.class)
public interface PovChatSuggestionsAccessor
{
    @Accessor("suggestionList")
    List<Suggestion> bbs$getPovSuggestions();

    @Accessor("rect")
    Rect2i bbs$getPovArea();

    @Accessor("current")
    int bbs$getPovSelection();

    @Accessor("offset")
    int bbs$getPovOffset();
}
