package mchorse.bbs_mod.ui.forms.editors.utils;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.capture.ParticleEmitterMerge;
import mchorse.bbs_mod.film.capture.ParticleGroupConversion;
import mchorse.bbs_mod.film.capture.ParticleGroupStreams;
import mchorse.bbs_mod.film.capture.ParticleStreamConversion;
import mchorse.bbs_mod.film.capture.ParticleTransfer;
import mchorse.bbs_mod.forms.forms.ParticleGroupForm;
import mchorse.bbs_mod.forms.forms.particlegroup.ParticleEmitterEntry;
import mchorse.bbs_mod.forms.particles.ParticleGroupReplayTracks;
import mchorse.bbs_mod.forms.particles.ParticlePresetCatalog;
import mchorse.bbs_mod.forms.particles.ParticlePresetRecording;
import mchorse.bbs_mod.particles.preset.ParticlePreset;
import mchorse.bbs_mod.particles.preset.ParticlePresetEntries;
import mchorse.bbs_mod.particles.preset.ParticlePresetRecorder;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * What can be done with the emitters of a Particle group as a whole: add a preset, record the group as a preset, make a stream of the
 * emitters, and move or copy them to another group. The options menu of the form editor lists them. The one who asks says which emitter
 * is shown and what to refresh when the emitters change, so the actions do not depend on a panel.
 */
public final class ParticleGroupActions
{
    private final ParticleGroupForm form;
    private final Host host;

    public ParticleGroupActions(ParticleGroupForm form, Host host)
    {
        this.form = form;
        this.host = host;
    }

    /** Adds the options of the group to a context menu. */
    public void addTo(ContextMenuManager menu)
    {
        menu.action(Icons.ADD, UIKeys.GENERAL_ADD, this::add);
        menu.action(Icons.DUPE, UIKeys.GENERAL_DUPE, this::duplicate);
        menu.action(Icons.REMOVE, UIKeys.GENERAL_REMOVE, this::remove);
        menu.action(Icons.GALLERY, UIKeys.GENERAL_PRESETS, () -> UIParticlePresetOverlay.open(this.host.context(), this::addPreset)).separatorBefore();
        menu.action(Icons.SAVE, UIKeys.PARTICLE_PRESETS_RECORD, this::record);
        menu.action(Icons.CONVERT, UIKeys.FORMS_EDITORS_PARTICLE_GROUP_STREAM_ALL, () -> this.makeStream(false));
        menu.action(Icons.CONVERT, UIKeys.FORMS_EDITORS_PARTICLE_GROUP_STREAM_ONE, () -> this.makeStream(true));
        menu.action(Icons.MOVE_TO, UIKeys.PARTICLE_TRANSFER_SUBMENU, this::pickToSend);
        menu.action(Icons.CONVERT, UIKeys.PARTICLE_MERGE_SUBMENU, this::pickToMerge);
    }

    /** Adds an emitter with the values of a new one, and shows it. */
    public void add()
    {
        ParticleEmitterEntry[] made = {null};

        this.host.edit(() -> made[0] = this.form.emitters.addEntry());
        this.host.show(made[0]);
    }

    /** Adds a copy of the shown emitter, and shows it. */
    public void duplicate()
    {
        ParticleEmitterEntry shown = this.host.shown();

        if (shown != null)
        {
            ParticleEmitterEntry[] made = {null};

            this.host.edit(() -> made[0] = this.form.emitters.duplicate(shown));
            this.host.show(made[0]);
        }
    }

    /** Removes the shown emitter, and shows the one that takes its place. */
    public void remove()
    {
        ParticleEmitterEntry shown = this.host.shown();

        if (shown == null)
        {
            return;
        }

        List<ParticleEmitterEntry> entries = this.form.emitters.entries();
        int index = entries.indexOf(shown);
        String id = shown.getId();

        this.host.edit(() -> this.form.emitters.removeEntry(shown));

        entries = this.form.emitters.entries();
        this.host.show(entries.isEmpty() ? null : entries.get(Math.min(index, entries.size() - 1)));

        /* After the pick, which forgets it: an undo brings this emitter back as the shown one */
        this.host.removed(id);
    }

    /** Adds the emitters of a preset to the group, and shows the first of them. */
    private void addPreset(ParticlePresetCatalog.Entry entry)
    {
        List<ParticleEmitterEntry>[] made = new List[] {null};

        this.host.edit(() ->
        {
            List<ParticleEmitterEntry> added = ParticlePresetEntries.addTo(this.form.emitters, entry.preset());

            /* The tracks of the preset are keyed in the film that is open, from the cursor */
            for (int i = 0; i < added.size(); i++)
            {
                ParticleGroupReplayTracks.apply(this.form, added.get(i), entry.preset().emitters().get(i));
            }

            made[0] = added;
        });

        List<ParticleEmitterEntry> added = made[0];

        this.host.show(added.get(0));
    }

    /**
     * Record event: saves the emitters of the group as a preset. Keys selected in the timeline become the tracks of their emitter, with their
     * ticks counted from the first of all; with none selected, the preset holds the values as they are.
     */
    private void record()
    {
        List<ParticleEmitterEntry> entries = this.form.emitters.entries();
        List<Map<String, List<ParticlePreset.Key>>> selected = new ArrayList<>();

        for (ParticleEmitterEntry entry : entries)
        {
            selected.add(ParticleGroupReplayTracks.selected(this.form, entry));
        }

        List<Map<String, List<ParticlePreset.Key>>> tracks = ParticlePresetRecorder.relativeAll(selected);
        List<ParticlePreset.Emitter> emitters = new ArrayList<>();

        for (int i = 0; i < entries.size(); i++)
        {
            emitters.add(ParticlePresetEntries.read(entries.get(i), tracks.get(i)));
        }

        ParticlePresetRecording.ask(this.host.context(), emitters);
    }

    /**
     * Makes a Particle stream of the emitters in a new replay; the group stays.
     *
     * @param onlyShown whether only the shown emitter is made into events
     */
    private void makeStream(boolean onlyShown)
    {
        UIContext context = this.host.context();
        Film film = ParticleStreamConversion.filmOf(this.form);

        if (film == null)
        {
            context.notifyError(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_STREAM_NO_FILM);

            return;
        }

        ParticleEmitterEntry shown = this.host.shown();
        List<ParticleEmitterEntry> entries = onlyShown ? (shown == null ? List.of() : List.of(shown)) : this.form.emitters.entries();
        ParticleGroupStreams.Result result = ParticleGroupConversion.convert(film, this.form, entries);

        if (result == null)
        {
            context.notifyError(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_STREAM_NO_FILM);
        }
        else if (result.stream().size() == 0)
        {
            context.notifyError(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_STREAM_EMPTY);
        }
        else if (result.cut())
        {
            context.notifyError(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_STREAM_CUT.format(result.stream().size()));
        }
        else
        {
            context.notifySuccess(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_STREAM_DONE.format(result.stream().size(), result.approximate(), result.emitters()));
        }
    }

    /** Asks which emitters to send, and then where they go. */
    private void pickToSend()
    {
        UIContext context = this.host.context();

        if (ParticleStreamConversion.filmOf(this.form) == null)
        {
            context.notifyError(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_STREAM_NO_FILM);

            return;
        }

        UIParticleEmitterPickOverlay.open(context, this.form.emitters.entries(), this.host.shown(), (entries, move, close) -> this.send(entries, move, close));
    }

    /** Opens the window that picks the two emitters to merge. */
    public void pickToMerge()
    {
        UIContext context = this.host.context();

        if (ParticleStreamConversion.filmOf(this.form) == null)
        {
            context.notifyError(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_STREAM_NO_FILM);

            return;
        }

        UIParticleEmitterPickOverlay.openPair(context, this.form.emitters.entries(), this.host.shown(), (first, second, close) -> this.merge(first, second, close));
    }

    /**
     * Asks for the stretch of each of the two emitters, and merges them.
     *
     * @param close closes the window that picked the emitters, once they are merged
     */
    private void merge(ParticleEmitterEntry x, ParticleEmitterEntry y, Runnable close)
    {
        UIContext context = this.host.context();
        Film film = ParticleStreamConversion.filmOf(this.form);
        ParticleEmitterMerge.Plan plan = film == null ? null : ParticleEmitterMerge.plan(film, this.form, x, y);

        if (plan == null)
        {
            context.notifyError(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_STREAM_NO_FILM);

            return;
        }

        List<ParticleEmitterEntry> all = this.form.emitters.entries();

        UIParticleEmitterMergeOverlay.open(context, plan, UIKeys.FORMS_EDITORS_PARTICLE_GROUP_EMITTER.format(all.indexOf(plan.first()) + 1),
            UIKeys.FORMS_EDITORS_PARTICLE_GROUP_EMITTER.format(all.indexOf(plan.second()) + 1), (made, verdict, closeMerge) ->
            {
                String gone = made.second().getId();

                ParticleEmitterMerge.apply(film, this.form, made, verdict);
                this.host.show(made.first());
                this.host.removed(gone);
                closeMerge.run();
                close.run();
                context.notifyInfo(UIKeys.PARTICLE_MERGE_DONE);
            });
    }

    /**
     * Asks where the emitters go, and sends them there.
     *
     * @param close closes the window that picked the emitters, once a destination is chosen
     */
    private void send(List<ParticleEmitterEntry> entries, boolean move, Runnable close)
    {
        UIContext context = this.host.context();
        Film film = ParticleStreamConversion.filmOf(this.form);

        if (film == null)
        {
            context.notifyError(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_STREAM_NO_FILM);

            return;
        }

        UIParticleTransferMenu.open(context, film, this.form, move, (destination) ->
        {
            ParticleTransfer.Outcome outcome = ParticleTransfer.fromGroup(film, this.form, entries, destination, move);

            if (move && outcome != null && outcome.moved() > 0)
            {
                List<ParticleEmitterEntry> left = this.form.emitters.entries();

                this.host.show(left.isEmpty() ? null : left.get(0));
            }

            /* The window that picked the emitters stays open until a destination is chosen */
            close.run();

            return outcome;
        });
    }

    /** What the actions need from whoever shows the group. */
    public interface Host
    {
        UIContext context();

        /** @return the emitter that is shown, or null when there is none */
        ParticleEmitterEntry shown();

        /**
         * Makes a change to the emitters of the form. A form inside a film is not linked to the film, so the one that shows it makes the change as a
         * change of the film, or it is no step of its undo; where the form is edited as itself (the form editor) it is just made.
         */
        default void edit(Runnable change)
        {
            change.run();
        }

        /** Remembers the emitter that was just removed, so an undo shows it again where it was. */
        void removed(String id);

        /** Shows an emitter (none when null) and refreshes whatever lists the emitters. */
        void show(ParticleEmitterEntry entry);
    }
}
