package mchorse.bbs_mod.modifiers.types.color;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.color.ColorLimitOverflow;
import mchorse.bbs_mod.modifiers.color.ColorLimits;
import mchorse.bbs_mod.modifiers.color.ColorMaskModifier;
import mchorse.bbs_mod.modifiers.color.ColorMaskModifierTargets;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskOp;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskShape;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskSpace;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.client.ModifierClientDescriptors;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierChoiceStrip;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * Inspector of {@link ColorMaskModifier}: the shape and where it stands, how it combines with the masks before it, and
 * the colour effects of the stack it applies to.
 */
public class UIColorMaskModifierPanel extends UIColorModifierPanel<ColorMaskModifier>
{
    public final UIModifierChoiceStrip shape;
    public final UIModifierChoiceStrip space;
    public final UIModifierChoiceStrip op;
    public final UIToggle particleVertex;
    public final UIColorMaskTransform transform;
    public final UITrackpad softness;
    public final UITrackpad strength;
    public final UIToggle invert;
    public final UIToggle anchorBottom;
    public final UIToggle replayRotation;

    private final UIElement targets = UI.column(2);
    private final UIButton pickTexture = new UIButton(UIKeys.FORMS_EDITORS_BILLBOARD_PICK_TEXTURE, (b) ->
    {
        if (this.color != null)
        {
            Link current = this.animatableSink != null ? this.animatableSink.readLink(ColorMaskModifier.TEXTURE, this.color.texture.get()) : this.color.texture.get();

            UITexturePicker.open(b.getContext(), current, (link) ->
            {
                /* In a film or a state the image is keyed at the playhead; in the form editor it is the stored one */
                if (this.animatableSink != null)
                {
                    this.animatableSink.writeLink(ColorMaskModifier.TEXTURE, link);
                }
                else
                {
                    this.color.texture.set(link);
                }
            });
        }
    });
    private final UIButton replayButton = new UIButton(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_REPLAY_NONE, (b) -> this.pickReplay());
    private final UIElement replayBox = UI.column(2);
    private final UIElement replayRow = UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SPACE_REPLAY, this.replayButton);
    private final UIElement textureRow = new UIElement().h(20);
    private final UIButton pickButton = new UIButton(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_PICK, (b) -> this.togglePick());

    public UIColorMaskModifierPanel()
    {
        super(ColorMaskModifier.class);

        this.shape = this.choice(
            (m, i) -> m.shape.set(ColorMaskShape.values()[i].id),
            new Icon[] {Icons.SQUARE, Icons.SPHERE, Icons.TRIANGLE, Icons.IMAGE},
            UIKeys.MODEL_COLOR_MASK_BOX, UIKeys.MODEL_COLOR_MASK_ELLIPSOID, UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SHAPE_TRIANGLE, UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SHAPE_TEXTURE
        );
        this.space = new UIModifierChoiceStrip((b) ->
        {
            if (this.color == null)
            {
                return;
            }

            int index = b.getValue();

            /* A replay is a thing of a film: elsewhere the space is not offered, and the choice goes on to the first one */
            if (ColorMaskSpace.values()[index] == ColorMaskSpace.REPLAY && ReplayChoice.filmOf(this.getContext()) == null)
            {
                index = 0;

                b.setValue(index);
            }

            this.color.space.set(ColorMaskSpace.values()[index].id);
            this.updateReplayControls();
        });

        this.space.option(Icons.MORPH, UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SPACE_FORM);
        this.space.option(Icons.SPACE_LOCAL, UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SPACE_MODEL);
        this.space.option(Icons.SPACE_GLOBAL, UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SPACE_WORLD);
        this.space.option(Icons.FILM, UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SPACE_REPLAY);

        this.op = this.choice(
            (m, i) -> m.op.set(ColorMaskOp.values()[i].id),
            new Icon[] {Icons.ADD, Icons.FILTER, Icons.REMOVE},
            UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_OP_UNION, UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_OP_INTERSECT, UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_OP_SUBTRACT
        );

        this.particleVertex = this.boolToggle(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_VAR_PARTICLE_VERTEX, "particle_vertex", (m, v) -> m.particleVertex.set(v));
        this.particleVertex.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_PARTICLE_MODE_TIP);

        this.transform = new UIColorMaskTransform(this::writeVolume);

        UITrackpad[] pads = {
            this.transform.tx, this.transform.ty, this.transform.tz, this.transform.sx, this.transform.sy, this.transform.sz,
            this.transform.rx, this.transform.ry, this.transform.rz, this.transform.px, this.transform.py, this.transform.pz};
        String[] kinds = {"position", "size", "rotation", "pivot"};
        String[] axes = {"x", "y", "z"};

        for (int i = 0; i < pads.length; i++)
        {
            UITrackpad pad = pads[i];

            this.wireAnimatableTrackpad(pad, kinds[i / 3] + "_" + axes[i % 3]);

            /* With the three sizes moving together a number overwrites the variables, as the other axes would be written too */
            if (i / 3 == 1)
            {
                pad.expressionBypass(this.transform::isUniform);
            }
        }

        this.softness = this.floatTrackpad("softness", (m, v) -> m.softness.set(v));
        this.softness.limit(0D, 1D);
        this.strength = this.floatTrackpad("strength", (m, v) -> m.strength.set(v));
        this.strength.limit(0D, 1D);
        this.invert = this.boolToggle(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_VAR_INVERT, "invert", (m, v) -> m.invert.set(v));
        this.anchorBottom = this.boolToggle(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_VAR_ANCHOR_BOTTOM, "anchor_bottom", (m, v) -> m.anchorBottom.set(v));
        this.replayRotation = this.boolToggle(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_VAR_REPLAY_ROTATION, "replay_rotation", (m, v) -> m.replayRotation.set(v));

        /* The X takes the image off: the stored image is cleared, a keyed one loses its key or becomes a key with no image */
        UIIcon clearTexture = new UIIcon(Icons.CLOSE, (b) ->
        {
            if (this.color == null)
            {
                return;
            }

            if (this.animatableSink != null)
            {
                this.animatableSink.clearLink(ColorMaskModifier.TEXTURE);
            }
            else
            {
                this.color.texture.set(null);
            }
        });

        clearTexture.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_CLEAR_TEXTURE);
        this.pickTexture.relative(this.textureRow).xy(0, 0).w(1F, -22).h(20);
        clearTexture.relative(this.textureRow).x(1F, -20).y(0).wh(20, 20);
        this.textureRow.add(this.pickTexture, clearTexture);

        /* A tip on every option */
        this.shape.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("mask.shape"));
        this.space.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("mask.space"));
        this.op.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("mask.op"));
        this.softness.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("mask.softness"));
        this.strength.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("mask.strength"));
        this.invert.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("mask.invert"));
        this.anchorBottom.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("mask.anchor_bottom"));
        this.replayRotation.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("mask.replay_rotation"));
        this.pickTexture.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("mask.texture"));
        this.replayButton.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("mask.replay"));
        this.pickButton.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("mask.pick"));

        this.mountLayout();
    }

    /** A strip of options: one icon per label, in the order of the values. */
    private UIModifierChoiceStrip choice(BiConsumer<ColorMaskModifier, Integer> write, Icon[] icons, IKey... labels)
    {
        UIModifierChoiceStrip circulate = new UIModifierChoiceStrip((b) ->
        {
            if (this.color != null)
            {
                write.accept(this.color, b.getValue());
            }
        });

        for (int i = 0; i < labels.length; i++)
        {
            circulate.option(icons[i], labels[i]);
        }

        return circulate;
    }

    /** Keys a number of the volume at the playhead in a film or a state, or stores it in the form editor. */
    private void writeVolume(String param, Float value)
    {
        if (this.color == null)
        {
            return;
        }

        if (this.animatableSink != null)
        {
            /* A number written to a parameter replaces the expression it had: the keys it was ignoring are back */
            this.animatableSink.writeExpression(param, "");
            this.animatableSink.writeFloat(param, value);

            return;
        }

        switch (param)
        {
            case "position_x" -> this.color.positionX.set(value);
            case "position_y" -> this.color.positionY.set(value);
            case "position_z" -> this.color.positionZ.set(value);
            case "rotation_x" -> this.color.rotationX.set(value);
            case "rotation_y" -> this.color.rotationY.set(value);
            case "rotation_z" -> this.color.rotationZ.set(value);
            case "size_x" -> this.color.sizeX.set(value);
            case "size_y" -> this.color.sizeY.set(value);
            case "size_z" -> this.color.sizeZ.set(value);
            case "pivot_x" -> this.color.pivotX.set(value);
            case "pivot_y" -> this.color.pivotY.set(value);
            default -> this.color.pivotZ.set(value);
        }
    }

    @Override
    protected void addTypeControls()
    {
        this.addTypeControl(UIModifierSections.section(
            "color.mask.volume", UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SECTION_VOLUME, true,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SHAPE, this.shape),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SPACE, this.space),
            this.replayBox,
            this.transform,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_VAR_SOFTNESS, this.softness),
            this.anchorBottom
        ));
        /* The image of the Texture shape: reachable always, open by default only when the shape is the texture */
        this.addTypeControl(UIModifierSections.section(
            "color.mask.texture", UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SHAPE_TEXTURE, false, this.textureRow
        ));
        this.addTypeControl(UIModifierSections.section(
            "color.mask.combine", UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SECTION_MASK, true,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_OP, this.op),
            this.particleVertex,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_VAR_STRENGTH, this.strength),
            this.invert
        ));
        this.addTypeControl(UIModifierSections.section(
            "color.mask.targets", UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SECTION_TARGETS, true, this.targets
        ));
    }

    @Override
    public void fill(Modifier modifier)
    {
        /* Another modifier or another mask: the mode that was running belongs to the previous one */
        if (this.instancePick != null)
        {
            this.instancePick.cancel();
        }

        super.fill(modifier);
    }

    @Override
    public void removeFromParent()
    {
        if (this.instancePick != null)
        {
            this.instancePick.cancel();
        }

        super.removeFromParent();
    }

    /** Lists the replays of the film to choose the one the mask follows. */
    private void pickReplay()
    {
        if (this.color == null)
        {
            return;
        }

        ReplayChoice.open(this.getContext(), ReplayChoice.filmOf(this.getContext()), (uid) ->
        {
            /* In a film the replay is keyed at the playhead, so it can change over the film; elsewhere it is the stored one */
            if (this.animatableSink != null)
            {
                this.animatableSink.writeString(ColorMaskModifier.REPLAY, uid);
            }
            else
            {
                this.color.replay.set(uid);
            }

            this.updateReplayControls();
        });
    }

    /**
     * Shows the replay controls only for a mask in the Replay space, and says why it is off when it is: it needs a film, a replay chosen, and
     * that replay still in the film.
     */
    private void updateReplayControls()
    {
        boolean shown = this.color != null && ColorMaskSpace.fromId(this.color.space.get()) == ColorMaskSpace.REPLAY;

        /* Nothing to rebuild or measure again for a mask that is not in the Replay space and had no controls */
        if (!shown && this.replayBox.getChildren().isEmpty())
        {
            return;
        }

        this.replayBox.removeAll();

        if (!shown)
        {
            this.relayoutInspectorKeepingScroll();

            return;
        }

        Film film = ReplayChoice.filmOf(this.getContext());
        String uid = this.animatableSink != null ? this.animatableSink.readString(ColorMaskModifier.REPLAY, this.color.replay.get()) : this.color.replay.get();
        IKey notice = film == null ? UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_REPLAY_NOTICE_NO_FILM
            : uid.isEmpty() ? UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_REPLAY_NOTICE_NONE
            : ReplayChoice.find(film, uid) == null ? UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_REPLAY_NOTICE_MISSING : null;

        this.replayButton.label = ReplayChoice.label(film, uid);

        if (notice != null)
        {
            this.replayBox.add(new UIText().text(notice).color(Colors.ORANGE, true));
        }

        this.replayBox.add(this.replayRow, this.replayRotation);
        this.relayoutInspectorKeepingScroll();
    }

    /** Starts the mode in which the colour effects are clicked on the timeline, or leaves it. */
    private void togglePick()
    {
        if (this.instancePick == null || this.color == null)
        {
            return;
        }

        if (this.instancePick.isActive())
        {
            this.instancePick.cancel();

            return;
        }

        this.instancePick.begin(
            (id) -> this.candidate(id) != null,
            (id) ->
            {
                this.toggleTarget(id);
                this.rebuildTargets();
            },
            () -> this.pickButton.label = UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_PICK
        );
        this.pickButton.label = UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_PICK_DONE;
    }

    private Modifier candidate(String instanceId)
    {
        for (Modifier effect : ColorMaskModifierTargets.candidates(this.hostModifiers()))
        {
            if (effect.instanceId.get().equals(instanceId))
            {
                return effect;
            }
        }

        return null;
    }

    private void toggleTarget(String id)
    {
        Set<String> next = new HashSet<>(this.color.colorTargets.get());

        if (!next.remove(id))
        {
            next.add(id);
        }

        this.color.colorTargets.set(next);
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.color == null)
        {
            return;
        }

        this.shape.setValue(ColorMaskShape.fromId(this.color.shape.get()).ordinal());
        this.space.setValue(ColorMaskSpace.fromId(this.color.space.get()).ordinal());
        this.op.setValue(ColorMaskOp.fromId(this.color.op.get()).ordinal());
        this.particleVertex.setValue(this.readFlag("particle_vertex", this.color.particleVertex.get()));

        this.transform.fillT(this.read("position_x", this.color.positionX.get()), this.read("position_y", this.color.positionY.get()), this.read("position_z", this.color.positionZ.get()));
        this.transform.fillR(this.read("rotation_x", this.color.rotationX.get()), this.read("rotation_y", this.color.rotationY.get()), this.read("rotation_z", this.color.rotationZ.get()));
        this.transform.fillS(this.read("size_x", this.color.sizeX.get()), this.read("size_y", this.color.sizeY.get()), this.read("size_z", this.color.sizeZ.get()));
        this.transform.fillP(this.read("pivot_x", this.color.pivotX.get()), this.read("pivot_y", this.color.pivotY.get()), this.read("pivot_z", this.color.pivotZ.get()));

        this.softness.setValue(this.read("softness", this.color.softness.get()));
        this.strength.setValue(this.read("strength", this.color.strength.get()));
        this.invert.setValue(this.readFlag("invert", this.color.invert.get()));
        this.anchorBottom.setValue(this.readFlag("anchor_bottom", this.color.anchorBottom.get()));
        this.replayRotation.setValue(this.readFlag("replay_rotation", this.color.replayRotation.get()));
        this.updateReplayControls();
        this.rebuildTargets();
    }

    /** One toggle for every colour effect of the host stack that a mask may point at. */
    private void rebuildTargets()
    {
        this.targets.removeAll();

        /* Only a timeline has tracks to click */
        if (this.instancePick != null)
        {
            this.targets.add(this.pickButton);
        }

        List<Modifier> effects = ColorMaskModifierTargets.candidates(this.hostModifiers());

        if (effects.isEmpty())
        {
            this.targets.add(new UIText().text(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_TARGETS_EMPTY).color(Colors.setA(Colors.WHITE, 0.6F), true));
        }

        ColorLimits limits = BBSShaders.getColorLimits();
        Set<String> beyondEffects = ColorLimitOverflow.effectsBeyond(this.hostModifiers(), limits.shaderEffects());

        for (int i = 0; i < effects.size(); i++)
        {
            Modifier effect = effects.get(i);
            IModifierClientDescriptor descriptor = ModifierClientDescriptors.INSTANCE.get(effect.getType());
            String name = descriptor == null ? effect.getType().toString() : descriptor.getDisplayName().get();
            String id = effect.instanceId.get();
            int accent = descriptor == null ? Colors.WHITE : descriptor.getMenuAccentColor();
            /* What the shader leaves out is said on the row: the effect itself, or this mask for that effect */
            IKey beyond = null;

            if (beyondEffects.contains(id))
            {
                beyond = UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_TARGETS_BEYOND_EFFECTS.format(limits.shaderEffects());
            }
            else if (ColorLimitOverflow.maskBeyond(this.hostModifiers(), this.color, id, limits.masksPerEffect()))
            {
                beyond = UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_TARGETS_BEYOND_MASKS.format(limits.masksPerEffect());
            }

            UIToggle toggle = new UIColorTargetToggle(
                IKey.constant((i + 1) + ". " + name), this.color.colorTargets.get().contains(id), id, accent, this.instancePick, beyond,
                (b) ->
                {
                    if (b.getValue() != this.color.colorTargets.get().contains(id))
                    {
                        this.toggleTarget(id);
                    }
                }
            );

            this.targets.add(toggle);
        }

        this.targets.add(new UIText().text(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_TARGETS_HINT.format(BBSShaders.getColorLimits().masksPerEffect())).color(Colors.setA(Colors.WHITE, 0.6F), true));
        this.relayoutInspectorKeepingScroll();
    }
}
