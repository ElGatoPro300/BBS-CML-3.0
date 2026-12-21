package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.ParticleGroupForm;
import mchorse.bbs_mod.forms.forms.particlegroup.ParticleEmitterEntry;
import mchorse.bbs_mod.forms.forms.particlegroup.ParticleEmitterTrackCategory;
import mchorse.bbs_mod.forms.forms.particlegroup.ParticleEmitterTrackView;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.utils.ParticleGroupActions;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroupPager;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeTrackLayout;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.ui.utils.KeyframeTrackCatalog;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * The emitters group of the timeline of a Particle group replay: the tracks of the emitters of the form are taken out of the groups the
 * arrangement put them in and set under one group, whose header row has the control that goes through the emitters one at a time.
 */
final class ParticleEmitterTrackRow
{
    /** The end of the key under which the emitter that was just removed is remembered, by replay. */
    private static final String REMOVED = "#removed";

    /** The id of the group of the emitters. */
    static final String GROUP = ":particle_emitters";

    /** The start of the id of a track of an emitter of the form of the replay. */
    private static final String PREFIX = "emitters/";

    private ParticleEmitterTrackRow()
    {}

    /**
     * Gives a Particle group the emitter that its replay showed, when it has none picked: the view is a state of the interface that the form
     * does not keep, so a form that replaces the one of the replay (the form editor closes, an undo) would show the first emitter again.
     */
    static void restore(Map<String, String> remembered, Replay replay)
    {
        if (replay != null && replay.form.get() instanceof ParticleGroupForm form && form.emitters.view().picked().isEmpty())
        {
            form.emitters.view().pick(remembered.get(replay.getId()));

            /* An emitter that was removed is the shown one again when an undo brings it back */
            form.emitters.view().removed(remembered.get(replay.getId() + REMOVED));
        }
    }

    static void add(List<UIKeyframeElement> elements, Map<String, Boolean> collapsed, UIReplaysEditor editor, Map<String, String> remembered, Replay replay, UIReplaysEditor.ReplayCategory category)
    {
        boolean shown = category == UIReplaysEditor.ReplayCategory.ALL || category == UIReplaysEditor.ReplayCategory.MODEL;

        if (!shown || replay == null || replay.isGroup.get() || !(replay.form.get() instanceof ParticleGroupForm form))
        {
            return;
        }

        List<UIKeyframeSheet> sheets = new ArrayList<>();

        take(elements, sheets);

        if (sheets.isEmpty())
        {
            return;
        }

        UIKeyframeGroup group = UIKeyframeTrackLayout.customGroup(GROUP, UIKeys.FORMS_EDITORS_PARTICLE_GROUP_EMITTERS,
            KeyframeTrackCatalog.Family.PARTICLES.color, collapsed.getOrDefault(GROUP, false));

        gather(group, sheets, collapsed);
        group.pager = new UIKeyframeGroupPager(
            () -> index(form), () -> form.emitters.entries().size(), (index) -> select(editor, remembered, replay, form, index), () -> ask(editor, remembered, replay, form),
            UIKeys.FORMS_EDITORS_PARTICLE_GROUP_PAGER);
        group.actionIcon = Icons.GEAR;
        group.actionTooltip = UIKeys.FORMS_EDITORS_PARTICLE_GROUP_OPTIONS;
        group.action = () -> editor.getContext().replaceContextMenu(new ParticleGroupActions(form, host(editor, remembered, replay, form))::addTo);
        elements.add(0, group);
    }

    /**
     * Sets the sheets under the emitters group in a folding group for each category that has tracks, in the order of the categories. The name of a
     * track is short ("X" for an axis), since the group says what it is of. The state of each group is kept as the other groups' is.
     */
    private static void gather(UIKeyframeGroup group, List<UIKeyframeSheet> sheets, Map<String, Boolean> collapsed)
    {
        for (ParticleEmitterTrackCategory category : ParticleEmitterTrackCategory.values())
        {
            String id = GROUP + ":" + category.id();
            UIKeyframeGroup sub = null;

            for (UIKeyframeSheet sheet : sheets)
            {
                ParticleEmitterTrackCategory.Track track = ParticleEmitterTrackCategory.of(sheet.id.substring(sheet.id.lastIndexOf('/') + 1));

                if (track.category() != category)
                {
                    continue;
                }

                if (sub == null)
                {
                    int color = KeyframeTrackCatalog.subcategoryTone(group.color, category.ordinal());

                    sub = UIKeyframeTrackLayout.customGroup(id, L10n.lang(category.key()), color, collapsed.getOrDefault(id, false));
                    sub.child = true;
                    group.add(sub);
                }

                sheet.title = track.key().isEmpty() ? IKey.constant(track.constant()) : L10n.lang(track.key());
                sheet.color = KeyframeTrackCatalog.shade(sub.color, sheet.id);
                sub.add(sheet);
            }
        }
    }

    /**
     * Names the tracks of the emitters in the list of tracks to hide: the category and the track, in place of the raw name. The filter is by the
     * name of the value (the same for every emitter), so the label has no emitter in it.
     */
    static void labelFilters(List<UIKeyframeSheet> sheets, Map<String, IKey> labels)
    {
        for (UIKeyframeSheet sheet : sheets)
        {
            String[] parts = sheet.id.split("/");

            if (parts.length < 3 || !parts[parts.length - 3].equals("emitters"))
            {
                continue;
            }

            ParticleEmitterTrackCategory.Track track = ParticleEmitterTrackCategory.of(parts[parts.length - 1]);
            IKey name = track.key().isEmpty() ? IKey.constant(track.constant()) : L10n.lang(track.key());

            labels.putIfAbsent(ReplayChannelSheetBuilder.filterKey(sheet), IKey.comp(List.of(L10n.lang(track.category().key()), IKey.constant(" · "), name)));
        }
    }

    /** What the options of the group need here: the emitter the timeline shows, and the tracks listed again when the emitters change. */
    private static ParticleGroupActions.Host host(UIReplaysEditor editor, Map<String, String> remembered, Replay replay, ParticleGroupForm form)
    {
        return new ParticleGroupActions.Host()
        {
            @Override
            public UIContext context()
            {
                return editor.getContext();
            }

            @Override
            public void removed(String id)
            {
                form.emitters.view().removed(id);
                remembered.put(replay.getId() + REMOVED, id);
            }

            @Override
            public void edit(Runnable change)
            {
                BaseValue.edit(replay.form, (value) -> change.run());
            }

            @Override
            public ParticleEmitterEntry shown()
            {
                return form.emitters.shown();
            }

            @Override
            public void show(ParticleEmitterEntry entry)
            {
                form.emitters.view().pick(entry == null ? "" : entry.getId());
                remembered.put(replay.getId(), entry == null ? "" : entry.getId());
                remembered.remove(replay.getId() + REMOVED);
                editor.updateChannelsList();
            }
        };
    }

    /** Takes the tracks of the emitters out of the groups they are in, and the groups that stay without anything. */
    private static void take(List<UIKeyframeElement> elements, List<UIKeyframeSheet> taken)
    {
        Iterator<UIKeyframeElement> it = elements.iterator();

        while (it.hasNext())
        {
            UIKeyframeElement element = it.next();

            if (element instanceof UIKeyframeSheet sheet && sheet.id.startsWith(PREFIX))
            {
                taken.add(sheet);
                it.remove();
            }
            else if (element instanceof UIKeyframeGroup group)
            {
                take(group.children, taken);

                if (group.children.isEmpty() && group.packageSheet == null && group.emptyHint == null)
                {
                    it.remove();
                }
            }
        }
    }

    private static int index(ParticleGroupForm form)
    {
        return Math.max(0, form.emitters.entries().indexOf(form.emitters.shown()));
    }

    /** Shows the emitter at {@code index}, held inside the emitters there are, and lists the tracks again. */
    private static void select(UIReplaysEditor editor, Map<String, String> remembered, Replay replay, ParticleGroupForm form, int index)
    {
        List<ParticleEmitterEntry> entries = form.emitters.entries();

        if (!entries.isEmpty())
        {
            String id = entries.get(ParticleEmitterTrackView.clamp(index, entries.size())).getId();

            form.emitters.view().pick(id);
            remembered.put(replay.getId(), id);
            remembered.remove(replay.getId() + REMOVED);
            editor.updateChannelsList();
        }
    }

    /** Asks for the number of the emitter to show. */
    private static void ask(UIReplaysEditor editor, Map<String, String> remembered, Replay replay, ParticleGroupForm form)
    {
        UIPromptOverlayPanel panel = new UIPromptOverlayPanel(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_JUMP, UIKeys.FORMS_EDITORS_PARTICLE_GROUP_PAGER_TIP, (text) ->
        {
            try
            {
                select(editor, remembered, replay, form, Integer.parseInt(text.trim()) - 1);
            }
            catch (NumberFormatException e)
            {
                /* Not a number: the emitter that is shown stays */
            }
        });

        panel.text.setText(String.valueOf(index(form) + 1));
        UIOverlay.addOverlay(editor.getContext(), panel, 300, 0.25F);
    }
}
