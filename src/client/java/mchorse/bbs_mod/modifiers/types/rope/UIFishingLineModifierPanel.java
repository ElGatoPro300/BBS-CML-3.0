package mchorse.bbs_mod.modifiers.types.rope;

import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;
import mchorse.bbs_mod.modifiers.rope.FishState;
import mchorse.bbs_mod.modifiers.rope.FishingLineModifier;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierAxisFields;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierChoiceStrip;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.utils.UIParticleSettings;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UISoundEventOverlayPanel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import net.minecraft.util.Identifier;

import java.util.function.Function;

/** The inspector of the fishing line: the one of the ropes, then its bobbers and what the fish does. */
public class UIFishingLineModifierPanel extends UIRopeModifierPanel
{
    private final UIToggle bobberOrigin;
    private final UIToggle bobberDestination;
    private final UITrackpad bobberSize;
    private final UITrackpad bobberX;
    private final UITrackpad bobberY;
    private final UITrackpad bobberZ;
    private final UITrackpad bobberDip;
    private final UIButton bobberTexture;
    private final UIElement bobberTextureRow;

    private final UIModifierChoiceStrip particleState;
    private final UIParticleSettings waitingParticle;
    private final UITrackpad splashChance;
    private final UITrackpad splashNear;
    private final UITrackpad splashFar;
    private final UIParticleSettings approachingParticle;
    private final UIToggle wakeRandom;
    private final UITrackpad wakeDirection;
    private final UITrackpad wakeDistance;
    private final UITrackpad wakeWiggle;
    private final UIParticleSettings biteParticle;
    private final UITextbox biteSound;
    private final UIButton pickBiteSound;

    public UIFishingLineModifierPanel()
    {
        super(false);

        this.bobberOrigin = this.flag("bobber_origin", (line, v) -> line.bobberOrigin.set(v));
        this.bobberDestination = this.flag("bobber_destination", (line, v) -> line.bobberDestination.set(v));
        this.bobberSize = this.lineNumber("bobber_size", (line) -> line.bobberSize, "bobber_size");
        this.bobberSize.limit(0D, 16D);
        this.bobberX = this.lineNumber("bobber_x", (line) -> line.bobberX, "bobber_offset");
        this.bobberY = this.lineNumber("bobber_y", (line) -> line.bobberY, "bobber_offset");
        this.bobberZ = this.lineNumber("bobber_z", (line) -> line.bobberZ, "bobber_offset");
        ModifierAxisFields.tint(this.bobberX, this.bobberY, this.bobberZ);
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

        this.waitingParticle = this.particle("waiting_particle", (line) -> line.waitingParticle, (line) -> line.waitingArguments);
        this.splashChance = this.lineNumber("splash_chance", (line) -> line.splashChance, "splash_chance");
        this.splashChance.limit(0D, 1D);
        this.splashNear = this.lineNumber("splash_near", (line) -> line.splashNear, "splash_radius");
        this.splashNear.limit(0D, 64D);
        this.splashFar = this.lineNumber("splash_far", (line) -> line.splashFar, "splash_radius");
        this.splashFar.limit(0D, 64D);

        this.approachingParticle = this.particle("approaching_particle", (line) -> line.approachingParticle, (line) -> line.approachingArguments);
        this.wakeRandom = this.flag("wake_random", (line, v) -> line.wakeRandom.set(v));
        this.wakeDirection = this.lineNumber("wake_direction", (line) -> line.wakeDirection, "wake_direction");
        this.wakeDistance = this.lineNumber("wake_distance", (line) -> line.wakeDistance, "wake_distance");
        this.wakeDistance.limit(0D, 64D);
        this.wakeWiggle = this.lineNumber("wake_wiggle", (line) -> line.wakeWiggle, "wake_wiggle");
        this.wakeWiggle.limit(0D, 180D);

        this.biteParticle = this.particle("bite_particle", (line) -> line.biteParticle, (line) -> line.biteArguments);
        this.biteSound = new UITextbox(200, this::setBiteSound);
        this.biteSound.tooltip(RopeLabels.tip("bite_sound"));
        this.keyedParams(this.biteSound, "bite_sound");
        this.pickBiteSound = new UIButton(RopeLabels.own("pick_sound"), (b) -> this.openSounds());

        this.mountLayout();
    }

    @Override
    protected void addTypeControls()
    {
        super.addTypeControls();

        this.addTypeControl(UIModifierSections.section(
            "rope.bobbers", RopeLabels.own("section_bobbers"), true,
            this.bobberDestination,
            this.bobberOrigin,
            UI.labelRow(RopeLabels.own("bobber_size"), this.bobberSize),
            UI.labelRow(RopeLabels.own("bobber_offset"), UI.row(2, 0, UIConstants.CONTROL_HEIGHT, this.bobberX, this.bobberY, this.bobberZ)),
            UI.labelRow(RopeLabels.own("bobber_dip"), this.bobberDip),
            UI.labelRow(RopeLabels.own("bobber_texture"), this.bobberTextureRow)
        ));
        this.addTypeControl(UIModifierSections.section(
            "rope.particles", RopeLabels.own("section_particles"), true,
            UI.labelRow(RopeLabels.own("particle_state"), this.particleState)
        ));
        this.addTypeControl(UIModifierSections.section(
            "rope.waiting", RopeLabels.own("state_waiting"), false,
            UI.label(RopeLabels.own("waiting_particle")),
            this.waitingParticle,
            UI.labelRow(RopeLabels.own("splash_chance"), this.splashChance),
            UI.labelRow(RopeLabels.own("splash_near"), this.splashNear),
            UI.labelRow(RopeLabels.own("splash_far"), this.splashFar)
        ));
        this.addTypeControl(UIModifierSections.section(
            "rope.approach", RopeLabels.own("state_approaching"), false,
            UI.label(RopeLabels.own("approaching_particle")),
            this.approachingParticle,
            this.wakeRandom,
            UI.labelRow(RopeLabels.own("wake_direction"), this.wakeDirection),
            UI.labelRow(RopeLabels.own("wake_distance"), this.wakeDistance),
            UI.labelRow(RopeLabels.own("wake_wiggle"), this.wakeWiggle)
        ));
        this.addTypeControl(UIModifierSections.section(
            "rope.bite", RopeLabels.own("state_bite"), false,
            UI.label(RopeLabels.own("bite_particle")),
            this.biteParticle,
            UI.label(RopeLabels.own("bite_sound")),
            this.biteSound,
            this.pickBiteSound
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

        this.bobberOrigin.setValue(this.readFlag("bobber_origin", line.bobberOrigin.get()));
        this.bobberDestination.setValue(this.readFlag("bobber_destination", line.bobberDestination.get()));
        this.bobberSize.setValue(this.read("bobber_size", line.bobberSize));
        this.bobberX.setValue(this.read("bobber_x", line.bobberX));
        this.bobberY.setValue(this.read("bobber_y", line.bobberY));
        this.bobberZ.setValue(this.read("bobber_z", line.bobberZ));
        this.bobberDip.setValue(this.read("bobber_dip", line.bobberDip));
        this.particleState.setValue(FishState.at(this.read("particle_state", line.particleState)).ordinal());
        this.waitingParticle.setSettings(settings(line.waitingParticle, line.waitingArguments));
        this.splashChance.setValue(this.read("splash_chance", line.splashChance));
        this.splashNear.setValue(this.read("splash_near", line.splashNear));
        this.splashFar.setValue(this.read("splash_far", line.splashFar));
        this.approachingParticle.setSettings(settings(line.approachingParticle, line.approachingArguments));
        this.wakeRandom.setValue(this.readFlag("wake_random", line.wakeRandom.get()));
        this.wakeDirection.setValue(this.read("wake_direction", line.wakeDirection));
        this.wakeDistance.setValue(this.read("wake_distance", line.wakeDistance));
        this.wakeWiggle.setValue(this.read("wake_wiggle", line.wakeWiggle));
        this.biteParticle.setSettings(settings(line.biteParticle, line.biteArguments));
        this.biteSound.setText(this.readText("bite_sound", line.biteSound));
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

    /** The particle widget of the forms over two texts of the modifier, so that what is picked is saved and undone. */
    private UIParticleSettings particle(String tip, Function<FishingLineModifier, ValueString> id, Function<FishingLineModifier, ValueString> args)
    {
        UIParticleSettings widget = new UIParticleSettings()
        {
            @Override
            protected void setParticle(Identifier picked)
            {
                super.setParticle(picked);

                if (UIFishingLineModifierPanel.this.rope instanceof FishingLineModifier line)
                {
                    id.apply(line).set(picked.toString());
                }
            }

            @Override
            protected void setArguments(String typed)
            {
                super.setArguments(typed);

                if (UIFishingLineModifierPanel.this.rope instanceof FishingLineModifier line)
                {
                    args.apply(line).set(typed);
                }
            }
        };

        widget.particle.tooltip(RopeLabels.tip(tip));

        return widget;
    }

    /** What the particle widget shows: the stored texts as the game's object it works on. */
    private static ParticleSettings settings(ValueString id, ValueString arguments)
    {
        ParticleSettings settings = new ParticleSettings();

        settings.particle = Identifier.tryParse(id.get());
        settings.arguments = arguments.get();

        return settings;
    }

    private void setBiteSound(String id)
    {
        if (this.rope instanceof FishingLineModifier line)
        {
            this.writeText("bite_sound", id, line.biteSound);
        }
    }

    private void openSounds()
    {
        if (!(this.rope instanceof FishingLineModifier line))
        {
            return;
        }

        UISoundEventOverlayPanel.open(this.getContext(), this.readText("bite_sound", line.biteSound), 1F, (id) ->
        {
            this.setBiteSound(id);
            this.biteSound.setText(id);
        });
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
