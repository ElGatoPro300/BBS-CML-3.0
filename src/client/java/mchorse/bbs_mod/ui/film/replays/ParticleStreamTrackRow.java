package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.film.capture.ParticleStream;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.ParticleStreamForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.utils.ParticleStreamActions;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeTrackLayout;
import mchorse.bbs_mod.ui.utils.KeyframeTrackCatalog;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.List;
import java.util.Map;
import java.util.function.IntPredicate;

/**
 * The row of a Particle stream replay in its timeline. A stream has no tracks, so the row is only a header: a summary of its events and the
 * button with the options (convert, take to a group, move, copy), the same ones as in its form editor, all of them on what plays.
 */
final class ParticleStreamTrackRow
{
    /** The id of the group of the stream. */
    static final String GROUP = ":particle_stream";

    private ParticleStreamTrackRow()
    {}

    static void add(List<UIKeyframeElement> elements, Map<String, Boolean> collapsed, UIReplaysEditor editor, Replay replay, UIReplaysEditor.ReplayCategory category)
    {
        boolean shown = category == UIReplaysEditor.ReplayCategory.ALL || category == UIReplaysEditor.ReplayCategory.MODEL;

        if (!shown || replay == null || replay.isGroup.get() || !(replay.form.get() instanceof ParticleStreamForm form))
        {
            return;
        }

        ParticleStream stream = ParticleStream.parse(form.events.get());
        UIKeyframeGroup group = UIKeyframeTrackLayout.customGroup(GROUP, UIKeys.FORMS_EDITORS_PARTICLE_STREAM_TITLE,
            KeyframeTrackCatalog.Family.PARTICLES.color, collapsed.getOrDefault(GROUP, false));
        IKey summary = stream.size() == 0 ? UIKeys.FORMS_EDITORS_PARTICLE_STREAM_EMPTY
            : UIKeys.FORMS_EDITORS_PARTICLE_STREAM_SUMMARY.format(stream.size(), stream.firstTick(), stream.lastTick());

        group.emptyHint = summary;
        group.actionIcon = Icons.GEAR;
        group.actionTooltip = UIKeys.FORMS_EDITORS_PARTICLE_GROUP_OPTIONS;
        group.action = () -> editor.getContext().replaceContextMenu(new ParticleStreamActions(form, host(editor))::addTo);
        elements.add(0, group);
    }

    /** What the options of the stream need here: all that plays, and the tracks listed again when the stream changes. */
    private static ParticleStreamActions.Host host(UIReplaysEditor editor)
    {
        return new ParticleStreamActions.Host()
        {
            @Override
            public UIContext context()
            {
                return editor.getContext();
            }

            @Override
            public IntPredicate chosen()
            {
                return (index) -> true;
            }

            @Override
            public void changed()
            {
                editor.updateChannelsList();
            }
        };
    }
}
