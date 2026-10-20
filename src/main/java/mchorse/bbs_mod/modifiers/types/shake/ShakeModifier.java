package mchorse.bbs_mod.modifiers.types.shake;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.effects.IChannelModifier;
import mchorse.bbs_mod.modifiers.effects.IPoseModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.PoseTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
import mchorse.bbs_mod.modifiers.runtime.ModifierClipOverlay;
import mchorse.bbs_mod.modifiers.runtime.ModifierContext;
import mchorse.bbs_mod.modifiers.runtime.ModifierReplayOverlay;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/**
 * DATA modifier: procedural oscillation on selected transform components
 * (form root or limb pose), gated by {@link #componentMask}.
 */
public class ShakeModifier extends Modifier implements IPoseModifier, IChannelModifier
{
    /** Stub channel until a shared transform layout is defined. */
    public static final int DELTA_AMOUNT = 0;
    public static final int DELTA_SPEED = 1;
    public static final int DELTA_COMPONENT_COUNT = 2;

    public final ValueFloat amount = new ValueFloat("amount", 0F);
    public final ValueFloat speed = new ValueFloat("speed", 1F);
    /** Additive wave offset (radians-ish); default 0 matches pre-phase motion. */
    public final ValueFloat phase = new ValueFloat("phase", 0F);

    public ShakeModifier()
    {
        this.componentMask.setSelected(ModifierTransformComponent.SHAKE_DEFAULT_IDS);
        this.add(this.amount);
        this.add(this.speed);
        this.add(this.phase);
    }

    @Override
    public void applyPose(PoseTarget target, ModifierEnv env)
    {
        ShakePoseApplier.apply(this, target, env);
    }

    @Override
    public void overlayFormProperties(Form form, ModifierEnv env)
    {
        ModifierReplayOverlay.applyShakeProperties(this, form, env);
    }

    @Override
    public double replayTrackDelta(String trackId, ModifierEnv env)
    {
        return ModifierReplayOverlay.shakeTrackDelta(this, trackId, env);
    }

    @Override
    public double clipTrackDelta(String clipUid, String trackId, ModifierEnv env)
    {
        return ModifierClipOverlay.shakeClipDelta(this, clipUid, trackId, env);
    }

    @Override
    public Link getType()
    {
        return ShakeModifierType.ID;
    }

    @Override
    public void evaluate(ModifierContext context)
    {
        if (context.getComponentCount() < DELTA_COMPONENT_COUNT)
        {
            return;
        }

        context.addDelta(DELTA_AMOUNT, this.amount.get());
        context.addDelta(DELTA_SPEED, this.speed.get());
    }
}
