package mchorse.bbs_mod.modifiers.types.particleeffects;

import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;
import mchorse.bbs_mod.forms.particles.ParticlePresetCatalog;
import mchorse.bbs_mod.forms.particles.ParticlePresetRecording;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.particleeffects.ParticleEffectsModifier;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierAxisFields;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierModeRows;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierChoiceStrip;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.particles.preset.ParticlePreset;
import mchorse.bbs_mod.particles.preset.ParticlePresetEntries;
import mchorse.bbs_mod.particles.preset.ParticlePresetRecorder;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.utils.UIParticlePresetOverlay;
import mchorse.bbs_mod.ui.forms.editors.utils.UIParticleSettings;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** The inspector of the Particle effects modifier: what it gives off, how often, where from and how it moves. */
public class UIParticleEffectsModifierPanel extends UIModifierPanel
{
    /** The numbers of the modifier that a track of a preset can name, which are the ones of an emitter bar its switch. */
    private static final Set<String> TRACK_PARAMS = new LinkedHashSet<>(List.of("count", "frequency", "chance", "shape", "radius", "area_x", "area_y", "area_z",
        "offset_x", "offset_y", "offset_z", "velocity_x", "velocity_y", "velocity_z", "scatter"));

    private final UIModifierChoiceStrip mode;
    private final UIModifierChoiceStrip areaMode;
    private final UIModifierChoiceStrip shape;
    private final UIParticleSettings particle;
    private final UIElement presets = UI.row(2, 0, UIConstants.CONTROL_HEIGHT);
    private final UITrackpad count;
    private final UITrackpad frequency;
    private final UITrackpad chance;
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
    private final UIToggle freeze;
    private final UIAgeGradientEditor ageGradient;

    private final ModifierModeRows modeRows = new ModifierModeRows();
    private UISection colorsSection;
    private UIElement[] colorRows;
    private ParticleEffectsModifier effects;

    public UIParticleEffectsModifierPanel()
    {
        this.mode = this.strip("mode", (modifier) -> modifier.mode);
        this.mode.option(Icons.TIME, ParticleEffectsLabels.own("mode.continuous"));
        this.mode.option(Icons.EXCLAMATION, ParticleEffectsLabels.own("mode.burst"));

        this.areaMode = this.strip("area_mode", (modifier) -> modifier.areaMode);
        this.areaMode.option(Icons.MORPH, ParticleEffectsLabels.own("area_mode.hitbox"));
        this.areaMode.option(Icons.MAXIMIZE, ParticleEffectsLabels.own("area_mode.own"));

        this.shape = this.strip("shape", (modifier) -> modifier.shape);
        this.shape.option(Icons.POINTER, L10n.lang("bbs.ui.forms.editors.vanilla_particle.shape.point"));
        this.shape.option(Icons.MAXIMIZE, L10n.lang("bbs.ui.forms.editors.vanilla_particle.shape.box"));
        this.shape.option(Icons.SPHERE, L10n.lang("bbs.ui.forms.editors.vanilla_particle.shape.sphere"));
        this.shape.option(Icons.CIRCLE, L10n.lang("bbs.ui.forms.editors.vanilla_particle.shape.ring"));
        this.shape.option(Icons.SHAPES, L10n.lang("bbs.ui.forms.editors.vanilla_particle.shape.cone"));

        this.particle = new UIParticleSettings()
        {
            @Override
            protected void setParticle(ResourceLocation picked)
            {
                super.setParticle(picked);
                UIParticleEffectsModifierPanel.this.writeText("particle", picked.toString(), (modifier) -> modifier.particle);
            }

            @Override
            protected void setArguments(String typed)
            {
                super.setArguments(typed);
                UIParticleEffectsModifierPanel.this.writeText("arguments", typed, (modifier) -> modifier.arguments);
            }
        };
        this.particle.particle.tooltip(ParticleEffectsLabels.tip("particle"));
        this.keyedParams(this.particle, "particle", "arguments");

        UIButton presetsButton = new UIButton(UIKeys.GENERAL_PRESETS, (b) -> UIParticlePresetOverlay.open(this.getContext(), this::apply));

        presetsButton.tooltip(ParticleEffectsLabels.tip("preset"));

        UIButton recordButton = new UIButton(UIKeys.PARTICLE_PRESETS_RECORD, (b) -> this.record());

        recordButton.tooltip(UIKeys.PARTICLE_PRESETS_RECORD_TIP);
        this.presets.add(presetsButton, recordButton);

        this.count = this.number("count", (modifier) -> modifier.count, "count");
        this.count.limit(0D, ParticleEffectsModifier.MAX_COUNT).integer();
        this.frequency = this.number("frequency", (modifier) -> modifier.frequency, "frequency");
        this.frequency.limit(1D, ParticleEffectsModifier.MAX_FREQUENCY).integer();
        this.chance = this.number("chance", (modifier) -> modifier.chance, "chance");
        this.chance.limit(0D, 1D);
        this.radius = this.number("radius", (modifier) -> modifier.radius, "radius");
        this.radius.limit(0D, ParticleEffectsModifier.MAX_SIZE);
        this.areaX = this.number("area_x", (modifier) -> modifier.areaX, "area_size");
        this.areaY = this.number("area_y", (modifier) -> modifier.areaY, "area_size");
        this.areaZ = this.number("area_z", (modifier) -> modifier.areaZ, "area_size");
        this.offsetX = this.number("offset_x", (modifier) -> modifier.offsetX, "offset");
        this.offsetY = this.number("offset_y", (modifier) -> modifier.offsetY, "offset");
        this.offsetZ = this.number("offset_z", (modifier) -> modifier.offsetZ, "offset");
        this.velocityX = this.number("velocity_x", (modifier) -> modifier.velocityX, "velocity");
        this.velocityY = this.number("velocity_y", (modifier) -> modifier.velocityY, "velocity");
        this.velocityZ = this.number("velocity_z", (modifier) -> modifier.velocityZ, "velocity");
        this.scatter = this.number("scatter", (modifier) -> modifier.scatter, "scatter");
        this.scatter.limit(0D, 4D);
        this.seed = this.number("seed", (modifier) -> modifier.seed, "seed");
        this.seed.limit(0D, 1000000D).integer();
        this.freeze = new UIToggle(ParticleEffectsLabels.own("freeze"), true, (b) ->
        {
            if (this.effects != null)
            {
                this.effects.freezeAtBirth.set(b.getValue());
            }
        });
        this.freeze.tooltip(ParticleEffectsLabels.tip("freeze"));
        this.ageGradient = new UIAgeGradientEditor(new UIAgeGradientEditor.Host()
        {
            @Override
            public void switched()
            {
                UIParticleEffectsModifierPanel.this.refreshColorRows();
            }

            @Override
            public void beginGesture()
            {
                UIParticleEffectsModifierPanel.this.beginGesture();
            }

            @Override
            public void endGesture()
            {
                UIParticleEffectsModifierPanel.this.endGesture();
            }
        });
        ModifierAxisFields.tint(this.areaX, this.areaY, this.areaZ);
        ModifierAxisFields.tint(this.offsetX, this.offsetY, this.offsetZ);
        ModifierAxisFields.tint(this.velocityX, this.velocityY, this.velocityZ);

        this.mountLayout();
    }

    @Override
    protected void addTypeControls()
    {
        this.addTypeControl(UIModifierSections.section(
            "particle_effects.particle", L10n.lang("bbs.ui.forms.editors.vanilla_particle.editor.title"), true,
            UI.labelRow(ParticleEffectsLabels.own("preset"), this.presets),
            this.particle
        ));
        this.addTypeControl(UIModifierSections.section(
            "particle_effects.emission", L10n.lang("bbs.ui.forms.editors.vanilla_particle.emission"), true,
            UI.labelRow(ParticleEffectsLabels.own("mode"), this.mode),
            UI.labelRow(L10n.lang("bbs.ui.forms.editors.vanilla_particle.count"), this.count),
            UI.labelRow(L10n.lang("bbs.ui.forms.editors.vanilla_particle.frequency"), this.frequency),
            UI.labelRow(ParticleEffectsLabels.own("chance"), this.chance),
            UI.labelRow(L10n.lang("bbs.ui.forms.editors.modifiers.rope.particle_seed"), this.seed)
        ));
        this.addTypeControl(UIModifierSections.section(
            "particle_effects.area", ParticleEffectsLabels.own("section_area"), true,
            UI.labelRow(ParticleEffectsLabels.own("area_mode"), this.areaMode),
            UI.labelRow(L10n.lang("bbs.ui.forms.editors.vanilla_particle.shape"), this.shape),
            UI.labelRow(L10n.lang("bbs.ui.forms.editors.vanilla_particle.shape.radius"), this.radius),
            UI.row(2, 0, UIConstants.CONTROL_HEIGHT, this.areaX, this.areaY, this.areaZ),
            UI.row(2, 0, UIConstants.CONTROL_HEIGHT, this.offsetX, this.offsetY, this.offsetZ)
        ));
        UIElement[] gradient = this.ageGradient.gradientRows();

        this.colorRows = new UIElement[] {this.freeze, this.ageGradient.switchRow(), gradient[0], gradient[1]};
        this.colorsSection = UIModifierSections.section(
            "particle_effects.colors", L10n.lang("bbs.ui.camera.panels.effects.subgroup.colors"), true, this.colorRows
        );
        this.addTypeControl(this.colorsSection);
        this.addTypeControl(UIModifierSections.section(
            "particle_effects.velocity", L10n.lang("bbs.ui.forms.editors.vanilla_particle.velocity"), true,
            UI.row(2, 0, UIConstants.CONTROL_HEIGHT, this.velocityX, this.velocityY, this.velocityZ),
            UI.labelRow(L10n.lang("bbs.ui.forms.editors.vanilla_particle.scatter"), this.scatter)
        ));
    }

    @Override
    public void fill(Modifier modifier)
    {
        this.effects = modifier instanceof ParticleEffectsModifier ? (ParticleEffectsModifier) modifier : null;
        super.fill(modifier);
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.effects == null)
        {
            return;
        }

        ParticleEffectsModifier modifier = this.effects;
        boolean own = this.read("area_mode", modifier.areaMode) >= 0.5F;
        ParticleSettings settings = new ParticleSettings();

        settings.particle = ResourceLocation.tryParse(this.readText("particle", modifier.particle));
        settings.arguments = this.readText("arguments", modifier.arguments);
        this.particle.setSettings(settings);

        this.mode.setValue(this.read("mode", modifier.mode) >= 0.5F ? 1 : 0);
        this.areaMode.setValue(own ? 1 : 0);
        this.shape.setValue(Math.round(this.read("shape", modifier.shape)));
        this.count.setValue(this.read("count", modifier.count));
        this.frequency.setValue(this.read("frequency", modifier.frequency));
        this.chance.setValue(this.read("chance", modifier.chance));
        this.radius.setValue(this.read("radius", modifier.radius));
        this.areaX.setValue(this.read("area_x", modifier.areaX));
        this.areaY.setValue(this.read("area_y", modifier.areaY));
        this.areaZ.setValue(this.read("area_z", modifier.areaZ));
        this.offsetX.setValue(this.read("offset_x", modifier.offsetX));
        this.offsetY.setValue(this.read("offset_y", modifier.offsetY));
        this.offsetZ.setValue(this.read("offset_z", modifier.offsetZ));
        this.velocityX.setValue(this.read("velocity_x", modifier.velocityX));
        this.velocityY.setValue(this.read("velocity_y", modifier.velocityY));
        this.velocityZ.setValue(this.read("velocity_z", modifier.velocityZ));
        this.scatter.setValue(this.read("scatter", modifier.scatter));
        this.seed.setValue(this.read("seed", modifier.seed));
        this.freeze.setValue(modifier.freezeAtBirth.get());
        this.ageGradient.bind(modifier);

        /* The frequency is for the continuous mode, the shape and the size for the own area */
        this.frequency.setEnabled(this.mode.getValue() == 0);
        this.shape.setEnabled(own);
        this.radius.setEnabled(own);
        this.areaX.setEnabled(own);
        this.areaY.setEnabled(own);
        this.areaZ.setEnabled(own);
    }

    /** The bar of the gradient and its colour are rows of the section only while the gradient is on: the section is measured again. */
    private void refreshColorRows()
    {
        if (this.colorsSection == null)
        {
            return;
        }

        boolean on = this.ageGradient.isOn();

        if (this.modeRows.layout(this.colorsSection, this.colorRows, (row) -> on || !this.ageGradient.isGradientRow(row)))
        {
            this.relayoutInspectorKeepingScroll();
        }
    }

    /** One of the keyed numbers of the modifier. */
    private interface Param
    {
        ValueFloat of(ParticleEffectsModifier modifier);
    }

    private float read(String param, ValueFloat stored)
    {
        return this.animatableSink != null ? this.animatableSink.readFloat(param, stored.get()) : stored.get();
    }

    private void write(String param, ValueFloat stored, float value)
    {
        if (this.animatableSink != null)
        {
            this.animatableSink.writeFloat(param, value);
        }
        else
        {
            stored.set(value);
        }
    }

    private String readText(String param, ValueString stored)
    {
        return this.animatableSink != null ? this.animatableSink.readString(param, stored.get()) : stored.get();
    }

    /** Keys a text at the playhead on a film, or stores it. */
    private void writeText(String param, String text, Function<ParticleEffectsModifier, ValueString> stored)
    {
        if (this.effects == null)
        {
            return;
        }

        if (this.animatableSink != null)
        {
            this.animatableSink.writeString(param, text);
        }
        else
        {
            stored.apply(this.effects).set(text);
        }
    }

    private UITrackpad number(String param, Param value, String tip)
    {
        UITrackpad trackpad = this.keyedFloat(ParticleEffectsModifier.class, param, (modifier, v) -> value.of(modifier).set(v));

        trackpad.tooltip(ParticleEffectsLabels.tip(tip));

        return trackpad;
    }

    private UIModifierChoiceStrip strip(String param, Param value)
    {
        UIModifierChoiceStrip strip = new UIModifierChoiceStrip((b) ->
        {
            if (this.effects != null)
            {
                this.write(param, value.of(this.effects), b.getValue());
                this.fillTypeFields();
            }
        });

        strip.tooltip(ParticleEffectsLabels.tip(param));
        this.keyedParams(strip, param);

        return strip;
    }

    /**
     * Keys the tracks of a preset on a film, from the playhead: the tick of a key is counted from where the preset is applied. In the form
     * editor there are no keys, so the tracks are left out. A value the modifier does not have (a switch that turns the emitter off) is left out.
     */
    private void applyTracks(ParticlePreset.Emitter emitter)
    {
        if (this.animatableSink == null || this.animatableSink.getMaps() == null)
        {
            return;
        }

        float start = this.animatableSink.getTick();

        for (Map.Entry<String, List<ParticlePreset.Key>> track : emitter.tracks().entrySet())
        {
            if (!TRACK_PARAMS.contains(track.getKey()))
            {
                continue;
            }

            for (ParticlePreset.Key key : track.getValue())
            {
                this.animatableSink.writeFloatAt(track.getKey(), start + key.tick(), (float) key.value());
            }
        }
    }

    /**
     * Record event: saves the modifier as a preset. With keys selected in the timeline, the preset holds those keys as tracks, their ticks
     * counted from the first one; with none, it holds the values at the playhead.
     */
    private void record()
    {
        if (this.effects == null)
        {
            return;
        }

        ParticleEffectsModifier modifier = this.effects;
        Map<String, List<ParticlePreset.Key>> selected = new LinkedHashMap<>();

        if (this.animatableSink != null)
        {
            for (String param : TRACK_PARAMS)
            {
                List<ParticlePreset.Key> keys = new ArrayList<>();

                for (float[] key : this.animatableSink.selectedFloatKeys(param))
                {
                    keys.add(new ParticlePreset.Key(Math.round(key[0]), key[1]));
                }

                if (!keys.isEmpty())
                {
                    selected.put(param, keys);
                }
            }
        }

        ParticlePreset.Emitter emitter = new ParticlePreset.Emitter(
            this.readText("particle", modifier.particle), this.readText("arguments", modifier.arguments),
            this.read("mode", modifier.mode) >= 0.5F, Math.round(this.read("count", modifier.count)), Math.round(this.read("frequency", modifier.frequency)),
            this.read("chance", modifier.chance), 0, this.read("area_mode", modifier.areaMode) < 0.5F,
            ParticlePreset.Shape.of(Math.round(this.read("shape", modifier.shape))), this.read("radius", modifier.radius),
            new ParticlePreset.Vec(this.read("area_x", modifier.areaX), this.read("area_y", modifier.areaY), this.read("area_z", modifier.areaZ)),
            new ParticlePreset.Vec(this.read("offset_x", modifier.offsetX), this.read("offset_y", modifier.offsetY), this.read("offset_z", modifier.offsetZ)),
            new ParticlePreset.Vec(this.read("velocity_x", modifier.velocityX), this.read("velocity_y", modifier.velocityY), this.read("velocity_z", modifier.velocityZ)),
            this.read("scatter", modifier.scatter), ParticlePresetRecorder.relative(selected));

        ParticlePresetRecording.ask(this.getContext(), List.of(emitter));
    }

    /**
     * Writes the values of a preset: one step of undo, and keyed on a film as any other change. A modifier is one emitter, so it takes the
     * first of the preset and says so when there were more.
     */
    private void apply(ParticlePresetCatalog.Entry entry)
    {
        if (this.effects == null)
        {
            return;
        }

        List<ParticlePreset.Emitter> emitters = entry.preset().emitters();
        ParticlePreset.Emitter emitter = emitters.get(0);
        ParticleEffectsModifier modifier = this.effects;

        this.oneStep(() ->
        {
            this.writeText("particle", ParticlePresetEntries.particleId(emitter.particle()), (m) -> m.particle);
            this.writeText("arguments", emitter.arguments(), (m) -> m.arguments);
            this.write("mode", modifier.mode, emitter.burst() ? 1F : 0F);
            this.write("count", modifier.count, emitter.count());
            this.write("frequency", modifier.frequency, emitter.frequency());
            this.write("chance", modifier.chance, emitter.chance());
            this.write("area_mode", modifier.areaMode, emitter.hitbox() ? 0F : 1F);

            if (!emitter.hitbox())
            {
                this.write("shape", modifier.shape, emitter.shape().ordinal());
                this.write("radius", modifier.radius, emitter.radius());
                this.write("area_x", modifier.areaX, emitter.area().x());
                this.write("area_y", modifier.areaY, emitter.area().y());
                this.write("area_z", modifier.areaZ, emitter.area().z());
            }

            this.write("offset_x", modifier.offsetX, emitter.offset().x());
            this.write("offset_y", modifier.offsetY, emitter.offset().y());
            this.write("offset_z", modifier.offsetZ, emitter.offset().z());
            this.write("velocity_x", modifier.velocityX, emitter.velocity().x());
            this.write("velocity_y", modifier.velocityY, emitter.velocity().y());
            this.write("velocity_z", modifier.velocityZ, emitter.velocity().z());
            this.write("scatter", modifier.scatter, emitter.scatter());
            this.applyTracks(emitter);
        });
        this.fillTypeFields();

        if (emitters.size() > 1)
        {
            this.getContext().notifyInfo(UIKeys.PARTICLE_PRESETS_EXTRA.format(emitters.size() - 1));
        }
    }
}
