package mchorse.bbs_mod.ui.framework.elements.input;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.bend.BoneBend;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.events.UITrackpadDragEndEvent;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Vector3f;

/**
 * The angle of the joint inside a bone, in degrees, as a row of its transform. It only has the axes the bone bends around, in
 * other colors than the ones of the rotation.
 */
public final class UIBendRow extends UIElement
{
    private static final int[] COLORS = {Colors.CYAN, Colors.YELLOW, Colors.MAGENTA};

    private final UIPropTransform host;
    private final UIIcon icon;
    private final UITrackpad[] angles = new UITrackpad[3];

    /** The joint of a bone, or {@code null} when it does not bend. */
    public static BoneBend jointOf(IModel model, String bone)
    {
        ModelGroup group = model instanceof Model cubic && bone != null ? cubic.getGroup(bone) : null;

        return group == null ? null : group.joint;
    }

    public UIBendRow(UIPropTransform host)
    {
        IKey[] labels = {UIKeys.GENERAL_X, UIKeys.GENERAL_Y, UIKeys.GENERAL_Z};

        this.host = host;
        this.icon = new UIIcon(Icons.LIMB, null);
        this.icon.wh(UIConstants.CONTROL_HEIGHT, UIConstants.CONTROL_HEIGHT);
        this.icon.tooltip(UIKeys.POSE_BEND_TOOLTIP);

        for (int i = 0; i < 3; i++)
        {
            int axis = i;

            this.angles[i] = new UITrackpad((v) -> this.host.editBend((pose) -> pose.bend.setComponent(axis, v.floatValue()))).degrees().onlyNumbers();
            this.angles[i].tooltip(IKey.constant("%s (%s)").format(UIKeys.POSE_BEND, labels[i]));
            this.angles[i].textbox.setColor(COLORS[i]);
            this.angles[i].getEvents().register(UITrackpadDragEndEvent.class, (e) -> this.host.endGesture());
        }

        this.row(2).height(UIConstants.CONTROL_HEIGHT);
        this.setVisible(false);
        this.context((menu) ->
        {
            menu.action(Icons.CLOSE, UIKeys.TRANSFORMS_CONTEXT_RESET_BEND, () -> this.set(new Vector3f()));
            menu.action(Icons.REFRESH, UIKeys.TRANSFORMS_CONTEXT_INVERT_BEND, this::invert);
        });
    }

    /** @return whether the row has other fields than before */
    boolean setJoint(BoneBend joint)
    {
        boolean changed = false;

        for (int i = 0; i < 3; i++)
        {
            boolean enabled = joint != null && joint.isEnabled(i);

            changed |= enabled != this.angles[i].hasParent();
        }

        if (!changed)
        {
            return false;
        }

        this.removeAll();
        this.add(this.icon);

        for (int i = 0; i < 3; i++)
        {
            if (joint != null && joint.isEnabled(i))
            {
                this.add(this.angles[i]);
            }
        }

        return true;
    }

    boolean hasAngles()
    {
        for (UITrackpad angle : this.angles)
        {
            if (angle.hasParent())
            {
                return true;
            }
        }

        return false;
    }

    boolean isDragging()
    {
        return this.angles[0].isDragging() || this.angles[1].isDragging() || this.angles[2].isDragging();
    }

    void fill(Transform transform)
    {
        for (int i = 0; i < 3; i++)
        {
            this.angles[i].setValue(transform instanceof PoseTransform pose ? pose.bend.get(i) : 0F);
        }
    }

    Vector3f get()
    {
        return new Vector3f((float) this.angles[0].value, (float) this.angles[1].value, (float) this.angles[2].value);
    }

    /** Sets the angles of the axes the bone has; the others keep what the pose has for them. */
    void set(Vector3f bend)
    {
        if (!this.hasAngles())
        {
            return;
        }

        this.host.editBend((pose) ->
        {
            for (int i = 0; i < 3; i++)
            {
                if (this.angles[i].hasParent())
                {
                    pose.bend.setComponent(i, bend.get(i));
                }
            }
        });
        this.host.refillTransform();
    }

    void invert()
    {
        this.set(this.get().negate());
    }
}
