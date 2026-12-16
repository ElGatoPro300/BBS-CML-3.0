package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.film.replays.pov.PovRecording;
import mchorse.bbs_mod.film.replays.pov.actions.PovChatClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovChatSuggestions;
import mchorse.bbs_mod.film.replays.pov.actions.PovText;
import mchorse.bbs_mod.mixin.client.MouseAccessor;
import mchorse.bbs_mod.mixin.client.PovChatInputAccessor;
import mchorse.bbs_mod.mixin.client.PovChatSuggestionsAccessor;
import mchorse.bbs_mod.mixin.client.PovChatSuggestorAccessor;
import mchorse.bbs_mod.mixin.client.PovTextFieldAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.ComponentUtils;

import com.mojang.brigadier.suggestion.Suggestion;

import java.util.ArrayList;
import java.util.List;

/** Reads the existing native parser/window. It never refreshes completions or executes input. */
public final class PovChatAssistanceCapture
{
    public static void capture(PovChatClip clip, int tick, ChatScreen screen)
    {
        if (screen == null)
        {
            PovRecording.write(clip.formattedInput, tick, PovText.empty());
            PovRecording.write(clip.suggestions, tick, PovChatSuggestions.empty());
            return;
        }
        PovChatInputAccessor chat = (PovChatInputAccessor) screen;
        EditBox field = chat.bbs$getChatField();
        PovChatSuggestorAccessor suggestor = (PovChatSuggestorAccessor) chat.bbs$getChatInputSuggestor();
        PovRecording.write(clip.formattedInput, tick, PovClientText.capture(suggestor.bbs$provideRenderText(field.getValue(), 0)));
        List<PovText> messages = suggestor.bbs$getMessages().stream().limit(10).map(PovClientText::capture).toList();
        List<PovChatSuggestions.Entry> entries = new ArrayList<>();
        int start = 0;
        int selected = 0;
        int offset = 0;
        int hovered = -1;
        if (suggestor.bbs$getWindow() != null)
        {
            PovChatSuggestionsAccessor window = (PovChatSuggestionsAccessor) suggestor.bbs$getWindow();
            List<Suggestion> suggestions = window.bbs$getSuggestions();
            offset = Math.max(0, window.bbs$getInWindowIndex());
            /* Keep the visible neighborhood, including scroll indicators, for exceptionally large server lists. */
            int first = suggestions.size() <= 256 ? 0 : Math.max(0, offset - 1);
            int last = Math.min(suggestions.size(), first + 256);
            for (Suggestion suggestion : suggestions.subList(first, last))
            {
                entries.add(new PovChatSuggestions.Entry(suggestion.getText(), suggestion.getTooltip() == null
                    ? PovText.empty() : PovClientText.capture(ComponentUtils.fromMessage(suggestion.getTooltip()))));
            }
            if (!suggestions.isEmpty()) start = suggestions.getFirst().getRange().getStart();
            selected = window.bbs$getSelection() - first;
            Rect2i area = window.bbs$getArea();
            Minecraft client = Minecraft.getInstance();
            int x = (int) (((MouseAccessor) client.mouseHandler).bbs$getX() * screen.width / client.getWindow().getWidth());
            int y = (int) (((MouseAccessor) client.mouseHandler).bbs$getY() * screen.height / client.getWindow().getHeight());
            if (area.contains(x, y)) hovered = offset - first + (y - area.getY()) / 12;
            offset -= first;
        }
        String suffix = ((PovTextFieldAccessor) field).bbs$getPovSuggestion();
        PovRecording.write(clip.suggestions, tick, new PovChatSuggestions(entries, start, selected, offset, hovered,
            suffix == null ? "" : suffix, messages));
    }

    private PovChatAssistanceCapture()
    {}
}
