package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.actions.types.ActionClip;
import mchorse.bbs_mod.actions.types.SoundActionClip;
import mchorse.bbs_mod.actions.types.item.ItemActionClip;
import mchorse.bbs_mod.actions.types.item.SpawnActionClip;
import mchorse.bbs_mod.actions.types.item.UseItemActionClip;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Outcomes are committed after the operation, with their originating action first. */
final class ActionCapture
{
    final ActionClip action;
    final List<ActionClip> outcomes = new ArrayList<>();
    boolean nestedAction;
    final Set<UUID> spawns = new HashSet<>();

    ActionCapture(ActionClip action)
    {
        this.action = action;
    }

    void projectile(ActionClip outcome)
    {
        if (this.action instanceof ItemActionClip item && !(item instanceof UseItemActionClip use && use.phase.get() == UseItemActionClip.FINISH))
        {
            item.capturedProjectiles.set(true);
        }

        this.outcomes.add(outcome);
    }

    ActionClip primary()
    {
        for (ActionClip clip : this.outcomes)
        {
            if (!(clip instanceof SpawnActionClip) && !(clip instanceof SoundActionClip))
            {
                return clip;
            }
        }

        return null;
    }
}
