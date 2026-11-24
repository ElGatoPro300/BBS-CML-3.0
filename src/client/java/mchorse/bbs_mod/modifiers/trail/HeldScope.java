package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;

/**
 * Shows a live entity with what it held, wore and was doing at another game tick, for the draw of one Trail copy. The real entity is
 * not touched: its reported stacks are overridden and its recorded animation state is put back on {@link #close()}.
 */
public final class HeldScope
{
    private static final HeldScope NONE = new HeldScope(null, null, null);

    private final MCEntity entity;
    private final PlayerAnimationState recorded;
    private final PlayerAnimationState previous;

    private HeldScope(MCEntity entity, PlayerAnimationState recorded, PlayerAnimationState previous)
    {
        this.entity = entity;
        this.recorded = recorded;
        this.previous = previous;
    }

    /** @return a scope that has to be closed, also when there is nothing to show ({@code held} or the entity missing) */
    public static HeldScope open(IEntity entity, TrailLiveState.Held held)
    {
        if (held == null || !(entity instanceof MCEntity mc))
        {
            return NONE;
        }

        HeldScope scope = new HeldScope(mc, mc.getRecordedPlayerAnimationState(), mc.getPreviousPlayerAnimationState());

        mc.setEquipmentOverride(held.stacks());
        /* Both the previous and the current state are the one of that tick: the swing does not interpolate towards the present */
        mc.restorePlayerAnimation(held.animation(), held.animation());

        return scope;
    }

    public void close()
    {
        if (this.entity != null)
        {
            this.entity.setEquipmentOverride(null);
            this.entity.restorePlayerAnimation(this.recorded, this.previous);
        }
    }
}
