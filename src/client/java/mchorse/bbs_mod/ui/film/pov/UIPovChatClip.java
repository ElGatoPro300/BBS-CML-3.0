package mchorse.bbs_mod.ui.film.pov;

import mchorse.bbs_mod.film.replays.pov.actions.PovChatClip;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.List;

/** Clip metrics, undo, source-local keys and screen layout stay in the standard editor. */
public final class UIPovChatClip extends UIPovVisualClip<PovChatClip>
{
    public UIPovChatClip(PovChatClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    @Override
    protected void contentSheets()
    {
        this.sheet(this.clip.history, UIKeys.TEXTURES_BROWSER_HISTORY);
        this.sheet(this.clip.formattedInput, UIKeys.POV.get("chat_formatting"));
        this.sheet(this.clip.suggestions, UIKeys.POV.get("chat_assistance"));
        for (KeyframeChannel<?> channel : List.of(this.clip.input, this.clip.focused, this.clip.cursor, this.clip.selection, this.clip.scroll))
        {
            IKey label = switch (channel.getId())
            {
                case "input" -> UIKeys.ACTIONS_CHAT_MESSAGE;
                case "focused" -> UIKeys.POV.get("chat_open");
                case "cursor" -> UIKeys.POV.get("cursor");
                case "selection" -> UIKeys.TEX_SELECT;
                default -> UIKeys.POV.get("chat_scroll");
            };
            this.sheet(channel, label);
        }
    }
}
