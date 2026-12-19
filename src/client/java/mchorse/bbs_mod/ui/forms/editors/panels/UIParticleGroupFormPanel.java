package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.capture.ParticleGroupConversion;
import mchorse.bbs_mod.film.capture.ParticleGroupStreams;
import mchorse.bbs_mod.film.capture.ParticleStreamConversion;
import mchorse.bbs_mod.film.capture.ParticleTransfer;
import mchorse.bbs_mod.forms.forms.ParticleGroupForm;
import mchorse.bbs_mod.forms.forms.particlegroup.ParticleEmitterEntry;
import mchorse.bbs_mod.forms.forms.particlegroup.ParticleEmitterTrackView;
import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;
import mchorse.bbs_mod.forms.particles.ParticleGroupReplayTracks;
import mchorse.bbs_mod.forms.particles.ParticlePresetCatalog;
import mchorse.bbs_mod.forms.particles.ParticlePresetRecording;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.particles.preset.ParticlePreset;
import mchorse.bbs_mod.particles.preset.ParticlePresetEntries;
import mchorse.bbs_mod.particles.preset.ParticlePresetRecorder;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.utils.UIParticlePresetOverlay;
import mchorse.bbs_mod.ui.forms.editors.utils.UIParticleSettings;
import mchorse.bbs_mod.ui.forms.editors.utils.UIParticleTransferMenu;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** The emitters of a Particle group: the list, with the buttons that add, copy and remove one, and the values of the picked one. */
public class UIParticleGroupFormPanel extends UIFormPanel<ParticleGroupForm>
{
    private final UIElement list = UI.column(2);
    private final UIElement details = UI.column(5, 0);
    /** Goes through the emitters one by one, shown when the group has more than a button each: the arrows, the number and a field to jump. */
    private final UILabel pagerLabel = UI.label(IKey.EMPTY);
    private final UIElement pager = UI.row(2, 0, UIConstants.CONTROL_HEIGHT);
    private final UITrackpad jump;
    private final UIToggle others;
    /** The buttons around the picked emitter, with more emitters than a button each. */
    private final UIElement strip = UI.row(2, 0, UIConstants.CONTROL_HEIGHT);
    private final UIParticleSettings settings;
    private final UITrackpad start;
    private final UIToggle enabled;
    private final UIToggle burst;
    private final UITrackpad count;
    private final UITrackpad frequency;
    private final UITrackpad chance;
    private final UICirculate shape;
    private final UITrackpad radius;
    private final UITrackpad areaX;
    private final UITrackpad areaY;
    private final UITrackpad areaZ;
    private final UITrackpad offsetX;
    private final UITrackpad offsetY;
    private final UITrackpad offsetZ;
    private final UITrackpad velocityX;
    private final UITrackpad velocityY;
    private final UITrackpad velocityZ;
    private final UITrackpad scatter;
    private final UITrackpad seed;

    private ParticleEmitterEntry picked;
    /** What Move to and Copy to take: the shown emitter, all of them, or the ones of the particle of the shown one. */
    private int scope;
    private final UIButton scopeButton = new UIButton(UIKeys.PARTICLE_TRANSFER_SCOPE_SHOWN, (b) -> this.nextScope());
    /** The object the widget edits: the texts of the picked emitter as the game's settings. */
    private ParticleSettings shown = new ParticleSettings();
    private boolean filling;

    public UIParticleGroupFormPanel(UIForm editor)
    {
        super(editor);

        this.settings = new UIParticleSettings()
        {
            @Override
            protected void setParticle(Identifier picked)
            {
                super.setParticle(picked);
                UIParticleGroupFormPanel.this.settingsChanged();
            }

            @Override
            protected void setArguments(String typed)
            {
                super.setArguments(typed);
                UIParticleGroupFormPanel.this.settingsChanged();
            }
        };

        this.start = this.number((e, v) -> e.start.set(v.intValue()), UIKeys.FORMS_EDITORS_PARTICLE_GROUP_START).integer().limit(0);
        this.enabled = new UIToggle(L10n.lang("bbs.ui.forms.editors.modifiers.var.outline.enabled"), true, (b) -> this.write((e) -> e.enabled.set(b.getValue())));
        this.burst = new UIToggle(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_BURST, false, (b) -> this.write((e) -> e.burst.set(b.getValue())));
        this.count = this.number((e, v) -> e.count.set(v.intValue()), UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_COUNT).integer().limit(0, ParticleEmitterEntry.MAX_COUNT);
        this.frequency = this.number((e, v) -> e.frequency.set(v.intValue()), UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_FREQUENCY).integer().limit(1, ParticleEmitterEntry.MAX_FREQUENCY);
        this.chance = this.number((e, v) -> e.chance.set(v.floatValue()), L10n.lang("bbs.ui.forms.editors.modifiers.particle_effects.chance")).limit(0, 1).increment(0.05D);
        this.shape = new UICirculate((b) -> this.write((e) -> e.shape.set(b.getValue())));
        this.shape.addLabel(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_SHAPE_POINT);
        this.shape.addLabel(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_SHAPE_BOX);
        this.shape.addLabel(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_SHAPE_SPHERE);
        this.shape.addLabel(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_SHAPE_RING);
        this.shape.addLabel(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_SHAPE_CONE);
        this.radius = this.number((e, v) -> e.radius.set(v.floatValue()), UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_SHAPE_RADIUS).limit(0, ParticleEmitterEntry.MAX_SIZE).increment(0.1D);
        this.areaX = this.number((e, v) -> e.areaX.set(v.floatValue()), UIKeys.GENERAL_X).limit(0, ParticleEmitterEntry.MAX_SIZE).increment(0.1D);
        this.areaY = this.number((e, v) -> e.areaY.set(v.floatValue()), UIKeys.GENERAL_Y).limit(0, ParticleEmitterEntry.MAX_SIZE).increment(0.1D);
        this.areaZ = this.number((e, v) -> e.areaZ.set(v.floatValue()), UIKeys.GENERAL_Z).limit(0, ParticleEmitterEntry.MAX_SIZE).increment(0.1D);
        this.offsetX = this.number((e, v) -> e.offsetX.set(v.floatValue()), UIKeys.GENERAL_X).increment(0.1D);
        this.offsetY = this.number((e, v) -> e.offsetY.set(v.floatValue()), UIKeys.GENERAL_Y).increment(0.1D);
        this.offsetZ = this.number((e, v) -> e.offsetZ.set(v.floatValue()), UIKeys.GENERAL_Z).increment(0.1D);
        this.velocityX = this.number((e, v) -> e.velocityX.set(v.floatValue()), UIKeys.GENERAL_X).increment(0.05D);
        this.velocityY = this.number((e, v) -> e.velocityY.set(v.floatValue()), UIKeys.GENERAL_Y).increment(0.05D);
        this.velocityZ = this.number((e, v) -> e.velocityZ.set(v.floatValue()), UIKeys.GENERAL_Z).increment(0.05D);
        this.scatter = this.number((e, v) -> e.scatter.set(v.floatValue()), UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_SCATTER).limit(0, 4).increment(0.05D);
        this.seed = this.number((e, v) -> e.seed.set(v.intValue()), L10n.lang("bbs.ui.forms.editors.modifiers.rope.particle_seed")).integer().limit(0, 1000000);

        UIIcon add = new UIIcon(Icons.ADD, (b) -> this.add());
        UIIcon duplicate = new UIIcon(Icons.DUPE, (b) -> this.duplicate());
        UIIcon remove = new UIIcon(Icons.REMOVE, (b) -> this.remove());

        UIIcon previous = new UIIcon(Icons.ARROW_LEFT, (b) -> this.step(-1));
        UIIcon next = new UIIcon(Icons.ARROW_RIGHT, (b) -> this.step(1));

        previous.tooltip(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_PAGER_TIP);
        next.tooltip(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_PAGER_TIP);
        this.pager.add(previous, this.pagerLabel, next);

        this.jump = new UITrackpad((v) -> this.select(v.intValue() - 1)).integer().limit(1, 1);
        this.jump.tooltip(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_JUMP);

        this.others = new UIToggle(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_OTHERS, false, (b) -> this.setOthers(b.getValue()));
        this.others.tooltip(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_OTHERS_TIP);
        add.tooltip(UIKeys.GENERAL_ADD);
        duplicate.tooltip(UIKeys.GENERAL_DUPE);
        remove.tooltip(UIKeys.GENERAL_REMOVE);

        this.details.add(
            this.settings, this.enabled,
            UI.label(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_START), this.start,
            new UISection(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_EMISSION, UI.column(5, 0, this.burst, this.count, this.frequency, this.chance, this.seed)).marginTop(4),
            new UISection(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_SHAPE_SECTION, UI.column(5, 0, this.shape, this.radius, UI.row(this.areaX, this.areaY, this.areaZ),
                UI.label(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_OFFSET), UI.row(this.offsetX, this.offsetY, this.offsetZ))).marginTop(4),
            new UISection(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_VELOCITY, UI.column(5, 0, UI.row(this.velocityX, this.velocityY, this.velocityZ), this.scatter)).marginTop(4)
        );

        UIButton presets = new UIButton(UIKeys.GENERAL_PRESETS, (b) -> UIParticlePresetOverlay.open(this.getContext(), this::addPreset));

        presets.tooltip(UIKeys.PARTICLE_PRESETS_GROUP_TIP);

        UIButton record = new UIButton(UIKeys.PARTICLE_PRESETS_RECORD, (b) -> this.record());

        record.tooltip(UIKeys.PARTICLE_PRESETS_RECORD_TIP);

        UIButton moveTo = new UIButton(UIKeys.PARTICLE_TRANSFER_MOVE, (b) -> this.send(true));
        UIButton copyTo = new UIButton(UIKeys.PARTICLE_TRANSFER_COPY, (b) -> this.send(false));

        moveTo.tooltip(UIKeys.PARTICLE_TRANSFER_TIP);
        copyTo.tooltip(UIKeys.PARTICLE_TRANSFER_TIP);

        UIButton streamAll = new UIButton(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_STREAM_ALL, (b) -> this.makeStream(false));
        UIButton streamOne = new UIButton(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_STREAM_ONE, (b) -> this.makeStream(true));

        streamAll.tooltip(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_STREAM_ALL_TIP);
        streamOne.tooltip(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_STREAM_ONE_TIP);

        this.options.add(
            UI.label(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_EMITTERS),
            UI.row(2, 0, UIConstants.CONTROL_HEIGHT, add, duplicate, remove),
            UI.row(2, 0, UIConstants.CONTROL_HEIGHT, presets, record),
            UI.row(2, 0, UIConstants.CONTROL_HEIGHT, streamAll, streamOne),
            this.scopeButton,
            UI.row(2, 0, UIConstants.CONTROL_HEIGHT, moveTo, copyTo),
            this.list,
            this.details
        );
    }

    @Override
    public void startEdit(ParticleGroupForm form)
    {
        super.startEdit(form);

        /* The shown emitter is the one the timeline already lists, and the first when none was picked */
        this.picked = form.emitters.shown();
        this.syncTimeline();
        this.rebuild();
    }

    private UITrackpad number(BiConsumer<ParticleEmitterEntry, Double> write, IKey label)
    {
        UITrackpad trackpad = new UITrackpad((v) -> this.write((e) -> write.accept(e, v)));

        trackpad.tooltip(label);

        return trackpad;
    }

    private void write(Consumer<ParticleEmitterEntry> change)
    {
        if (this.picked != null && !this.filling)
        {
            change.accept(this.picked);
        }
    }

    /** The widget changed the settings object it was given: its two texts are written to the tracks of the emitter. */
    private void settingsChanged()
    {
        this.write((entry) ->
        {
            entry.particle.set(this.shown.particle == null ? "" : this.shown.particle.toString());
            entry.arguments.set(this.shown.arguments == null ? "" : this.shown.arguments);
        });
    }

    private void add()
    {
        this.picked = this.form.emitters.addEntry();
        this.syncTimeline();
        this.rebuild();
    }

    /** Adds the emitters of a preset to the group, and picks the first of them. */
    private void addPreset(ParticlePresetCatalog.Entry entry)
    {
        List<ParticleEmitterEntry> added = ParticlePresetEntries.addTo(this.form.emitters, entry.preset());

        /* The tracks of the preset are keyed in the film that is open, from the cursor */
        for (int i = 0; i < added.size(); i++)
        {
            ParticleGroupReplayTracks.apply(this.form, added.get(i), entry.preset().emitters().get(i));
        }

        this.picked = added.get(0);
        this.syncTimeline();
        this.rebuild();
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

        ParticlePresetRecording.ask(this.getContext(), emitters);
    }

    /**
     * Makes a Particle stream of the emitters in a new replay; the group stays.
     *
     * @param onlyShown whether only the shown emitter is made into events
     */
    private void makeStream(boolean onlyShown)
    {
        Film film = ParticleStreamConversion.filmOf(this.form);

        if (film == null)
        {
            this.getContext().notifyError(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_STREAM_NO_FILM);

            return;
        }

        List<ParticleEmitterEntry> entries = onlyShown ? (this.picked == null ? List.of() : List.of(this.picked)) : this.form.emitters.entries();
        ParticleGroupStreams.Result result = ParticleGroupConversion.convert(film, this.form, entries);

        if (result == null)
        {
            this.getContext().notifyError(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_STREAM_NO_FILM);
        }
        else if (result.stream().size() == 0)
        {
            this.getContext().notifyError(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_STREAM_EMPTY);
        }
        else if (result.cut())
        {
            this.getContext().notifyError(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_STREAM_CUT.format(result.stream().size()));
        }
        else
        {
            this.getContext().notifySuccess(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_STREAM_DONE.format(result.stream().size(), result.approximate(), result.emitters()));
        }
    }

    private void nextScope()
    {
        this.scope = (this.scope + 1) % 3;
        this.scopeButton.label = this.scope == 0 ? UIKeys.PARTICLE_TRANSFER_SCOPE_SHOWN : this.scope == 1 ? UIKeys.PARTICLE_TRANSFER_SCOPE_ALL : UIKeys.PARTICLE_TRANSFER_SCOPE_TYPE;
    }

    /** The emitters the scope says. */
    private List<ParticleEmitterEntry> scoped()
    {
        List<ParticleEmitterEntry> all = this.form.emitters.entries();

        if (this.scope == 1)
        {
            return all;
        }

        if (this.picked == null)
        {
            return List.of();
        }

        if (this.scope == 0)
        {
            return List.of(this.picked);
        }

        return all.stream().filter((entry) -> entry.particle.get().equals(this.picked.particle.get())).toList();
    }

    /** Asks where the emitters of the scope go, and sends them there. */
    private void send(boolean move)
    {
        Film film = ParticleStreamConversion.filmOf(this.form);

        if (film == null)
        {
            this.getContext().notifyError(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_STREAM_NO_FILM);

            return;
        }

        List<ParticleEmitterEntry> entries = this.scoped();

        UIParticleTransferMenu.open(this.getContext(), film, this.form, move, (destination) ->
        {
            ParticleTransfer.Outcome outcome = ParticleTransfer.fromGroup(film, this.form, entries, destination, move);

            if (move && outcome != null && outcome.moved() > 0)
            {
                List<ParticleEmitterEntry> left = this.form.emitters.entries();

                this.picked = left.isEmpty() ? null : left.get(0);
                this.syncTimeline();
                this.rebuild();
            }

            return outcome;
        });
    }

    private void duplicate()
    {
        if (this.picked != null)
        {
            this.picked = this.form.emitters.duplicate(this.picked);
            this.syncTimeline();
            this.rebuild();
        }
    }

    private void remove()
    {
        if (this.picked == null)
        {
            return;
        }

        List<ParticleEmitterEntry> entries = this.form.emitters.entries();
        int index = entries.indexOf(this.picked);

        this.form.emitters.removeEntry(this.picked);

        entries = this.form.emitters.entries();
        this.picked = entries.isEmpty() ? null : entries.get(Math.min(index, entries.size() - 1));
        this.syncTimeline();
        this.rebuild();
    }

    /** Picks the emitter before or after the picked one, held inside the emitters there are. */
    private void step(int step)
    {
        List<ParticleEmitterEntry> entries = this.form.emitters.entries();

        this.select(entries.indexOf(this.picked) + step);
    }

    /** Picks the emitter at {@code index}, held inside the emitters there are. */
    private void select(int index)
    {
        List<ParticleEmitterEntry> entries = this.form.emitters.entries();

        if (!this.filling && !entries.isEmpty())
        {
            this.picked = entries.get(ParticleEmitterTrackView.clamp(index, entries.size()));
            this.syncTimeline();
            this.rebuild();
        }
    }

    /** The option that lists the tracks with keys of the emitters that are not shown. */
    private void setOthers(boolean others)
    {
        if (!this.filling)
        {
            this.form.emitters.view().setOthers(others);
            this.refreshTimeline();
        }
    }

    /** Tells the timeline which emitter is shown. */
    private void syncTimeline()
    {
        this.form.emitters.view().pick(this.picked == null ? "" : this.picked.getId());
        this.refreshTimeline();
    }

    /** Fills in the controls that go through the emitters: the number, the field to jump and the strip of buttons around the picked one. */
    private void updatePager(List<ParticleEmitterEntry> entries)
    {
        int index = entries.indexOf(this.picked);
        int first = ParticleEmitterTrackView.stripStart(index, entries.size());

        this.filling = true;

        try
        {
            this.jump.limit(1, entries.size());
            this.jump.setValue(index + 1);
        }
        finally
        {
            this.filling = false;
        }

        this.pagerLabel.label = UIKeys.FORMS_EDITORS_PARTICLE_GROUP_PAGER.format(index + 1, entries.size());
        this.strip.removeAll();

        for (int i = first; i < first + ParticleEmitterTrackView.BUTTONS && i < entries.size(); i++)
        {
            this.strip.add(this.emitterButton(entries.get(i), i));
        }
    }

    /** The tracks of the film are listed again, when the film is open, so the page and the picked emitter show in them. */
    private void refreshTimeline()
    {
        UIDashboard dashboard = BBSModClient.getDashboard();
        UIFilmPanel film = dashboard == null ? null : dashboard.getPanel(UIFilmPanel.class);

        if (film != null && film.replayEditor != null)
        {
            film.replayEditor.updateChannelsList();
        }
    }

    /** Lists the emitters again, with the picked one filled in; the values of the picked one show only when there is one. */
    private void rebuild()
    {
        this.list.removeAll();

        List<ParticleEmitterEntry> entries = this.form.emitters.entries();
        boolean few = ParticleEmitterTrackView.fewEmitters(entries.size());

        if (few)
        {
            for (int i = 0; i < entries.size(); i++)
            {
                this.list.add(this.emitterButton(entries.get(i), i));
            }
        }

        this.details.removeFromParent();
        this.pager.removeFromParent();
        this.jump.removeFromParent();
        this.strip.removeFromParent();
        this.others.removeFromParent();

        if (!few)
        {
            this.updatePager(entries);
            this.options.add(this.pager, this.jump, this.strip);
        }

        if (entries.size() > 1)
        {
            this.updateOthers();
            this.options.add(this.others);
        }

        if (this.picked != null)
        {
            this.options.add(this.details);
            this.fill(this.picked);
        }

        this.options.resize();
        this.resize();
    }

    private void updateOthers()
    {
        this.filling = true;

        try
        {
            this.others.setValue(this.form.emitters.view().others());
        }
        finally
        {
            this.filling = false;
        }
    }

    private UIButton emitterButton(ParticleEmitterEntry entry, int index)
    {
        UIButton button = new UIButton(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_EMITTER.format(index + 1), (b) ->
        {
            this.picked = entry;
            this.syncTimeline();
            this.rebuild();
        });

        /* The picked one is the one with a background */
        button.background(entry == this.picked);

        return button;
    }

    private void fill(ParticleEmitterEntry entry)
    {
        this.filling = true;

        try
        {
            this.shown = new ParticleSettings();
            this.shown.particle = Identifier.tryParse(entry.particle.get());
            this.shown.arguments = entry.arguments.get();
            this.settings.setSettings(this.shown);
            this.enabled.setValue(entry.enabled.get());
            this.start.setValue(entry.start.get());
            this.burst.setValue(entry.burst.get());
            this.count.setValue(entry.count.get());
            this.frequency.setValue(entry.frequency.get());
            this.chance.setValue(entry.chance.get());
            this.shape.setValue(entry.shape.get());
            this.radius.setValue(entry.radius.get());
            this.areaX.setValue(entry.areaX.get());
            this.areaY.setValue(entry.areaY.get());
            this.areaZ.setValue(entry.areaZ.get());
            this.offsetX.setValue(entry.offsetX.get());
            this.offsetY.setValue(entry.offsetY.get());
            this.offsetZ.setValue(entry.offsetZ.get());
            this.velocityX.setValue(entry.velocityX.get());
            this.velocityY.setValue(entry.velocityY.get());
            this.velocityZ.setValue(entry.velocityZ.get());
            this.scatter.setValue(entry.scatter.get());
            this.seed.setValue(entry.seed.get());
        }
        finally
        {
            this.filling = false;
        }
    }
}
