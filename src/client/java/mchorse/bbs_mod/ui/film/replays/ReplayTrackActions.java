package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.film.replays.PerLimbService;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.List;

/** What can be done to one track of a replay, shared by its context menu and the toolbar. */
final class ReplayTrackActions
{
    private ReplayTrackActions()
    {}

    /** Gives the tracks the names and colors the user chose for them. */
    static void applyStyles(Replay replay, List<UIKeyframeSheet> sheets)
    {
        for (UIKeyframeSheet sheet : sheets)
        {
            String title = replay.trackTitles.getTitle(sheet.id);
            Integer color = replay.trackColors.getColor(sheet.id);

            if (title != null)
            {
                sheet.title = IKey.constant(title);
            }

            if (color != null)
            {
                sheet.color = color;
            }
        }
    }

    /** Asks for the name and color of a track; an empty name gives it back its own of both. */
    static void rename(UIReplaysEditor editor, UIKeyframeSheet sheet)
    {
        Replay replay = editor.getReplay();

        if (replay == null)
        {
            return;
        }

        String shown = sheet.title.get();
        int[] picked = {sheet.color};
        UIPromptOverlayPanel panel = new UIPromptOverlayPanel(UIKeys.FILM_REPLAY_RENAME_SHEET_TITLE, UIKeys.FILM_REPLAY_RENAME_SHEET_MESSAGE, (text) ->
        {
            if (text.isBlank())
            {
                replay.trackTitles.setTitle(sheet.id, null);
                replay.trackColors.setColor(sheet.id, null);
            }
            else
            {
                /* Only what was changed is stored, so an untouched name keeps following the language */
                if (!text.equals(shown))
                {
                    replay.trackTitles.setTitle(sheet.id, text);
                }

                if (picked[0] != sheet.color)
                {
                    replay.trackColors.setColor(sheet.id, picked[0]);
                }
            }

            editor.updateChannelsList();
        });
        UIColor color = new UIColor((value) -> picked[0] = value);

        color.setColor(sheet.color);
        color.tooltip(UIKeys.FILM_REPLAY_RENAME_SHEET_COLOR_TOOLTIP);
        color.w(40);
        panel.bar.prepend(color);
        panel.text.setText(shown);

        UIOverlay.addOverlay(editor.getContext(), panel, 300, 0.25F);
    }

    /** The model whose bones the selected pose keyframes of the track can be split into, or null. */
    static ModelForm getLimbForm(UIReplaysEditor editor, UIKeyframeSheet sheet)
    {
        if (editor.getCategory().isPov() || sheet == null || sheet.property == null || !sheet.selection.hasAny()
            || sheet.channel.getFactory() != KeyframeFactories.POSE || !PerLimbService.isPoseName(StringUtils.fileName(sheet.id)))
        {
            return null;
        }

        return FormUtils.getForm(sheet.property) instanceof ModelForm form && form.boneTracks.get() ? form : null;
    }

    static void posesToLimbs(UIReplaysEditor editor, UIKeyframeSheet sheet)
    {
        ModelForm form = getLimbForm(editor, sheet);

        if (form == null)
        {
            return;
        }

        UIReplaysEditorUtils.posesToLimbTracks(editor.getReplay(), sheet, form);
        sheet.selection.removeSelected();
        editor.updateChannelsList();
    }
}
