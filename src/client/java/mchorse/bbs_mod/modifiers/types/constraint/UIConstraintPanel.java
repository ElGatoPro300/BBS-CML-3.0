package mchorse.bbs_mod.modifiers.types.constraint;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.constraint.ConstraintModifier;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.framework.elements.UIElement;

import java.util.function.BiConsumer;
import java.util.function.BiFunction;

/** What the inspectors of the constraints share: how the target is chosen, and how their values are read. */
public abstract class UIConstraintPanel <T extends UIConstraintTarget> extends UIModifierPanel
{
    protected final T target;

    private ConstraintModifier constraint;

    /** @param target makes the picker of the target, from who it tells and from what it calls when it takes another height */
    protected UIConstraintPanel(BiFunction<BiConsumer<String, String>, Runnable, T> target)
    {
        this.target = target.apply(this::choose, this::relayoutInspector);
        this.keyedParams(this.target.getReplayPicker(), ConstraintModifier.TARGET_REPLAY);
        this.keyedParams(this.target.getMemberElement(), ConstraintModifier.TARGET_MEMBER);
    }

    /** Puts everything in its place once the widgets are made. */
    protected final void mountConstraint()
    {
        this.mountLayout();
        this.enabled.tooltip(ConstraintLabels.common("tip.enabled"));
        this.envelope.tooltip(ConstraintLabels.common("tip.influence"));
    }

    @Override
    protected IKey envelopeLabel()
    {
        return ConstraintLabels.common("influence");
    }

    @Override
    public void fill(Modifier modifier)
    {
        this.constraint = modifier instanceof ConstraintModifier value ? value : null;
        super.fill(modifier);
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.constraint != null)
        {
            this.fillTarget();
        }
    }

    private void fillTarget()
    {
        this.target.set(this.constraint, this.form, this.read(this.constraint.targetReplay), this.read(this.constraint.targetMember));
    }

    /** Another target was chosen. */
    protected void onTargetChosen()
    {}

    /** The replay and the part of it are one step of undo. */
    protected final void choose(String uid, String member)
    {
        if (this.constraint == null)
        {
            return;
        }

        this.oneStep(() ->
        {
            this.write(ConstraintModifier.TARGET_REPLAY, uid, this.constraint.targetReplay);
            this.write(ConstraintModifier.TARGET_MEMBER, member, this.constraint.targetMember);
        });
        this.fillTarget();
        this.onTargetChosen();
    }

    /**
     * The place along the bone of the target is there only when that is a bone.
     *
     * @param seen whether the target is taken where it is seen: what it is by itself has no place along it
     */
    protected final void showAlong(UIElement row, UIMemberTarget target, boolean seen)
    {
        boolean shown = seen && target.isBone();

        if (row.isVisible() != shown)
        {
            row.setVisible(shown);
            this.relayoutInspector();
        }
    }

    protected final float read(String param, ValueFloat stored)
    {
        return this.animatableSink != null ? this.animatableSink.readFloat(param, stored.get()) : stored.get();
    }

    protected final boolean read(String param, boolean stored)
    {
        return this.animatableSink != null ? this.animatableSink.readBoolean(param, stored) : stored;
    }

    protected final String read(ValueString stored)
    {
        return this.animatableSink != null
            ? this.constraint.getText(this.animatableSink.getKeyContext(), this.animatableSink.getMaps(), this.animatableSink.getTick(), stored)
            : stored.get();
    }

    protected final void write(String param, float value, ValueFloat stored)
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

    protected final void write(String param, String text, ValueString stored)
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
}
