package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.BBSModClient;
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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** The emitters of a Particle group: the list, with the buttons that add, copy and remove one, and the values of the picked one. */
public class UIParticleGroupFormPanel extends UIFormPanel<ParticleGroupForm>
{
    /** From this many emitters on, the list is folded in one header for each particle, so hundreds do not flood the panel. */
    private static final int FOLD_FROM = 12;

    private final UIElement list = UI.column(2);
    private final UIElement details = UI.column(5, 0);
    /** Pages through the emitters that show their tracks in the timeline, shown when the group has more than a page of them. */
    private final UILabel pageLabel = UI.label(IKey.EMPTY);
    private final UIElement pager = UI.row(2, 0, UIConstants.CONTROL_HEIGHT);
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
    /** The particles whose emitters are shown, when the list is folded. */
    private final Set<String> openParticles = new HashSet<>();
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

        UIIcon previous = new UIIcon(Icons.ARROW_LEFT, (b) -> this.turnPage(-1));
        UIIcon next = new UIIcon(Icons.ARROW_RIGHT, (b) -> this.turnPage(1));

        previous.tooltip(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_PAGE_TIP);
        next.tooltip(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_PAGE_TIP);
        this.pager.add(previous, this.pageLabel, next);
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

        this.options.add(
            UI.label(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_EMITTERS),
            UI.row(2, 0, UIConstants.CONTROL_HEIGHT, add, duplicate, remove),
            UI.row(2, 0, UIConstants.CONTROL_HEIGHT, presets, record),
            this.list,
            this.details
        );
    }

    @Override
    public void startEdit(ParticleGroupForm form)
    {
        super.startEdit(form);

        List<ParticleEmitterEntry> entries = form.emitters.entries();

        this.picked = entries.isEmpty() ? null : entries.get(0);
        this.openParticles.clear();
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

    /** Moves the timeline to the page of the emitters before or after, held inside the pages there are. */
    private void turnPage(int step)
    {
        ParticleEmitterTrackView view = this.form.emitters.view();
        int count = this.form.emitters.entries().size();

        view.setPage(Math.max(0, Math.min(view.page(count) + step, ParticleEmitterTrackView.pageCount(count) - 1)));
        this.updatePager();
        this.refreshTimeline();
    }

    /** Tells the timeline which emitter is picked, and puts it on the page of that emitter. */
    private void syncTimeline()
    {
        ParticleEmitterTrackView view = this.form.emitters.view();

        view.pick(this.picked == null ? "" : this.picked.getId());

        if (this.picked != null)
        {
            view.setPage(ParticleEmitterTrackView.pageOf(this.form.emitters.entries().indexOf(this.picked)));
        }

        this.refreshTimeline();
    }

    private void updatePager()
    {
        ParticleEmitterTrackView view = this.form.emitters.view();
        int count = this.form.emitters.entries().size();

        this.pageLabel.label = UIKeys.FORMS_EDITORS_PARTICLE_GROUP_PAGE.format(view.page(count) + 1, ParticleEmitterTrackView.pageCount(count));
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

        if (this.picked != null)
        {
            this.openParticles.add(this.picked.particle.get());
        }

        if (entries.size() < FOLD_FROM)
        {
            for (int i = 0; i < entries.size(); i++)
            {
                this.list.add(this.emitterButton(entries.get(i), i));
            }
        }
        else
        {
            this.listFolded(entries);
        }

        this.details.removeFromParent();
        this.pager.removeFromParent();

        if (entries.size() > ParticleEmitterTrackView.PAGE_SIZE)
        {
            this.updatePager();
            this.options.add(this.pager);
        }

        if (this.picked != null)
        {
            this.options.add(this.details);
            this.fill(this.picked);
        }

        this.options.resize();
        this.resize();
    }

    /** One header for each particle, with its emitters under it while it is open; the picked one is always open. */
    private void listFolded(List<ParticleEmitterEntry> entries)
    {
        Map<String, List<Integer>> groups = new LinkedHashMap<>();

        for (int i = 0; i < entries.size(); i++)
        {
            groups.computeIfAbsent(entries.get(i).particle.get(), (id) -> new ArrayList<>()).add(i);
        }

        groups.forEach((particle, indices) ->
        {
            boolean open = this.openParticles.contains(particle);
            UIButton header = new UIButton(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_FOLD.format(particle, indices.size()), (b) ->
            {
                if (!this.openParticles.remove(particle))
                {
                    this.openParticles.add(particle);
                }

                this.rebuild();
            });

            header.background(open);
            this.list.add(header);

            if (open)
            {
                for (int index : indices)
                {
                    this.list.add(this.emitterButton(entries.get(index), index));
                }
            }
        });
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
