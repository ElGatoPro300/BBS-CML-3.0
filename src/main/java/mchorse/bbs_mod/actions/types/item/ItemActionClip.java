package mchorse.bbs_mod.actions.types.item;

import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.actions.types.ActionClip;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.mc.ValueItemStack;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;

public abstract class ItemActionClip extends ActionClip
{
    public final ValueItemStack itemStack = new ValueItemStack("stack");
    public final ValueBoolean hand = new ValueBoolean("hand", true);
    public final ValueBoolean creative = new ValueBoolean("creative", false);
    public final ValueBoolean capturedProjectiles = new ValueBoolean("captured_projectiles", false);

    public ItemActionClip()
    {
        super();

        this.add(this.itemStack);
        this.add(this.hand);
        this.add(this.creative);
        this.add(this.capturedProjectiles);
    }

    @Override
    protected void applyPositionRotation(SuperFakePlayer player, Replay replay, int tick)
    {
        super.applyPositionRotation(player, replay, tick);
        player.getAbilities().creativeMode = this.creative.get();
    }
}
