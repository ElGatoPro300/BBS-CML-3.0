package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.camera.clips.hud.HotbarClip;
import mchorse.bbs_mod.camera.clips.hud.HotbarMotion;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;

import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;

/** Bounded history shared by health feedback and manually animated inventory changes. */
public final class HotbarAnimationSampler
{
    private final HotbarClip.Frame frame;
    private final Film film;
    private final Map<String, MapType> snapshots = new HashMap<>();
    private final MapType[] history = new MapType[21];

    public HotbarAnimationSampler(HotbarClip.Frame frame, Film film)
    {
        this.frame = frame;
        this.film = film;
        this.history[0] = HotbarReplaySource.resolve(frame, film, this.snapshots);
    }

    public MapType state()
    {
        return this.history[0];
    }

    public HotbarMotion motion()
    {
        boolean enabled = this.frame.clip().vanillaAnimations.get();
        if (enabled)
        {
            for (int i = 0; i < 9; i++)
            {
                this.pickup("slot_" + i, "slot_bob_" + i);
            }
            this.pickup("offhand", "offhand_bob");
        }
        return HotbarMotion.sample(this.frame.filmTick(), enabled, this::previous);
    }

    private MapType previous(int offset)
    {
        if (this.history[offset] == null)
        {
            this.history[offset] = HotbarReplaySource.resolve(new HotbarClip.Frame(this.frame.clip(),
                Math.max(0F, (float) Math.floor(this.frame.localTick()) - offset),
                Math.max(0F, (float) Math.floor(this.frame.filmTick()) - offset), this.frame.order()), this.film, this.snapshots);
        }
        return this.history[offset];
    }

    private void pickup(String itemKey, String pulseKey)
    {
        MapType current = this.state();
        if (current.has(pulseKey) || current.getString(itemKey).isEmpty())
        {
            return;
        }
        String item = current.getString(itemKey);
        for (int offset = 1; offset <= 5; offset++)
        {
            String before = this.previous(offset).getString(itemKey);
            if (!item.equals(before))
            {
                ItemStack stack = HotbarClientItems.decode(item);
                ItemStack old = HotbarClientItems.decode(before);
                if (old.isEmpty() || ItemStack.isSameItemSameComponents(stack, old) && stack.getCount() > old.getCount())
                {
                    current.putDouble(pulseKey, 6D - offset);
                }
                break;
            }
        }
    }
}
