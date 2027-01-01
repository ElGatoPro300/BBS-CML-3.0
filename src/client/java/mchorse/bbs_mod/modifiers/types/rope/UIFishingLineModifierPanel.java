package mchorse.bbs_mod.modifiers.types.rope;

import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.rope.FishState;
import mchorse.bbs_mod.modifiers.rope.FishingHabitat;
import mchorse.bbs_mod.modifiers.rope.FishingLineModifier;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierAxisFields;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierChoiceStrip;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierRenderLayersSection;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.utils.UIParticleSettings;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UISoundEventOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIStringOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;

/** The inspector of the fishing line: the one of the ropes, then its bobbers and what the fish does. */
public class UIFishingLineModifierPanel extends UIRopeModifierPanel
{
    private static final int HEADER = 18;

    private final UIToggle castRod;
    private final UIToggle bobberOrigin;
    private final UIToggle bobberOwnLayers;
    /** The layers of the bobbers, mounted only when they have their own. */
    private final UIModifierRenderLayersSection bobberLayers = new UIModifierRenderLayersSection(this::relayoutInspector);
    private final UIElement bobberLayersSlot = UI.column();
    private final UIToggle bobberDestination;
    private final UITrackpad bobberSize;
    private final UITrackpad bobberX;
    private final UITrackpad bobberY;
    private final UITrackpad bobberZ;
    private final UITrackpad bobberDip;
    private final UIButton bobberTexture;
    private final UIElement bobberTextureRow;

    private final UIModifierChoiceStrip particleState;
    private final UITrackpad particleSeed;
    private final ParticleField waitingParticle;
    private final ParticleField waitingSecondary;
    private final UITrackpad splashChance;
    private final UITrackpad splashNear;
    private final UITrackpad splashFar;
    private final ParticleField approachingParticle;
    private final ParticleField approachingSecondary;
    private final UIToggle wakeRandom;
    private final UITrackpad wakeDirection;
    private final UITrackpad wakeDistance;
    private final UITrackpad wakeWiggle;
    private final ParticleField biteParticle;
    private final ParticleField biteSecondary;
    private final UIModifierChoiceStrip lifeMode;
    /** One row per place of the list, rebuilt when the panel is filled. */
    private final UIElement lifeRows = UI.column();
    private final UIButton addPlace;
    private final ParticleField popParticle;
    private final SoundField biteSound;
    private final ParticleField entryParticle;
    private final ParticleField entrySecondary;
    private final SoundField entrySound;
    private final SoundField castSound;
    private final SoundField reelSound;

    public UIFishingLineModifierPanel()
    {
        super(false);

        this.castRod = this.flag("cast_rod", (line, v) -> line.castRod.set(v));
        this.bobberOrigin = this.flag("bobber_origin", (line, v) -> line.bobberOrigin.set(v));
        this.bobberDestination = this.flag("bobber_destination", (line, v) -> line.bobberDestination.set(v));
        this.bobberSize = this.lineNumber("bobber_size", (line) -> line.bobberSize, "bobber_size");
        this.bobberSize.limit(0D, 16D);
        this.bobberX = this.lineNumber("bobber_x", (line) -> line.bobberX, "bobber_offset");
        this.bobberY = this.lineNumber("bobber_y", (line) -> line.bobberY, "bobber_offset");
        this.bobberZ = this.lineNumber("bobber_z", (line) -> line.bobberZ, "bobber_offset");
        ModifierAxisFields.tint(this.bobberX, this.bobberY, this.bobberZ);
        this.bobberOwnLayers = new UIToggle(RopeLabels.own("bobber_own_layers"), (b) -> this.setOwnLayers(b.getValue()));
        this.bobberOwnLayers.tooltip(RopeLabels.tip("bobber_own_layers"));

        this.bobberDip = this.lineNumber("bobber_dip", (line) -> line.bobberDip, "bobber_dip");
        this.bobberDip.limit(0D, 8D);

        this.bobberTexture = new UIButton(UIKeys.FORMS_EDITORS_BILLBOARD_PICK_TEXTURE, (b) -> this.pickBobberTexture());
        this.bobberTexture.tooltip(RopeLabels.tip("bobber_texture"));
        this.keyedParams(this.bobberTexture, FishingLineModifier.BOBBER_TEXTURE);
        this.bobberTextureRow = imageRow(this.bobberTexture, this::clearBobberTexture);

        this.particleState = this.strip("particle_state", (rope) -> ((FishingLineModifier) rope).particleState);
        this.particleState.option(Icons.CLOSE, RopeLabels.own("state_none"));
        this.particleState.option(Icons.TIME, RopeLabels.own("state_waiting"));
        this.particleState.option(Icons.CURVES, RopeLabels.own("state_approaching"));
        this.particleState.option(Icons.EXCLAMATION, RopeLabels.own("state_bite"));

        this.particleSeed = this.lineNumber("particle_seed", (line) -> line.particleSeed, "particle_seed");
        this.particleSeed.limit(0D, 1000000D).integer();

        this.waitingParticle = this.particle("waiting_particle", "waiting_arguments", "waiting_particle",
            (line) -> line.waitingParticle, (line) -> line.waitingArguments);
        this.waitingSecondary = this.particle("waiting_secondary", "waiting_secondary_arguments", "secondary_particle",
            (line) -> line.waitingSecondary, (line) -> line.waitingSecondaryArguments);
        this.splashChance = this.lineNumber("splash_chance", (line) -> line.splashChance, "splash_chance");
        this.splashChance.limit(0D, 1D);
        this.splashNear = this.lineNumber("splash_near", (line) -> line.splashNear, "splash_radius");
        this.splashNear.limit(0D, 64D);
        this.splashFar = this.lineNumber("splash_far", (line) -> line.splashFar, "splash_radius");
        this.splashFar.limit(0D, 64D);

        this.approachingParticle = this.particle("approaching_particle", "approaching_arguments", "approaching_particle",
            (line) -> line.approachingParticle, (line) -> line.approachingArguments);
        this.approachingSecondary = this.particle("approaching_secondary", "approaching_secondary_arguments", "secondary_particle",
            (line) -> line.approachingSecondary, (line) -> line.approachingSecondaryArguments);
        this.wakeRandom = this.flag("wake_random", (line, v) -> line.wakeRandom.set(v));
        this.wakeDirection = this.lineNumber("wake_direction", (line) -> line.wakeDirection, "wake_direction");
        this.wakeDistance = this.lineNumber("wake_distance", (line) -> line.wakeDistance, "wake_distance");
        this.wakeDistance.limit(0D, 64D);
        this.wakeWiggle = this.lineNumber("wake_wiggle", (line) -> line.wakeWiggle, "wake_wiggle");
        this.wakeWiggle.limit(0D, 180D);

        this.biteParticle = this.particle("bite_particle", "bite_arguments", "bite_particle",
            (line) -> line.biteParticle, (line) -> line.biteArguments);
        this.biteSecondary = this.particle("bite_secondary", "bite_secondary_arguments", "secondary_particle",
            (line) -> line.biteSecondary, (line) -> line.biteSecondaryArguments);
        this.biteSound = this.sound("bite_sound", (line) -> line.biteSound);

        this.castSound = this.sound("cast_sound", (line) -> line.castSound);
        this.reelSound = this.sound("reel_sound", (line) -> line.reelSound);
        this.entryParticle = this.particle("entry_particle", "entry_arguments", "entry_particle",
            (line) -> line.entryParticle, (line) -> line.entryArguments);
        this.entrySecondary = this.particle("entry_secondary", "entry_secondary_arguments", "secondary_particle",
            (line) -> line.entrySecondary, (line) -> line.entrySecondaryArguments);
        this.entrySound = this.sound("entry_sound", (line) -> line.entrySound);

        this.lifeMode = this.strip("life_mode", (rope) -> ((FishingLineModifier) rope).lifeMode);
        this.lifeMode.option(Icons.CHECKMARK, RopeLabels.own("mode_only"));
        this.lifeMode.option(Icons.CLOSE, RopeLabels.own("mode_die"));
        this.addPlace = new UIButton(RopeLabels.own("add_block"), (b) -> this.openPlaces());
        this.addPlace.tooltip(RopeLabels.tip("life_blocks"));
        this.keyedParams(this.addPlace, "life_blocks");
        this.popParticle = this.particle("pop_particle", "pop_arguments", "pop_particle",
            (line) -> line.popParticle, (line) -> line.popArguments);

        this.mountLayout();
    }

    @Override
    protected void addTypeControls()
    {
        super.addTypeControls();

        this.addTypeControl(UIModifierSections.section(
            "rope.bobbers", RopeLabels.own("section_bobbers"), true,
            this.castRod,
            this.bobberDestination,
            this.bobberOrigin,
            UI.labelRow(RopeLabels.own("bobber_size"), this.bobberSize),
            UI.labelRow(RopeLabels.own("bobber_offset"), UI.row(2, 0, UIConstants.CONTROL_HEIGHT, this.bobberX, this.bobberY, this.bobberZ)),
            UI.labelRow(RopeLabels.own("bobber_dip"), this.bobberDip),
            UI.labelRow(RopeLabels.own("bobber_texture"), this.bobberTextureRow),
            this.bobberOwnLayers,
            this.bobberLayersSlot
        ));
        this.addTypeControl(UIModifierSections.section(
            "rope.particles", RopeLabels.own("section_particles"), true,
            UI.labelRow(RopeLabels.own("particle_state"), this.particleState),
            UI.labelRow(RopeLabels.own("particle_seed"), this.particleSeed)
        ));
        this.addTypeControl(UIModifierSections.section(
            "rope.entry", RopeLabels.own("section_entry"), false,
            this.castSound.rows(),
            this.reelSound.rows(),
            this.entryParticle.rows(),
            this.entrySecondary.rows(),
            this.entrySound.rows()
        ));
        this.addTypeControl(UIModifierSections.section(
            "rope.habitat", RopeLabels.own("section_habitat"), false,
            UI.labelRow(RopeLabels.own("life_mode"), this.lifeMode),
            UI.label(RopeLabels.own("life_blocks")),
            this.lifeRows,
            this.addPlace,
            this.popParticle.rows()
        ));
        this.addTypeControl(UIModifierSections.section(
            "rope.waiting", RopeLabels.own("state_waiting"), false,
            this.waitingParticle.rows(),
            this.waitingSecondary.rows(),
            UI.labelRow(RopeLabels.own("splash_chance"), this.splashChance),
            UI.labelRow(RopeLabels.own("splash_near"), this.splashNear),
            UI.labelRow(RopeLabels.own("splash_far"), this.splashFar)
        ));
        this.addTypeControl(UIModifierSections.section(
            "rope.approach", RopeLabels.own("state_approaching"), false,
            this.approachingParticle.rows(),
            this.approachingSecondary.rows(),
            this.wakeRandom,
            UI.labelRow(RopeLabels.own("wake_direction"), this.wakeDirection),
            UI.labelRow(RopeLabels.own("wake_distance"), this.wakeDistance),
            UI.labelRow(RopeLabels.own("wake_wiggle"), this.wakeWiggle)
        ));
        this.addTypeControl(UIModifierSections.section(
            "rope.bite", RopeLabels.own("state_bite"), false,
            this.biteParticle.rows(),
            this.biteSecondary.rows(),
            this.biteSound.rows()
        ));
    }

    @Override
    protected void fillTypeFields()
    {
        super.fillTypeFields();

        if (!(this.rope instanceof FishingLineModifier line))
        {
            return;
        }

        this.castRod.setValue(this.readFlag("cast_rod", line.castRod.get()));
        this.bobberOrigin.setValue(this.readFlag("bobber_origin", line.bobberOrigin.get()));
        this.bobberDestination.setValue(this.readFlag("bobber_destination", line.bobberDestination.get()));
        this.bobberSize.setValue(this.read("bobber_size", line.bobberSize));
        this.bobberX.setValue(this.read("bobber_x", line.bobberX));
        this.bobberY.setValue(this.read("bobber_y", line.bobberY));
        this.bobberZ.setValue(this.read("bobber_z", line.bobberZ));
        this.bobberDip.setValue(this.read("bobber_dip", line.bobberDip));
        this.particleState.setValue(FishState.at(this.read("particle_state", line.particleState)).ordinal());
        this.particleSeed.setValue(this.read("particle_seed", line.particleSeed));
        this.fillParticle(this.waitingParticle, line);
        this.fillParticle(this.waitingSecondary, line);
        this.splashChance.setValue(this.read("splash_chance", line.splashChance));
        this.splashNear.setValue(this.read("splash_near", line.splashNear));
        this.splashFar.setValue(this.read("splash_far", line.splashFar));
        this.fillParticle(this.approachingParticle, line);
        this.fillParticle(this.approachingSecondary, line);
        this.wakeRandom.setValue(this.readFlag("wake_random", line.wakeRandom.get()));
        this.wakeDirection.setValue(this.read("wake_direction", line.wakeDirection));
        this.wakeDistance.setValue(this.read("wake_distance", line.wakeDistance));
        this.wakeWiggle.setValue(this.read("wake_wiggle", line.wakeWiggle));
        this.fillParticle(this.biteParticle, line);
        this.fillParticle(this.biteSecondary, line);
        this.fillSound(this.biteSound, line);
        this.bobberOwnLayers.setValue(line.bobberOwnLayers.get());
        this.showOwnLayers(line);
        this.fillSound(this.castSound, line);
        this.fillSound(this.reelSound, line);
        this.fillParticle(this.entryParticle, line);
        this.fillParticle(this.entrySecondary, line);
        this.fillSound(this.entrySound, line);
        this.lifeMode.setValue(FishingHabitat.of(this.read("life_mode", line.lifeMode), "").only() ? 0 : 1);
        this.fillParticle(this.popParticle, line);
        this.rebuildPlaces(line);
    }

    private void setOwnLayers(boolean own)
    {
        if (this.rope instanceof FishingLineModifier line)
        {
            line.bobberOwnLayers.set(own);
            this.showOwnLayers(line);
        }
    }

    private void showOwnLayers(FishingLineModifier line)
    {
        this.bobberLayersSlot.removeAll();

        if (line.bobberOwnLayers.get())
        {
            this.bobberLayers.bindElement(line, line.bobberLayers, () -> List.of(line));
            this.bobberLayersSlot.add(this.bobberLayers);
        }

        this.relayoutInspector();
    }

    private boolean readFlag(String param, boolean stored)
    {
        return this.animatableSink != null ? this.animatableSink.readBoolean(param, stored) : stored;
    }

    private interface FlagWriter
    {
        void set(FishingLineModifier line, boolean value);
    }

    private UIToggle flag(String param, FlagWriter writer)
    {
        UIToggle toggle = this.keyedToggle(FishingLineModifier.class, RopeLabels.own(param), param, writer::set);

        toggle.tooltip(RopeLabels.tip(param));

        return toggle;
    }

    private UITrackpad lineNumber(String param, Function<FishingLineModifier, ValueFloat> value, String tip)
    {
        UITrackpad trackpad = this.keyedFloat(FishingLineModifier.class, param, (line, v) -> value.apply(line).set(v));

        trackpad.tooltip(RopeLabels.tip(tip));

        return trackpad;
    }

    /** A particle of the line on the panel: its title with the button that takes it off, and the widget of the forms. */
    private record ParticleField(UIElement rows, UIParticleSettings widget, String idParam, String argumentsParam,
        Function<FishingLineModifier, ValueString> id, Function<FishingLineModifier, ValueString> arguments)
    {}

    /** The widget works over two texts of the modifier, each with its track, so what is picked is keyed and undone. */
    private ParticleField particle(String idParam, String argumentsParam, String label,
        Function<FishingLineModifier, ValueString> id, Function<FishingLineModifier, ValueString> args)
    {
        UIParticleSettings widget = new UIParticleSettings()
        {
            @Override
            protected void setParticle(ResourceLocation picked)
            {
                super.setParticle(picked);
                UIFishingLineModifierPanel.this.writeLine(idParam, picked.toString(), id);
            }

            @Override
            protected void setArguments(String typed)
            {
                super.setArguments(typed);
                UIFishingLineModifierPanel.this.writeLine(argumentsParam, typed, args);
            }
        };

        widget.particle.tooltip(RopeLabels.tip(label.equals("secondary_particle") ? label : idParam));
        this.keyedParams(widget, idParam, argumentsParam);

        UIElement header = new UIElement().h(HEADER);
        UILabel title = UI.label(RopeLabels.own(label), HEADER).labelAnchor(0F, 0.5F);
        UIIcon none = new UIIcon(Icons.CLOSE, (b) ->
        {
            this.writeLine(idParam, "", id);
            widget.setSettings(settings("", ""));
        });

        none.tooltip(RopeLabels.own("no_particle"));
        title.relative(header).xy(0, 0).w(1F, -HEADER).h(HEADER);
        none.relative(header).x(1F, -HEADER).y(0).wh(HEADER, HEADER);
        header.add(title, none);

        return new ParticleField(UI.column(header, widget), widget, idParam, argumentsParam, id, args);
    }

    private void writeLine(String param, String text, Function<FishingLineModifier, ValueString> value)
    {
        if (this.rope instanceof FishingLineModifier line)
        {
            this.writeText(param, text, value.apply(line));
        }
    }

    private void fillParticle(ParticleField field, FishingLineModifier line)
    {
        field.widget().setSettings(settings(
            this.readText(field.idParam(), field.id().apply(line)),
            this.readText(field.argumentsParam(), field.arguments().apply(line))
        ));
    }

    /** The stored texts as the object of the game the widget works on; an empty id is no particle. */
    private static ParticleSettings settings(String id, String arguments)
    {
        ParticleSettings settings = new ParticleSettings();

        settings.particle = id.isEmpty() ? null : ResourceLocation.tryParse(id);
        settings.arguments = arguments;

        return settings;
    }

    private List<String> places(FishingLineModifier line)
    {
        return FishingHabitat.parse(this.readText("life_blocks", line.lifeBlocks));
    }

    private void rebuildPlaces(FishingLineModifier line)
    {
        this.lifeRows.removeAll();

        for (String id : this.places(line))
        {
            UIElement row = new UIElement().h(HEADER);
            UILabel name = UI.label(IKey.constant(id), HEADER).labelAnchor(0F, 0.5F);
            UIIcon remove = new UIIcon(Icons.CLOSE, (b) -> this.changePlaces(id, false));

            remove.tooltip(UIKeys.GENERAL_REMOVE);
            name.relative(row).xy(0, 0).w(1F, -HEADER).h(HEADER);
            remove.relative(row).x(1F, -HEADER).y(0).wh(HEADER, HEADER);
            row.add(name, remove);
            this.lifeRows.add(row);
        }

        this.relayoutInspector();
    }

    private void changePlaces(String id, boolean add)
    {
        if (!(this.rope instanceof FishingLineModifier line))
        {
            return;
        }

        List<String> places = this.places(line);

        places.remove(id);

        if (add)
        {
            places.add(id);
        }

        this.writeText("life_blocks", String.join(",", places), line.lifeBlocks);
        this.rebuildPlaces(line);
    }

    /** Every block of the game and the mods, and the fluids, which also count inside waterlogged blocks. */
    private void openPlaces()
    {
        Set<String> ids = new TreeSet<>();

        BuiltInRegistries.BLOCK.keySet().forEach((id) -> ids.add(id.toString()));
        BuiltInRegistries.FLUID.keySet().forEach((id) -> ids.add(id.toString()));

        UIOverlay.addOverlay(this.getContext(), new UIStringOverlayPanel(RopeLabels.own("add_block"), false, ids,
            (id) -> this.changePlaces(id, true)));
    }

    /** A sound of the line on the panel: its title, the id and the button that picks one. */
    private record SoundField(UIElement rows, UITextbox textbox, String param, Function<FishingLineModifier, ValueString> value)
    {}

    private SoundField sound(String param, Function<FishingLineModifier, ValueString> value)
    {
        UITextbox textbox = new UITextbox(200, (id) -> this.writeLine(param, id, value));
        UIButton pick = new UIButton(RopeLabels.own("pick_sound"), (b) -> this.openSounds(textbox, param, value));

        textbox.tooltip(RopeLabels.tip(param));
        this.keyedParams(textbox, param);

        return new SoundField(UI.column(UI.label(RopeLabels.own(param)), textbox, pick), textbox, param, value);
    }

    private void openSounds(UITextbox textbox, String param, Function<FishingLineModifier, ValueString> value)
    {
        if (!(this.rope instanceof FishingLineModifier line))
        {
            return;
        }

        UISoundEventOverlayPanel.open(this.getContext(), this.readText(param, value.apply(line)), 1F, (id) ->
        {
            this.writeLine(param, id, value);
            textbox.setText(id);
        });
    }

    private void fillSound(SoundField field, FishingLineModifier line)
    {
        field.textbox().setText(this.readText(field.param(), field.value().apply(line)));
    }

    private void pickBobberTexture()
    {
        if (!(this.rope instanceof FishingLineModifier line))
        {
            return;
        }

        Link current = this.animatableSink != null
            ? this.animatableSink.readLink(FishingLineModifier.BOBBER_TEXTURE, line.bobberTexture.get())
            : line.bobberTexture.get();

        UITexturePicker.open(this.getContext(), current, (link) ->
        {
            if (this.animatableSink != null)
            {
                this.animatableSink.writeLink(FishingLineModifier.BOBBER_TEXTURE, link);
            }
            else
            {
                line.bobberTexture.set(link);
            }
        });
    }

    /** Back to the bobber of the game: the stored image is cleared, a keyed one gets a key with no image. */
    private void clearBobberTexture()
    {
        if (!(this.rope instanceof FishingLineModifier line))
        {
            return;
        }

        if (this.animatableSink != null)
        {
            this.animatableSink.clearLink(FishingLineModifier.BOBBER_TEXTURE);
        }
        else
        {
            line.bobberTexture.set(null);
        }
    }
}
