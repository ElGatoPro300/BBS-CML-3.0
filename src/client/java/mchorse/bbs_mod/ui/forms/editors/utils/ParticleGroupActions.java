package mchorse.bbs_mod.ui.forms.editors.utils;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.capture.ParticleGroupConversion;
import mchorse.bbs_mod.film.capture.ParticleGroupStreams;
import mchorse.bbs_mod.film.capture.ParticleStreamConversion;
import mchorse.bbs_mod.film.capture.ParticleTransfer;
import mchorse.bbs_mod.forms.forms.ParticleGroupForm;
import mchorse.bbs_mod.forms.forms.particlegroup.ParticleEmitterEntry;
import mchorse.bbs_mod.forms.forms.particlegroup.ParticleEmitterTrackView;
import mchorse.bbs_mod.forms.particles.ParticleGroupReplayTracks;
import mchorse.bbs_mod.forms.particles.ParticlePresetCatalog;
import mchorse.bbs_mod.forms.particles.ParticlePresetRecording;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.particles.preset.ParticlePreset;
import mchorse.bbs_mod.particles.preset.ParticlePresetEntries;
import mchorse.bbs_mod.particles.preset.ParticlePresetRecorder;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIDropdown;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.context.UISubmenuAction;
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
        IKey[] scopes = {UIKeys.PARTICLE_TRANSFER_SCOPE_SHOWN, UIKeys.PARTICLE_TRANSFER_SCOPE_ALL, UIKeys.PARTICLE_TRANSFER_SCOPE_TYPE};

        menu.action(Icons.GALLERY, UIKeys.GENERAL_PRESETS, () -> UIParticlePresetOverlay.open(this.host.context(), this::addPreset));
        menu.action(Icons.SAVE, UIKeys.PARTICLE_PRESETS_RECORD, this::record);
        menu.action(Icons.CONVERT, UIKeys.FORMS_EDITORS_PARTICLE_GROUP_STREAM_ALL, () -> this.makeStream(false));
        menu.action(Icons.CONVERT, UIKeys.FORMS_EDITORS_PARTICLE_GROUP_STREAM_ONE, () -> this.makeStream(true));

        /* Move and Copy go together with the scope that says which emitters they take, under one entry that opens on hover */
        UIDropdown.UIDropdownList root = this.cascadeRoot(menu);

        menu.action(new UISubmenuAction(root, Icons.MOVE_TO, UIKeys.PARTICLE_TRANSFER_SUBMENU, (sub) ->
        {
            /* The scope is a list to choose from, with a mark on the one that is on */
            sub.action(new UISubmenuAction(this.cascadeRoot(sub), Icons.FILTER, UIKeys.PARTICLE_TRANSFER_SCOPE_MENU, (scope) ->
            {
                for (int i = 0; i < scopes.length; i++)
                {
                    int value = i;

                    scope.action(this.form.emitters.view().scope() == i ? Icons.CHECKMARK : Icons.NONE, scopes[i], () -> this.form.emitters.view().setScope(value));
                }
            }));
            sub.action(Icons.MOVE_TO, UIKeys.PARTICLE_TRANSFER_MOVE, () -> this.send(true));
            sub.action(Icons.COPY, UIKeys.PARTICLE_TRANSFER_COPY, () -> this.send(false));
        }));
    }

    /** The menu a submenu hangs off: the one the manager has when it is already a list that can cascade, else a new one at the mouse. */
    private UIDropdown.UIDropdownList cascadeRoot(ContextMenuManager menu)
    {
        if (menu.menu instanceof UIDropdown.UIDropdownList list)
        {
            return list;
        }

        UIContext context = this.host.context();
        UIDropdown.UIDropdownList root = new UIDropdown.UIDropdownList(new Area(context.mouseX, context.mouseY, 0, 0), true);

        menu.custom(root);

        return root;
    }

    /** Adds the emitters of a preset to the group, and shows the first of them. */
    private void addPreset(ParticlePresetCatalog.Entry entry)
    {
        List<ParticleEmitterEntry> added = ParticlePresetEntries.addTo(this.form.emitters, entry.preset());

        /* The tracks of the preset are keyed in the film that is open, from the cursor */
        for (int i = 0; i < added.size(); i++)
        {
            ParticleGroupReplayTracks.apply(this.form, added.get(i), entry.preset().emitters().get(i));
        }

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

    /** The emitters the scope says. */
    private List<ParticleEmitterEntry> scoped()
    {
        List<ParticleEmitterEntry> all = this.form.emitters.entries();
        int scope = this.form.emitters.view().scope();
        ParticleEmitterEntry shown = this.host.shown();

        if (scope == ParticleEmitterTrackView.SCOPE_ALL)
        {
            return all;
        }

        if (shown == null)
        {
            return List.of();
        }

        if (scope == ParticleEmitterTrackView.SCOPE_SHOWN)
        {
            return List.of(shown);
        }

        return all.stream().filter((entry) -> entry.particle.get().equals(shown.particle.get())).toList();
    }

    /** Asks where the emitters of the scope go, and sends them there. */
    private void send(boolean move)
    {
        UIContext context = this.host.context();
        Film film = ParticleStreamConversion.filmOf(this.form);

        if (film == null)
        {
            context.notifyError(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_STREAM_NO_FILM);

            return;
        }

        List<ParticleEmitterEntry> entries = this.scoped();

        UIParticleTransferMenu.open(context, film, this.form, move, (destination) ->
        {
            ParticleTransfer.Outcome outcome = ParticleTransfer.fromGroup(film, this.form, entries, destination, move);

            if (move && outcome != null && outcome.moved() > 0)
            {
                List<ParticleEmitterEntry> left = this.form.emitters.entries();

                this.host.show(left.isEmpty() ? null : left.get(0));
            }

            return outcome;
        });
    }

    /** What the actions need from whoever shows the group. */
    public interface Host
    {
        UIContext context();

        /** @return the emitter that is shown, or null when there is none */
        ParticleEmitterEntry shown();

        /** Shows an emitter (none when null) and refreshes whatever lists the emitters. */
        void show(ParticleEmitterEntry entry);
    }
}
