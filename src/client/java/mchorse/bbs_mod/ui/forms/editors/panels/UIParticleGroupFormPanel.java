package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.forms.forms.ParticleGroupForm;
import mchorse.bbs_mod.forms.forms.particlegroup.ParticleEmitterEntry;
import mchorse.bbs_mod.forms.forms.particlegroup.ParticleEmitterTrackView;
import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.utils.ParticleGroupActions;
import mchorse.bbs_mod.ui.forms.editors.utils.UIParticleSettings;
import mchorse.bbs_mod.ui.framework.UIContext;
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

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** The emitters of a Particle group: the list, with the buttons that add, copy and remove one, and the values of the picked one. */
public class UIParticleGroupFormPanel extends UIFormPanel<ParticleGroupForm>
{
    private static final int JUMP_WIDTH = 56;

    private final UIElement list = UI.column(2);
    private final UIElement details = UI.column(5, 0);
    /** Goes through the emitters one by one, shown when the group has more than a button each: the arrows, the number and a field to jump, in one line. */
    private final UILabel pagerLabel = UI.label(IKey.EMPTY);
    private final UIElement pager = UI.row(4, 0, UIConstants.CONTROL_HEIGHT);
    private final UITrackpad jump;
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
    /** What the options of the group do; made with the form that is edited. */
    private ParticleGroupActions actions;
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
        /* Only a minimum: with a maximum too a trackpad draws a slider, and the number is held to the emitters there are when it is picked */
        this.jump = new UITrackpad((v) -> this.select(v.intValue() - 1)).integer().limit(1);
        this.jump.tooltip(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_JUMP);
        this.jump.w(JUMP_WIDTH);
        previous.w(UIConstants.CONTROL_HEIGHT);
        next.w(UIConstants.CONTROL_HEIGHT);
        this.pagerLabel.labelAnchor(0.5F, 0.5F);
        this.pager.add(previous, this.pagerLabel, next, this.jump);

        UIIcon groupOptions = new UIIcon(Icons.GEAR, (b) -> this.getContext().replaceContextMenu((menu) -> this.actions.addTo(menu)));

        groupOptions.tooltip(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_OPTIONS);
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

        this.options.add(
            UI.label(UIKeys.FORMS_EDITORS_PARTICLE_GROUP_EMITTERS),
            this.spread(add, duplicate, remove, groupOptions),
            this.list,
            this.details
        );
    }

    /** A row that gives the icons the same space between them, from the left edge to the right one. */
    private UIElement spread(UIIcon... icons)
    {
        UIElement row = new UIElement();

        row.h(UIConstants.CONTROL_HEIGHT);

        for (int i = 0; i < icons.length; i++)
        {
            float at = i / (float) (icons.length - 1);

            icons[i].relative(row).x(at).w(UIConstants.CONTROL_HEIGHT).h(UIConstants.CONTROL_HEIGHT).anchor(at, 0F);
            row.add(icons[i]);
        }

        return row;
    }

    @Override
    public void startEdit(ParticleGroupForm form)
    {
        super.startEdit(form);

        this.actions = new ParticleGroupActions(form, new ParticleGroupActions.Host()
        {
            @Override
            public UIContext context()
            {
                return UIParticleGroupFormPanel.this.getContext();
            }

            @Override
            public ParticleEmitterEntry shown()
            {
                return UIParticleGroupFormPanel.this.picked;
            }

            @Override
            public void show(ParticleEmitterEntry entry)
            {
                UIParticleGroupFormPanel.this.picked = entry;
                UIParticleGroupFormPanel.this.syncTimeline();
                UIParticleGroupFormPanel.this.rebuild();
            }
        });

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
        String id = this.picked.getId();

        this.form.emitters.removeEntry(this.picked);

        entries = this.form.emitters.entries();
        this.picked = entries.isEmpty() ? null : entries.get(Math.min(index, entries.size() - 1));
        this.syncTimeline();

        /* After the pick, which forgets it: an undo brings this emitter back as the shown one */
        this.form.emitters.view().removed(id);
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
            ParticleEmitterEntry entry = entries.get(ParticleEmitterTrackView.clamp(index, entries.size()));

            /* Changing the emitter lists the controls again, and the field to jump is one of them while it is handling its own input, so it waits */
            this.getContext().defer(() ->
            {
                this.picked = entry;
                this.syncTimeline();
                this.rebuild();
            });
        }
    }

    /** Tells the timeline which emitter is shown. */
    private void syncTimeline()
    {
        this.form.emitters.view().pick(this.picked == null ? "" : this.picked.getId());
        this.refreshTimeline();
    }

    /** Fills in the controls that go through the emitters: the number and the field to jump, held between the first and the last emitter. */
    private void updatePager(List<ParticleEmitterEntry> entries)
    {
        int index = entries.indexOf(this.picked);

        this.filling = true;

        try
        {
            this.jump.setValue(index + 1);
        }
        finally
        {
            this.filling = false;
        }

        this.pagerLabel.label = UIKeys.FORMS_EDITORS_PARTICLE_GROUP_PAGER.format(index + 1, entries.size());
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

        if (few)
        {
            this.pager.removeFromParent();
        }

        if (!few)
        {
            this.updatePager(entries);

            /* The pager stays where it is while it is in use: taking the field out and putting it back would end a drag on it */
            if (this.pager.getParent() == null)
            {
                this.options.add(this.pager);
            }
        }

        if (this.picked != null)
        {
            this.options.add(this.details);
            this.fill(this.picked);
        }

        this.options.resize();
        this.resize();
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
