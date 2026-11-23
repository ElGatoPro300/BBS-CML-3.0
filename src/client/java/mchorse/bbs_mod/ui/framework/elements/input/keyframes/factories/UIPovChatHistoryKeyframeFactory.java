package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.film.replays.pov.actions.PovChatHistory;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextarea;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/** Edit message text normally while untouched imported lines retain rich formatting and creation times. */
public final class UIPovChatHistoryKeyframeFactory extends UIKeyframeFactory<PovChatHistory>
{
    public UIPovChatHistoryKeyframeFactory(Keyframe<PovChatHistory> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);
        UITextarea<?> text = new UITextarea<>(value ->
        {
            List<PovChatHistory.Line> original = keyframe.getValue().lines();
            List<PovChatHistory.Line> lines = new ArrayList<>();
            String[] values = value.isEmpty() ? new String[0] : value.split("\n", -1);
            for (int i = 0; i < values.length; i++)
            {
                lines.add(i < original.size() && original.get(i).text().equals(values[i]) ? original.get(i)
                    : new PovChatHistory.Line("", values[i], keyframe.getTick()));
            }
            this.setValue(new PovChatHistory(lines));
        });
        text.setText(keyframe.getValue().lines().stream().map(PovChatHistory.Line::text).collect(Collectors.joining("\n")));
        text.h(180).tooltip(UIKeys.ACTIONS_CHAT_MESSAGE);
        this.scroll.add(text);
    }
}
