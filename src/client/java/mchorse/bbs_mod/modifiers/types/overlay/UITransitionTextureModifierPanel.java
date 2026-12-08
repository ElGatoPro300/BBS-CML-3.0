package mchorse.bbs_mod.modifiers.types.overlay;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.overlay.TransitionTextureMode;
import mchorse.bbs_mod.modifiers.overlay.TransitionTextureModifier;
import mchorse.bbs_mod.modifiers.overlay.TransitionTextureVariables;
import mchorse.bbs_mod.modifiers.types.color.ReplayChoice;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierAxisFields;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierModeRows;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierChoiceStrip;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UITextureTweenOrigin3DPicker;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenMode;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenStyle;
import mchorse.bbs_mod.utils.keyframes.texture.TextureWaveShape;

import java.util.function.BiConsumer;
import java.util.function.Function;

/** Inspector of {@link TransitionTextureModifier}: how the transition goes, and what a Texture Overlay has. */
public class UITransitionTextureModifierPanel extends UIOverlayTextureModifierPanel
{
    private final UIModifierChoiceStrip mode;
    private final UIToggle reverse;
    private final UITrackpad blockSize;
    private final UIToggle flash;
    private final UIColor flashColor;
    private final UIToggle pbrGlow;
    private final UITrackpad pbrGlowStrength;
    private final UICirculate pbrFormat;
    private final UIToggle replace;
    private final UITrackpad originX;
    private final UITrackpad originY;
    private final UITrackpad originZ;
    private final UIButton pickOrigin;
    private final UITrackpad edgeHardness;
    private final UITrackpad flashHardness;
    private final UITrackpad flashWidth;
    private final UIModifierChoiceStrip waveShape;
    private final UIButton poseCapture;
    private final UIButton poseRest;
    private final UIModifierChoiceStrip originSource;
    private final UIButton originReplay;
    private UISection originSection;
    private UIElement blockSizeRow;
    private UIElement edgeHardnessRow;
    private UIElement waveShapeRow;
    private final UIButton pickWaveTexture;
    private final UIElement waveTextureRow;
    private final UIModifierChoiceStrip waveDepth;
    private final UITrackpad waveRotation;
    private final UITrackpad waveWidth;
    private final UITrackpad waveHeight;
    private UISection waveTextureSection;
    private UIElement flashHardnessRow;
    private UIElement flashWidthRow;
    private UIElement flashColorRow;
    private final ModifierModeRows modeRows = new ModifierModeRows();
    private boolean replayShown;
    private boolean replayMissing;

    /* The picker reports the color it is shown too, which is not a change */
    private boolean showingColor;

    public UITransitionTextureModifierPanel()
    {
        super(false);

        this.mode = this.strip("mode", TransitionTextureMode.OPTIONS.toArray(String[]::new),
            new Icon[] {Icons.DISABLED, Icons.COLOR, Icons.CHECKBOARD, Icons.PARTICLE}, (m) -> m.mode);
        this.reverse = this.toggle("reverse", (m, v) -> m.reverse.set(v));
        this.blockSize = this.trackpad("block_size", (m) -> m.blockSize);
        this.blockSize.integer().limit(1D, 64D).values(1D, 1D, 4D);
        this.flash = this.toggle("flash", (m, v) -> m.flash.set(v));
        this.flashColor = new UIColor(this::writeColor);
        this.flashColor.picker.gesture(this::beginGesture, this::endGesture);
        this.flashColor.direction(Direction.LEFT);
        this.flashColor.tooltip(description("flash_color"));
        this.pbrGlow = this.toggle("pbr_glow", (m, v) -> m.pbrGlow.set(v));
        this.pbrGlowStrength = this.trackpad("pbr_glow_strength", (m) -> m.pbrGlowStrength);
        this.pbrGlowStrength.limit(0D, 2D).values(0.05D, 0.01D, 0.1D);
        this.pbrFormat = this.choice("pbr_format", TransitionTextureVariables.PBR_FORMATS.toArray(String[]::new), (m) -> m.pbrFormat);
        this.replace = this.toggle("replace", (m, v) -> m.replace.set(v));
        this.originX = this.origin("origin_x", (m) -> m.originX);
        this.originY = this.origin("origin_y", (m) -> m.originY);
        this.originZ = this.origin("origin_z", (m) -> m.originZ);
        ModifierAxisFields.tint(this.originX, this.originY, this.originZ);
        this.pickOrigin = new UIButton(label("origin"), (b) -> this.openPicker());
        this.pickOrigin.tooltip(UIKeys.KEYFRAMES_TEXTURE_TWEEN_ORIGIN_TOOLTIP);
        this.edgeHardness = this.percent("edge_hardness", 1F, (m) -> m.edgeHardness);
        this.waveShape = this.strip("wave_shape", TransitionTextureVariables.WAVE_SHAPES.toArray(String[]::new),
            new Icon[] {Icons.SPHERE, Icons.CIRCLE, Icons.SQUARE, Icons.IMAGE}, (m) -> m.waveShape);
        this.pickWaveTexture = new UIButton(UIKeys.FORMS_EDITORS_BILLBOARD_PICK_TEXTURE, (b) -> this.pickImage());
        this.pickWaveTexture.tooltip(description("wave_texture"));
        this.waveTextureRow = imageRow(this.pickWaveTexture, this::clearImage);
        this.waveDepth = this.strip("wave_depth", TransitionTextureVariables.WAVE_DEPTHS.toArray(String[]::new),
            new Icon[] {Icons.BLOCK, Icons.SQUARE, Icons.REFRESH}, (m) -> m.waveDepth);
        this.waveRotation = this.trackpad("wave_rotation", (m) -> m.waveRotation);
        this.waveRotation.values(5D, 1D, 15D);
        this.waveWidth = this.percent("wave_width", 4F, (m) -> m.waveWidth);
        this.waveHeight = this.percent("wave_height", 4F, (m) -> m.waveHeight);
        this.flashWidth = this.percent("flash_width", TextureTweenStyle.FLASH_WIDTH_MAX, (m) -> m.flashWidth);
        this.flashHardness = this.percent("flash_hardness", 1F, (m) -> m.flashHardness);

        this.poseCapture = this.pose("pose_capture", true);
        this.poseRest = this.pose("pose_rest", false);

        this.originSource = this.strip("origin_source", new String[] {"numbers", "replay"}, new Icon[] {Icons.POINTER, Icons.FILM}, (m) -> m.originSource);
        this.originReplay = new UIButton(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_REPLAY_NONE, (b) -> this.pickReplay());
        this.originReplay.tooltip(description("origin_replay"));

        /* What the keyed controls that are not trackpads write, for the key markers of the sections */
        this.keyedParams(this.flashColor, "flash_r", "flash_g", "flash_b");
        this.keyedParams(this.originReplay, "origin_replay");
        this.keyedParams(this.pickWaveTexture, "wave_texture");

        this.mountLayout();
    }

    @Override
    protected void addTypeControls()
    {
        /* What the overlay it is has to say goes first, outside the groups */
        super.addTypeControls();

        this.blockSizeRow = UI.labelRow(label("block_size"), this.blockSize);
        this.edgeHardnessRow = UI.labelRow(label("edge_hardness"), this.edgeHardness);
        this.waveShapeRow = UI.labelRow(label("wave_shape"), this.waveShape);
        this.flashColorRow = UI.labelRow(label("flash_color"), this.flashColor);
        this.flashWidthRow = UI.labelRow(label("flash_width"), this.flashWidth);
        this.flashHardnessRow = UI.labelRow(label("flash_hardness"), this.flashHardness);
        this.addTypeControl(section("transition", true,
            UI.labelRow(label("mode"), this.mode),
            this.blockSizeRow,
            this.reverse,
            this.replace,
            this.waveShapeRow,
            this.edgeHardnessRow
        ));
        this.waveTextureSection = section("wave_texture", true,
            this.waveTextureRow,
            UI.labelRow(label("wave_depth"), this.waveDepth),
            UI.labelRow(label("wave_rotation"), this.waveRotation),
            UI.labelRow(label("wave_width"), this.waveWidth),
            UI.labelRow(label("wave_height"), this.waveHeight)
        );
        this.addTypeControl(this.waveTextureSection);
        this.addTypeControl(section("flash", false,
            this.flash,
            this.flashColorRow,
            this.flashWidthRow,
            this.flashHardnessRow,
            this.pbrGlow,
            UI.labelRow(label("pbr_glow_strength"), this.pbrGlowStrength),
            UI.labelRow(label("pbr_format"), this.pbrFormat)
        ));
        this.originSection = section("origin", true);
        this.addTypeControl(this.originSection);
        this.addTypeControl(section("layout", false, this.poseCapture, this.poseRest));
        this.rebuildOriginSection(false, false);
    }

    private static UISection section(String id, boolean expanded, UIElement... rows)
    {
        return UIModifierSections.section("transition_texture." + id, label("section." + id), expanded, rows);
    }

    /** The rows are put together again: a hidden one would keep its room in the column. */
    private void rebuildOriginSection(boolean replay, boolean missing)
    {
        this.replayShown = replay;
        this.replayMissing = missing;
        this.originSection.fields.removeAll();
        this.originSection.fields.add(UI.labelRow(label("origin_source"), this.originSource));

        if (replay)
        {
            if (missing)
            {
                this.originSection.fields.add(new UIText().text(label("origin_replay_notice")).color(Colors.ORANGE, true));
            }

            this.originSection.fields.add(this.originReplay);
        }

        /* The numbers stay with a replay too: they are used when it cannot be found */
        this.originSection.fields.add(this.pickOrigin, UI.row(this.originX, this.originY, this.originZ));
    }

    @Override
    protected void fillTypeFields()
    {
        super.fillTypeFields();

        if (!(this.modifier instanceof TransitionTextureModifier transition))
        {
            return;
        }

        /* Only a film can be looked at, at another tick */
        boolean film = this.animatableSink != null && this.animatableSink.getKeyContext() == ModifierKeyframeContext.FILM_REPLAY;

        this.poseCapture.setEnabled(film);
        this.poseRest.setEnabled(film);
        this.originSource.setValue(this.readChoice("origin_source", transition.originSource.get()));
        this.updateReplayControls(transition);
        this.mode.setValue(this.readChoice("mode", transition.mode.get()));
        this.waveShape.setValue(this.readChoice("wave_shape", transition.waveShape.get()));
        this.refreshModeRows();
        this.reverse.setValue(this.readFlag("reverse", transition.reverse.get()));
        this.blockSize.setValue(Math.round(this.read("block_size", transition.blockSize.get())));
        this.flash.setValue(this.readFlag("flash", transition.flash.get()));
        this.pbrGlow.setValue(this.readFlag("pbr_glow", transition.pbrGlow.get()));
        this.pbrGlowStrength.setValue(this.read("pbr_glow_strength", transition.pbrGlowStrength.get()));
        this.pbrFormat.setValue(this.readChoice("pbr_format", transition.pbrFormat.get()));
        this.replace.setValue(this.readFlag("replace", transition.replace.get()));
        this.originX.setValue(this.read("origin_x", transition.originX.get()));
        this.originY.setValue(this.read("origin_y", transition.originY.get()));
        this.originZ.setValue(this.read("origin_z", transition.originZ.get()));
        this.edgeHardness.setValue(Math.round(this.read("edge_hardness", transition.edgeHardness.get()) * 100F));
        this.waveDepth.setValue(this.readChoice("wave_depth", transition.waveDepth.get()));
        this.waveRotation.setValue(this.read("wave_rotation", transition.waveRotation.get()));
        this.waveWidth.setValue(Math.round(this.read("wave_width", transition.waveWidth.get()) * 100F));
        this.waveHeight.setValue(Math.round(this.read("wave_height", transition.waveHeight.get()) * 100F));
        this.flashHardness.setValue(Math.round(this.read("flash_hardness", transition.flashHardness.get()) * 100F));
        this.flashWidth.setValue(Math.round(this.read("flash_width", transition.flashWidth.get()) * 100F));

        this.showingColor = true;

        try
        {
            this.flashColor.setColor(
                channel(this.read("flash_r", transition.flashR.get())) << 16
                    | channel(this.read("flash_g", transition.flashG.get())) << 8
                    | channel(this.read("flash_b", transition.flashB.get()))
            );
        }
        finally
        {
            this.showingColor = false;
        }
    }

    /** In a film or a state the image is keyed at the playhead; in the form editor it is the stored one. */
    private void pickImage()
    {
        if (!(this.modifier instanceof TransitionTextureModifier transition))
        {
            return;
        }

        Link current = this.animatableSink != null ? this.animatableSink.readLink("wave_texture", transition.waveTexture.get()) : transition.waveTexture.get();

        UITexturePicker.open(this.getContext(), current, (link) ->
        {
            if (this.animatableSink != null)
            {
                this.animatableSink.writeLink("wave_texture", link);
            }
            else
            {
                transition.waveTexture.set(link);
            }
        });
    }

    private void clearImage()
    {
        if (!(this.modifier instanceof TransitionTextureModifier transition))
        {
            return;
        }

        if (this.animatableSink != null)
        {
            this.animatableSink.clearLink("wave_texture");
        }
        else
        {
            transition.waveTexture.set(null);
        }
    }

    private void pickReplay()
    {
        if (!(this.modifier instanceof TransitionTextureModifier transition))
        {
            return;
        }

        ReplayChoice.open(this.getContext(), ReplayChoice.filmOf(this.getContext()), (uid) ->
        {
            if (this.animatableSink != null)
            {
                this.animatableSink.writeString("origin_replay", uid);
            }
            else
            {
                transition.originReplay.set(uid);
            }

            this.updateReplayControls(transition);
        });
    }

    /** The chooser of the replay the wave starts from, only while that is the source, and why the numbers are used instead. */
    private void updateReplayControls(TransitionTextureModifier transition)
    {
        boolean shown = this.readChoice("origin_source", transition.originSource.get()) == 1;
        boolean missing = false;

        if (shown)
        {
            Film film = ReplayChoice.filmOf(this.getContext());
            String uid = this.animatableSink == null ? transition.originReplay.get() : this.animatableSink.readString("origin_replay", transition.originReplay.get());

            this.originReplay.label = ReplayChoice.label(film, uid);
            missing = ReplayChoice.find(film, uid) == null;
        }

        /* Only when they change, so a trackpad that is being dragged is left where it is */
        if (shown != this.replayShown || missing != this.replayMissing)
        {
            this.rebuildOriginSection(shown, missing);
            this.relayoutInspectorKeepingScroll();
        }
    }

    /** A button that keys the pose snapshot track at the playhead. */
    private UIButton pose(String id, boolean capture)
    {
        UIButton button = new UIButton(label(id), (b) ->
        {
            if (this.animatableSink != null)
            {
                this.animatableSink.writeBoolean("pose_snapshot", capture);
            }
        });

        button.tooltip(description(id));

        return button;
    }

    /** A choice among options, kept as the index of the option. */
    private UICirculate choice(String param, String[] options, Function<TransitionTextureModifier, ValueFloat> value)
    {
        UICirculate button = new UICirculate((b) -> this.writeChoice(param, b.getValue(), value));

        for (String option : options)
        {
            button.addLabel(label(param + "." + option));
        }

        button.tooltip(description(param));
        this.keyedParams(button, param);

        return button;
    }

    /**
     * The mode is keyed, so the rows it does not use are dimmed, never left out: the blocks are for the pixel dissolve and
     * the dissipation; reverse, replace, wave shape, edge hardness and the origin for the dissipation; the flash for any transition, and its
     * width and hardness for the two whose glow follows an edge.
     */
    private void refreshModeRows()
    {
        TransitionTextureMode mode = TransitionTextureMode.values()[Math.max(0, Math.min(this.mode.getValue(), TransitionTextureMode.values().length - 1))];
        boolean dissipation = mode == TransitionTextureMode.DISSIPATION;

        this.modeRows.dim(mode != TransitionTextureMode.PIXEL_DISSOLVE && !dissipation, this.blockSizeRow);
        this.modeRows.dim(!dissipation, this.reverse, this.replace, this.waveShapeRow, this.edgeHardnessRow, this.originSection);
        this.modeRows.dim(mode == TransitionTextureMode.OFF, this.flash, this.flashColorRow);
        this.modeRows.dim(!dissipation || this.waveShape.getValue() != TextureWaveShape.TEXTURE.ordinal(), this.waveTextureSection);
        this.modeRows.dim(mode != TransitionTextureMode.PIXEL_DISSOLVE && !dissipation, this.flashWidthRow, this.flashHardnessRow);
    }

    /** A short choice shown as icons, one per option in the same order, kept as the index of the option. */
    private UIModifierChoiceStrip strip(String param, String[] options, Icon[] icons, Function<TransitionTextureModifier, ValueFloat> value)
    {
        UIModifierChoiceStrip strip = new UIModifierChoiceStrip((b) -> this.writeChoice(param, b.getValue(), value));

        for (int i = 0; i < options.length; i++)
        {
            strip.option(icons[i], label(param + "." + options[i]));
        }

        strip.tooltip(description(param));
        this.keyedParams(strip, param);

        return strip;
    }

    private void writeChoice(String param, int index, Function<TransitionTextureModifier, ValueFloat> value)
    {
        this.writeFloat(param, index, value);

        if (param.equals("mode") || param.equals("wave_shape"))
        {
            this.refreshModeRows();
        }

        if (param.equals("origin_source") && this.modifier instanceof TransitionTextureModifier transition)
        {
            this.updateReplayControls(transition);
        }
    }

    private UITrackpad trackpad(String param, Function<TransitionTextureModifier, ValueFloat> value)
    {
        UITrackpad trackpad = new UITrackpad((v) -> this.writeFloat(param, v.floatValue(), value));

        this.wireAnimatableTrackpad(trackpad, param);
        trackpad.tooltip(description(param));

        return trackpad;
    }

    private UITrackpad origin(String param, Function<TransitionTextureModifier, ValueFloat> value)
    {
        UITrackpad trackpad = new UITrackpad((v) -> this.writeFloat(param, v.floatValue(), value));

        this.wireAnimatableTrackpad(trackpad, param);
        trackpad.limit(TextureTweenStyle.ORIGIN_MIN, TextureTweenStyle.ORIGIN_MAX).values(0.05D, 0.01D, 0.1D);
        trackpad.tooltip(label(param));

        return trackpad;
    }

    /** A share kept from 0 to {@code max} and shown in percent. */
    private UITrackpad percent(String param, float max, Function<TransitionTextureModifier, ValueFloat> value)
    {
        UITrackpad trackpad = new UITrackpad((v) -> this.writeFloat(param, v.floatValue() / 100F, value));

        trackpad.integer().limit(0D, max * 100D).values(5D, 1D, 10D);
        this.wireAnimatableTrackpad(trackpad, param);
        trackpad.tooltip(description(param));

        return trackpad;
    }

    /** The 3D helper that writes the origin: it needs the model of the form the modifier is on. */
    private void openPicker()
    {
        if (!(this.modifier instanceof TransitionTextureModifier transition))
        {
            return;
        }

        ModelForm model = this.form instanceof ModelForm found ? found : null;

        UITextureTweenOrigin3DPicker.openOverlay(
            this.getContext(),
            () -> model,
            () -> null,
            () -> new TextureTweenStyle(
                TextureTweenMode.DISSIPATION, false, 1, this.readFlag("flash", transition.flash.get()), this.flashColor.picker.color.getRGBColor(),
                false, 0F, 0F, 0F, false,
                this.read("origin_x", transition.originX.get()), this.read("origin_y", transition.originY.get()), this.read("origin_z", transition.originZ.get()), 0F, 0F, 1F, TextureWaveShape.fromIndex(this.readChoice("wave_shape", transition.waveShape.get())), null
            ),
            (picked) ->
            {
                this.oneStep(() ->
                {
                    this.writeFloat("origin_x", picked.x, (m) -> m.originX);
                    this.writeFloat("origin_y", picked.y, (m) -> m.originY);
                    this.writeFloat("origin_z", picked.z, (m) -> m.originZ);
                });
                this.fillTypeFields();
            },
            this::beginGesture,
            this::endGesture
        );
    }

    private UIToggle toggle(String param, BiConsumer<TransitionTextureModifier, Boolean> write)
    {
        UIToggle toggle = this.keyedToggle(TransitionTextureModifier.class, label(param), param, write);

        toggle.tooltip(description(param));

        return toggle;
    }

    private void writeFloat(String param, float number, Function<TransitionTextureModifier, ValueFloat> value)
    {
        if (!(this.modifier instanceof TransitionTextureModifier transition))
        {
            return;
        }

        if (this.animatableSink != null)
        {
            this.animatableSink.writeFloat(param, number);
        }
        else
        {
            value.apply(transition).set(number);
        }
    }

    private void writeColor(int rgb)
    {
        if (this.showingColor)
        {
            return;
        }

        this.oneStep(() ->
        {
            this.writeFloat("flash_r", (rgb >> 16 & 255) / 255F, (m) -> m.flashR);
            this.writeFloat("flash_g", (rgb >> 8 & 255) / 255F, (m) -> m.flashG);
            this.writeFloat("flash_b", (rgb & 255) / 255F, (m) -> m.flashB);
        });
    }

    private void beginGesture()
    {
        if (this.animatableSink != null)
        {
            this.animatableSink.beginEdit();
        }
    }

    private void endGesture()
    {
        if (this.animatableSink != null)
        {
            this.animatableSink.endEdit();
        }
    }

    /** Several keys written at once are one step of the history; inside a drag, they are part of the step of the drag. */
    private void oneStep(Runnable writes)
    {
        boolean own = this.animatableSink != null && !this.animatableSink.isEditing();

        if (own)
        {
            this.beginGesture();
        }

        try
        {
            writes.run();
        }
        finally
        {
            if (own)
            {
                this.endGesture();
            }
        }
    }

    private float read(String param, float stored)
    {
        return this.animatableSink == null ? stored : this.animatableSink.readFloat(param, stored);
    }

    private int readChoice(String param, float stored)
    {
        return this.animatableSink == null ? Math.round(stored) : this.animatableSink.readChoice(param, Math.round(stored));
    }

    private boolean readFlag(String param, boolean stored)
    {
        return this.animatableSink == null ? stored : this.animatableSink.readBoolean(param, stored);
    }

    private static int channel(float value)
    {
        return Math.round(Math.max(0F, Math.min(1F, value)) * 255F);
    }

    private static IKey label(String id)
    {
        return UIKeys.FORMS_EDITORS_MODIFIERS_TRANSITION_TEXTURE.get(id);
    }

    private static IKey description(String param)
    {
        return L10n.lang("bbs.ui.forms.editors.modifiers.var.transition_texture." + param + ".description");
    }
}
