package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.film.replays.pov.actions.PovChatSuggestions;
import mchorse.bbs_mod.film.replays.pov.actions.PovText;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextarea;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.stream.Collectors;

/** Plain editing preserves untouched imported tooltip and usage components. */
public final class UIPovChatSuggestionsKeyframeFactory extends UIKeyframeFactory<PovChatSuggestions>
{
    public final UITextarea<?> rows;

    public UIPovChatSuggestionsKeyframeFactory(Keyframe<PovChatSuggestions> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);
        PovChatSuggestions initial = keyframe.getValue();
        this.rows = new UITextarea<>(this::setRows);
        this.rows.setText(initial.entries().stream().map(PovChatSuggestions.Entry::text).collect(Collectors.joining("\n")));
        this.rows.h(140).tooltip(UIKeys.POV.get("chat_assistance"));
        this.scroll.add(UI.label(UIKeys.POV.get("chat_assistance")), this.rows);
        this.index(UIKeys.POV.get("cursor"), initial.start(), value -> this.setIndexes(value, this.keyframe.getValue().selected(), this.keyframe.getValue().offset(), this.keyframe.getValue().hovered()));
        this.index(UIKeys.POV.get("chat_selected_suggestion"), initial.selected(), value -> this.setIndexes(this.keyframe.getValue().start(), value, this.keyframe.getValue().offset(), this.keyframe.getValue().hovered()));
        this.index(UIKeys.POV.get("chat_scroll"), initial.offset(), value -> this.setIndexes(this.keyframe.getValue().start(), this.keyframe.getValue().selected(), value, this.keyframe.getValue().hovered()));
        this.index(UIKeys.POV.get("chat_hovered_suggestion"), initial.hovered(), value -> this.setIndexes(this.keyframe.getValue().start(), this.keyframe.getValue().selected(), this.keyframe.getValue().offset(), value));
        UITextarea<?> suffix = new UITextarea<>(value ->
        {
            PovChatSuggestions sample = this.keyframe.getValue();
            this.setValue(new PovChatSuggestions(sample.entries(), sample.start(), sample.selected(), sample.offset(), sample.hovered(), value, sample.messages()));
        });
        suffix.setText(initial.suffix());
        suffix.h(50).tooltip(UIKeys.POV.get("chat_ghost_text"));
        UITextarea<?> messages = new UITextarea<>(this::setMessages);
        messages.setText(initial.messages().stream().map(PovText::plain).collect(Collectors.joining("\n")));
        messages.h(90).tooltip(UIKeys.ACTIONS_CHAT_MESSAGE);
        this.scroll.add(UI.label(UIKeys.POV.get("chat_ghost_text")), suffix, UI.label(UIKeys.ACTIONS_CHAT_MESSAGE), messages);
    }

    private void index(IKey label, int initial, IntConsumer callback)
    {
        UITrackpad pad = new UITrackpad(value -> callback.accept(value.intValue()));
        pad.integer().limit(-1D, Integer.MAX_VALUE).setValue(initial);
        this.scroll.add(UI.label(label), pad);
    }

    private void setIndexes(int start, int selected, int offset, int hovered)
    {
        PovChatSuggestions sample = this.keyframe.getValue();
        this.setValue(new PovChatSuggestions(sample.entries(), start, selected, offset, hovered, sample.suffix(), sample.messages()));
    }

    private void setRows(String text)
    {
        PovChatSuggestions sample = this.keyframe.getValue();
        List<PovChatSuggestions.Entry> entries = new ArrayList<>();
        String[] values = text.isEmpty() ? new String[0] : text.split("\n", -1);
        for (int i = 0; i < values.length; i++)
        {
            entries.add(i < sample.entries().size() && sample.entries().get(i).text().equals(values[i]) ? sample.entries().get(i)
                : new PovChatSuggestions.Entry(values[i], PovText.empty()));
        }
        this.setValue(new PovChatSuggestions(entries, sample.start(), sample.selected(), sample.offset(), sample.hovered(), sample.suffix(), sample.messages()));
    }

    private void setMessages(String text)
    {
        PovChatSuggestions sample = this.keyframe.getValue();
        List<PovText> messages = new ArrayList<>();
        String[] values = text.isEmpty() ? new String[0] : text.split("\n", -1);
        for (int i = 0; i < values.length; i++)
        {
            messages.add(i < sample.messages().size() && sample.messages().get(i).plain().equals(values[i]) ? sample.messages().get(i) : new PovText("", values[i]));
        }
        this.setValue(new PovChatSuggestions(sample.entries(), sample.start(), sample.selected(), sample.offset(), sample.hovered(), sample.suffix(), messages));
    }
}
