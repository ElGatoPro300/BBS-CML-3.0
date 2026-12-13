package mchorse.bbs_mod.modifiers.types.rope;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.rope.LeashModifier;
import mchorse.bbs_mod.modifiers.rope.RopeAnchor;
import mchorse.bbs_mod.modifiers.rope.RopeCurve;
import mchorse.bbs_mod.modifiers.rope.RopeDestination;
import mchorse.bbs_mod.modifiers.rope.RopeHand;
import mchorse.bbs_mod.modifiers.rope.RopeModifier;
import mchorse.bbs_mod.modifiers.rope.RopeStyle;
import mchorse.bbs_mod.modifiers.types.color.ReplayChoice;
import mchorse.bbs_mod.modifiers.ui.limb.UIMemberSelector;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierAxisFields;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierChoiceStrip;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.replays.UIReplayPicker;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/** The inspector of the rope modifiers: where the rope goes, where it starts, its shape and its colors. */
public class UIRopeModifierPanel extends UIModifierPanel
{
    private final UIModifierChoiceStrip destinationMode;
    private final UIModifierChoiceStrip destinationAnchor;
    private final UIModifierChoiceStrip originAnchor;
    private final UIModifierChoiceStrip hand;
    private final UIModifierChoiceStrip destinationHand;
    private final UIModifierChoiceStrip curve;
    private final UIModifierChoiceStrip style;
    private final UITrackpad blendTicks;
    private final UITrackpad offsetX;
    private final UITrackpad offsetY;
    private final UITrackpad offsetZ;
    private final UITrackpad pointX;
    private final UITrackpad pointY;
    private final UITrackpad pointZ;
    private final UITrackpad originX;
    private final UITrackpad originY;
    private final UITrackpad originZ;
    private final UITrackpad sag;
    private final UITrackpad thickness;
    private final UITrackpad segments;
    private final UIToggle relative;
    private final UIColor color;
    private final UIColor color2;
    private final UIReplayPicker replayPicker = new UIReplayPicker(this::setReplay, this::relayoutInspector);
    private final UIMemberSelector memberSelector = new UIMemberSelector(UIKeys.FORMS_EDITOR_BONE, this::setMember);

    protected RopeModifier rope;
    private final UIElement replayRows = UI.column();
    private boolean filling;

    public UIRopeModifierPanel()
    {
        this(true);
    }

    /** @param mount false for a panel that has controls of its own to make first, which then lays itself out */
    protected UIRopeModifierPanel(boolean mount)
    {
        this.destinationMode = this.strip("destination_mode", (rope) -> rope.destinationMode);
        this.destinationMode.option(Icons.MORPH, L10n.lang("bbs.ui.film.replay.replay"));
        this.destinationMode.option(Icons.SPACE_GLOBAL, L10n.lang("bbs.ui.camera.panels.point"));

        this.destinationAnchor = this.anchorStrip("destination_anchor", (rope) -> rope.destinationAnchor);
        this.originAnchor = this.anchorStrip("origin_anchor", (rope) -> rope.originAnchor);

        this.hand = this.handStrip("hand", (rope) -> rope.hand);
        this.destinationHand = this.handStrip("destination_hand", (rope) -> rope.destinationHand);

        this.curve = this.strip("curve", (rope) -> rope.curve);
        this.curve.option(Icons.LINK, UIKeys.C_MODIFIER_TYPE.get(LeashModifier.ID));
        this.curve.option(Icons.CURVES, RopeLabels.own("curve_fishing"));
        this.curve.option(Icons.LINE, RopeLabels.own("curve_straight"));

        this.style = this.strip("style", (rope) -> rope.style);
        this.style.option(Icons.OUTLINE, RopeLabels.own("style_ribbon"));
        this.style.option(Icons.LINE, L10n.lang("bbs.ui.textures.editor.line"));

        this.blendTicks = new UITrackpad((v) ->
        {
            if (this.rope != null)
            {
                this.rope.blendTicks.set(v.floatValue());
            }
        });
        this.blendTicks.limit(0D, 40D).integer();
        this.blendTicks.tooltip(RopeLabels.tip("transition"));

        this.offsetX = this.number("offset_x", (rope) -> rope.offsetX, "offset");
        this.offsetY = this.number("offset_y", (rope) -> rope.offsetY, "offset");
        this.offsetZ = this.number("offset_z", (rope) -> rope.offsetZ, "offset");
        this.pointX = this.number("point_x", (rope) -> rope.pointX, "point");
        this.pointY = this.number("point_y", (rope) -> rope.pointY, "point");
        this.pointZ = this.number("point_z", (rope) -> rope.pointZ, "point");
        this.originX = this.number("origin_x", (rope) -> rope.originX, "origin_offset");
        this.originY = this.number("origin_y", (rope) -> rope.originY, "origin_offset");
        this.originZ = this.number("origin_z", (rope) -> rope.originZ, "origin_offset");
        ModifierAxisFields.tint(this.offsetX, this.offsetY, this.offsetZ);
        ModifierAxisFields.tint(this.pointX, this.pointY, this.pointZ);
        ModifierAxisFields.tint(this.originX, this.originY, this.originZ);

        this.sag = this.number("sag", (rope) -> rope.sag, "sag");
        this.thickness = this.number("thickness", (rope) -> rope.thickness, "thickness");
        this.thickness.limit(0D, 1D);
        this.segments = this.number("segments", (rope) -> rope.segments, "segments");
        this.segments.limit(0D, RopeModifier.MAX_SEGMENTS).integer();

        this.keyedParams(this.replayPicker, "destination_replay");
        this.keyedParams(this.memberSelector, "destination_member");

        this.relative = this.keyedToggle(RopeModifier.class, RopeLabels.own("relative_to_form"), "relative", (rope, v) -> rope.relative.set(v));
        this.relative.tooltip(RopeLabels.tip("relative"));

        this.color = this.picker("color_", "color", false);
        this.color2 = this.picker("color2_", "color2", true);

        if (mount)
        {
            this.mountLayout();
        }
    }

    @Override
    protected void addTypeControls()
    {
        this.addTypeControl(UIModifierSections.section(
            "rope.destination", RopeLabels.own("destination_mode"), true,
            UI.labelRow(RopeLabels.own("destination_mode"), this.destinationMode),
            this.replayRows,
            UI.labelRow(RopeLabels.own("destination_anchor"), this.destinationAnchor),
            UI.labelRow(RopeLabels.own("destination_hand"), this.destinationHand),
            UI.row(2, 0, UIConstants.CONTROL_HEIGHT, this.offsetX, this.offsetY, this.offsetZ),
            UI.labelRow(L10n.lang("bbs.ui.forms.editors.modifiers.trail.transition"), this.blendTicks)
        ));
        this.addTypeControl(UIModifierSections.section(
            "rope.point", L10n.lang("bbs.ui.camera.panels.point"), false,
            UI.row(2, 0, UIConstants.CONTROL_HEIGHT, this.pointX, this.pointY, this.pointZ),
            this.relative
        ));
        this.addTypeControl(UIModifierSections.section(
            "rope.origin", RopeLabels.own("origin_anchor"), true,
            UI.labelRow(RopeLabels.own("origin_anchor"), this.originAnchor),
            UI.labelRow(RopeLabels.own("hand"), this.hand),
            UI.row(2, 0, UIConstants.CONTROL_HEIGHT, this.originX, this.originY, this.originZ)
        ));
        this.addTypeControl(UIModifierSections.section(
            "rope.shape", RopeLabels.own("section_rope"), true,
            UI.labelRow(L10n.lang("bbs.ui.camera.clips.bbs:curve"), this.curve),
            UI.labelRow(RopeLabels.own("style"), this.style),
            UI.labelRow(RopeLabels.own("sag"), this.sag),
            UI.labelRow(L10n.lang("bbs.ui.forms.editors.modifiers.var.outline.thickness"), this.thickness),
            UI.labelRow(RopeLabels.own("segments"), this.segments)
        ));
        this.addTypeControl(UIModifierSections.section(
            "rope.colors", L10n.lang("bbs.ui.camera.panels.effects.subgroup.colors"), true,
            UI.labelRow(L10n.lang("bbs.ui.forms.editors.fluid.color"), this.color),
            UI.labelRow(RopeLabels.own("color2"), this.color2)
        ));
    }

    @Override
    public void fill(Modifier modifier)
    {
        this.rope = modifier instanceof RopeModifier ? (RopeModifier) modifier : null;
        super.fill(modifier);
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.rope == null)
        {
            return;
        }

        this.destinationMode.setValue(RopeDestination.at(this.read("destination_mode", this.rope.destinationMode)).ordinal());
        this.destinationAnchor.setValue(RopeAnchor.at(this.read("destination_anchor", this.rope.destinationAnchor)).ordinal());
        this.originAnchor.setValue(RopeAnchor.at(this.read("origin_anchor", this.rope.originAnchor)).ordinal());
        this.hand.setValue(RopeHand.at(this.read("hand", this.rope.hand)).ordinal());
        this.destinationHand.setValue(RopeHand.at(this.read("destination_hand", this.rope.destinationHand)).ordinal());
        this.curve.setValue(RopeCurve.at(this.read("curve", this.rope.curve)).ordinal());
        this.style.setValue(RopeStyle.at(this.read("style", this.rope.style)).ordinal());
        this.blendTicks.setValue(this.rope.blendTicks.get());
        this.offsetX.setValue(this.read("offset_x", this.rope.offsetX));
        this.offsetY.setValue(this.read("offset_y", this.rope.offsetY));
        this.offsetZ.setValue(this.read("offset_z", this.rope.offsetZ));
        this.pointX.setValue(this.read("point_x", this.rope.pointX));
        this.pointY.setValue(this.read("point_y", this.rope.pointY));
        this.pointZ.setValue(this.read("point_z", this.rope.pointZ));
        this.originX.setValue(this.read("origin_x", this.rope.originX));
        this.originY.setValue(this.read("origin_y", this.rope.originY));
        this.originZ.setValue(this.read("origin_z", this.rope.originZ));
        this.sag.setValue(this.read("sag", this.rope.sag));
        this.thickness.setValue(this.read("thickness", this.rope.thickness));
        this.segments.setValue(this.read("segments", this.rope.segments));
        this.relative.setValue(this.animatableSink != null
            ? this.animatableSink.readBoolean("relative", this.rope.relative.get())
            : this.rope.relative.get());
        this.syncRelative();

        this.filling = true;

        try
        {
            this.color.setColor(this.argb("color_", this.rope.colorR, this.rope.colorG, this.rope.colorB, this.rope.colorA));
            this.color2.setColor(this.argb("color2_", this.rope.color2R, this.rope.color2G, this.rope.color2B, this.rope.color2A));
        }
        finally
        {
            this.filling = false;
        }

        this.rebuildReplayRows();
    }

    /** One of the keyed numbers of a rope. */
    protected interface Param
    {
        ValueFloat of(RopeModifier rope);
    }

    protected float read(String param, ValueFloat stored)
    {
        return this.animatableSink != null ? this.animatableSink.readFloat(param, stored.get()) : stored.get();
    }

    protected void write(String param, ValueFloat stored, float value)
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

    protected UITrackpad number(String param, Param value, String tip)
    {
        UITrackpad trackpad = this.keyedFloat(RopeModifier.class, param, (rope, v) -> value.of(rope).set(v));

        trackpad.tooltip(RopeLabels.tip(tip));

        return trackpad;
    }

    protected UIModifierChoiceStrip strip(String param, Param value)
    {
        UIModifierChoiceStrip strip = new UIModifierChoiceStrip((b) ->
        {
            if (this.rope != null)
            {
                this.write(param, value.of(this.rope), b.getValue());
                this.syncRelative();
            }
        });

        strip.tooltip(RopeLabels.tip(param));
        this.keyedParams(strip, param);

        return strip;
    }

    /** Only a point is measured from the form: with a replay as destination there is nothing to switch. */
    private void syncRelative()
    {
        this.relative.setEnabled(RopeDestination.at(this.read("destination_mode", this.rope.destinationMode)) == RopeDestination.POINT);
    }

    private UIModifierChoiceStrip handStrip(String param, Param value)
    {
        UIModifierChoiceStrip strip = this.strip(param, value);

        strip.option(Icons.ARROW_RIGHT, L10n.lang("bbs.ui.models.items.main"));
        strip.option(Icons.ARROW_LEFT, L10n.lang("bbs.ui.models.items.off"));

        return strip;
    }

    private UIModifierChoiceStrip anchorStrip(String param, Param value)
    {
        UIModifierChoiceStrip strip = this.strip(param, value);
        Icon[] icons = {Icons.REFRESH, Icons.MORPH, Icons.LIMB, Icons.LIST};
        IKey[] labels = {
            L10n.lang("bbs.config.editor.preview_size_mode.auto"), RopeLabels.own("anchor_vanilla"),
            RopeLabels.own("hand"), L10n.lang("bbs.ui.forms.editors.model.ik.bones")
        };

        for (int i = 0; i < icons.length; i++)
        {
            strip.option(icons[i], labels[i]);
        }

        return strip;
    }

    /** A color with its opacity, written as the four keyed channels of one of the two colors. */
    private UIColor picker(String prefix, String tip, boolean second)
    {
        UIColor picker = new UIColor((argb) -> this.writeColor(prefix, second, argb)).withAlpha();

        picker.picker.gesture(this::beginGesture, this::endGesture);
        picker.tooltip(RopeLabels.tip(tip));
        this.keyedParams(picker, prefix + "r", prefix + "g", prefix + "b", prefix + "a");

        return picker;
    }

    private void writeColor(String prefix, boolean second, int argb)
    {
        if (this.filling || this.rope == null)
        {
            return;
        }

        ValueFloat[] channels = second
            ? new ValueFloat[] {this.rope.color2R, this.rope.color2G, this.rope.color2B, this.rope.color2A}
            : new ValueFloat[] {this.rope.colorR, this.rope.colorG, this.rope.colorB, this.rope.colorA};
        float[] values = {(argb >> 16 & 255) / 255F, (argb >> 8 & 255) / 255F, (argb & 255) / 255F, (argb >>> 24) / 255F};
        String[] names = {"r", "g", "b", "a"};

        /* The four channels are one step of undo */
        this.oneStep(() ->
        {
            for (int i = 0; i < channels.length; i++)
            {
                this.write(prefix + names[i], channels[i], values[i]);
            }
        });
    }

    private int argb(String prefix, ValueFloat r, ValueFloat g, ValueFloat b, ValueFloat a)
    {
        return channel(this.read(prefix + "a", a)) << 24 | channel(this.read(prefix + "r", r)) << 16
            | channel(this.read(prefix + "g", g)) << 8 | channel(this.read(prefix + "b", b));
    }

    private static int channel(float value)
    {
        return Math.round(Math.max(0F, Math.min(1F, value)) * 255F);
    }

    protected String readText(String param, ValueString stored)
    {
        return this.animatableSink != null ? this.animatableSink.readString(param, stored.get()) : stored.get();
    }

    /** Keys a text at the playhead on a film, or stores it. */
    protected void writeText(String param, String text, ValueString stored)
    {
        if (this.animatableSink != null)
        {
            this.animatableSink.writeString(param, text);
        }
        else
        {
            stored.set(text);
        }
    }

    private void setReplay(String uid)
    {
        if (this.rope != null)
        {
            this.writeText("destination_replay", uid, this.rope.destinationReplay);

            /* On a film the bone is keyed on its own; only the stored one is put back with the replay */
            if (this.animatableSink == null)
            {
                this.rope.destinationMember.set("");
            }

            this.rebuildReplayRows();
        }
    }

    private void setMember(String path)
    {
        if (this.rope != null)
        {
            this.writeText("destination_member", path, this.rope.destinationMember);
            this.rebuildReplayRows();
        }
    }

    /** Only a film has replays, so outside one these rows are empty. */
    private void rebuildReplayRows()
    {
        Film film = ReplayChoice.filmOf(this.getContext());
        String uid = this.rope == null ? "" : this.readText("destination_replay", this.rope.destinationReplay);

        this.replayRows.removeAll();

        if (film != null && this.rope != null)
        {
            UIFilmPanel panel = ReplayChoice.panelOf(this.getContext());

            this.replayPicker.set(film, uid, panel == null ? null : panel.replayEditor.getReplay());
            this.replayPicker.tooltip(RopeLabels.tip("replay"));
            this.replayRows.add(this.replayPicker);

            Replay target = uid.isEmpty() ? null : ReplayChoice.find(film, uid);

            if (target != null)
            {
                this.memberSelector.set(target.form.get(), this.readText("destination_member", this.rope.destinationMember));
                this.replayRows.add(this.memberSelector);
            }
        }

        this.relayoutInspector();
    }
}
