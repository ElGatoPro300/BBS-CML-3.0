package mchorse.bbs_mod.modifiers.formula;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.effects.IChannelModifier;
import mchorse.bbs_mod.modifiers.effects.IPoseModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.PoseTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;

/**
 * A modifier that has a value for each axis at a tick, and adds it to its targets or sets them to it: the same scopes, component
 * mask, targets and replay bindings as the Shake. A subclass says where the value comes from.
 */
public abstract class AxisModifier extends Modifier implements IPoseModifier, IChannelModifier
{
    protected AxisModifier()
    {
        this.componentMask.setSelected(ModifierTransformComponent.SHAKE_DEFAULT_IDS);
    }

    /** What the modifier does with its value: adds it, or mixes the base toward it. */
    public abstract FormulaPoseApplier.Operation operation();

    /** The value at the tick of {@code env}. It is asked once per target, and the result for as many axes as needed. */
    public abstract FormulaMath.Values evaluation(ModifierEnv env);

    @Override
    public void applyPose(PoseTarget target, ModifierEnv env)
    {
        FormulaPoseApplier.apply(this, this.operation(), target, env);
    }

    @Override
    public void overlayFormProperties(Form form, ModifierEnv env)
    {
        FormulaBindingApplier.applyProperties(this, this.operation(), form, env);
    }

    @Override
    public double applyReplayTrack(String trackId, double value, ModifierEnv env)
    {
        return FormulaChannelApplier.applyReplayTrack(this, trackId, value, env);
    }

    @Override
    public double applyClipTrack(String clipUid, String trackId, double value, ModifierEnv env)
    {
        return FormulaChannelApplier.applyClipTrack(this, clipUid, trackId, value, env);
    }
}
