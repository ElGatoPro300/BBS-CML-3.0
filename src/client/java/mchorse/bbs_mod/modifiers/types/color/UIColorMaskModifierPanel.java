package mchorse.bbs_mod.modifiers.types.color;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.color.ColorMaskModifier;
import mchorse.bbs_mod.modifiers.color.ColorMaskModifierTargets;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskComposer;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskOp;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskShape;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskSpace;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.client.ModifierClientDescriptors;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;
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
    public final UICirculate shape;
    public final UICirculate space;
    public final UICirculate op;
    public final UITrackpad[] position = new UITrackpad[3];
    public final UITrackpad[] rotation = new UITrackpad[3];
    public final UITrackpad[] size = new UITrackpad[3];
    public final UITrackpad softness;
    public final UITrackpad strength;
    public final UIToggle invert;
    public final UIToggle anchorBottom;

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
    private final UIButton pickButton = new UIButton(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_PICK, (b) -> this.togglePick());

    public UIColorMaskModifierPanel()
    {
        super(ColorMaskModifier.class);

        this.shape = this.choice(
            (m, i) -> m.shape.set(ColorMaskShape.values()[i].id),
            UIKeys.MODEL_COLOR_MASK_BOX, UIKeys.MODEL_COLOR_MASK_ELLIPSOID, UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SHAPE_TRIANGLE, UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SHAPE_TEXTURE
        );
        this.space = this.choice(
            (m, i) -> m.space.set(ColorMaskSpace.values()[i].id),
            UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SPACE_FORM, UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SPACE_MODEL, UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SPACE_WORLD
        );
        this.op = this.choice(
            (m, i) -> m.op.set(ColorMaskOp.values()[i].id),
            UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_OP_UNION, UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_OP_INTERSECT, UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_OP_SUBTRACT
        );

        for (int i = 0; i < 3; i++)
        {
            String axis = String.valueOf("xyz".charAt(i));
            int index = i;

            this.position[i] = this.floatTrackpad("position_" + axis, (m, v) -> (index == 0 ? m.positionX : index == 1 ? m.positionY : m.positionZ).set(v));
            this.rotation[i] = this.floatTrackpad("rotation_" + axis, (m, v) -> (index == 0 ? m.rotationX : index == 1 ? m.rotationY : m.rotationZ).set(v));
            this.size[i] = this.floatTrackpad("size_" + axis, (m, v) -> (index == 0 ? m.sizeX : index == 1 ? m.sizeY : m.sizeZ).set(v));
            this.size[i].limit(0D, 100000D);
        }

        this.softness = this.floatTrackpad("softness", (m, v) -> m.softness.set(v));
        this.softness.limit(0D, 1D);
        this.strength = this.floatTrackpad("strength", (m, v) -> m.strength.set(v));
        this.strength.limit(0D, 1D);
        this.invert = this.boolToggle(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_VAR_INVERT, "invert", (m, v) -> m.invert.set(v));
        this.anchorBottom = this.boolToggle(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_VAR_ANCHOR_BOTTOM, "anchor_bottom", (m, v) -> m.anchorBottom.set(v));

        this.mountLayout();
    }

    private UICirculate choice(BiConsumer<ColorMaskModifier, Integer> write, IKey... labels)
    {
        UICirculate circulate = new UICirculate((b) ->
        {
            if (this.color != null)
            {
                write.accept(this.color, b.getValue());
            }
        });

        for (IKey label : labels)
        {
            circulate.addLabel(label);
        }

        return circulate;
    }

    private static UIElement vector(UITrackpad[] pads)
    {
        return UI.row(4, pads[0], pads[1], pads[2]);
    }

    @Override
    protected void addTypeControls()
    {
        this.addTypeControl(UIModifierSections.section(
            "color.mask.volume", UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SECTION_VOLUME, true,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SHAPE, this.shape),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SPACE, this.space),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_POSITION, vector(this.position)),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_ROTATION, vector(this.rotation)),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SIZE, vector(this.size)),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_VAR_SOFTNESS, this.softness),
            this.anchorBottom
        ));
        /* The image of the Texture shape: reachable always, open by default only when the shape is the texture */
        this.addTypeControl(UIModifierSections.section(
            "color.mask.texture", UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SHAPE_TEXTURE, false, this.pickTexture
        ));
        this.addTypeControl(UIModifierSections.section(
            "color.mask.combine", UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SECTION_MASK, true,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_OP, this.op),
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

        float[] stored = {
            this.color.positionX.get(), this.color.positionY.get(), this.color.positionZ.get(),
            this.color.rotationX.get(), this.color.rotationY.get(), this.color.rotationZ.get(),
            this.color.sizeX.get(), this.color.sizeY.get(), this.color.sizeZ.get()
        };

        for (int i = 0; i < 3; i++)
        {
            String axis = String.valueOf("xyz".charAt(i));

            this.position[i].setValue(this.read("position_" + axis, stored[i]));
            this.rotation[i].setValue(this.read("rotation_" + axis, stored[3 + i]));
            this.size[i].setValue(this.read("size_" + axis, stored[6 + i]));
        }

        this.softness.setValue(this.read("softness", this.color.softness.get()));
        this.strength.setValue(this.read("strength", this.color.strength.get()));
        this.invert.setValue(this.readFlag("invert", this.color.invert.get()));
        this.anchorBottom.setValue(this.readFlag("anchor_bottom", this.color.anchorBottom.get()));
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

        for (int i = 0; i < effects.size(); i++)
        {
            Modifier effect = effects.get(i);
            IModifierClientDescriptor descriptor = ModifierClientDescriptors.INSTANCE.get(effect.getType());
            String name = descriptor == null ? effect.getType().toString() : descriptor.getDisplayName().get();
            String id = effect.instanceId.get();
            int accent = descriptor == null ? Colors.WHITE : descriptor.getMenuAccentColor();
            UIToggle toggle = new UIColorTargetToggle(
                IKey.constant((i + 1) + ". " + name), this.color.colorTargets.get().contains(id), id, accent, this.instancePick,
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

        this.targets.add(new UIText().text(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_TARGETS_HINT.format(ColorMaskComposer.MAX_MASKS)).color(Colors.setA(Colors.WHITE, 0.6F), true));
        this.relayoutInspector();
    }
}
