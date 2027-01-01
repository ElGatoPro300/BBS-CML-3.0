package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.camera.clips.hud.HotbarClip;
import mchorse.bbs_mod.camera.clips.hud.HotbarMotion;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.platform.Stacks;

import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.function.IntFunction;

/** Bounded history shared by health feedback and manually animated inventory changes. */
public final class HotbarAnimationSampler
{
    private final float tick;
    private final boolean enabled;
    private final IntFunction<MapType> source;
    private final MapType[] history = new MapType[21];

    private static IntFunction<MapType> history(HotbarClip.Frame frame, Film film)
    {
        Map<String, MapType> snapshots = new HashMap<>();
        return offset -> HotbarReplaySource.resolve(offset == 0 ? frame : new HotbarClip.Frame(frame.clip(),
            Math.max(0F, (float) Math.floor(frame.localTick()) - offset),
            Math.max(0F, (float) Math.floor(frame.filmTick()) - offset), frame.order()), film, snapshots);
    }

    public HotbarAnimationSampler(HotbarClip.Frame frame, Film film)
    {
        this(frame.filmTick(), frame.clip().vanillaAnimations.get(), history(frame, film));
    }

    public HotbarAnimationSampler(float tick, boolean enabled, IntFunction<MapType> source)
    {
        this.tick = tick;
        this.enabled = enabled;
        this.source = source;
        this.history[0] = source.apply(0);
    }

    public MapType state()
    {
        return this.history[0];
    }

    public HotbarMotion motion()
    {
        if (this.enabled)
        {
            for (int i = 0; i < 9; i++)
            {
                this.pickup("slot_" + i, "slot_bob_" + i);
            }
            this.pickup("offhand", "offhand_bob");
        }
        return HotbarMotion.sample(this.tick, this.enabled, this::previous);
    }

    private MapType previous(int offset)
    {
        if (this.history[offset] == null)
        {
            this.history[offset] = this.source.apply(offset);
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
                if (old.isEmpty() || Stacks.same(stack, old) && stack.getCount() > old.getCount())
                {
                    current.putDouble(pulseKey, 6D - offset);
                }
                break;
            }
        }
    }
}
