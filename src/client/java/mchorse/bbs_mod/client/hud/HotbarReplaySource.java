package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.api.adapter.hud.HotbarReplayCapture;
import mchorse.bbs_mod.camera.clips.hud.HotbarClip;
import mchorse.bbs_mod.camera.clips.hud.HotbarContent;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Map;

/** Stateless random access: scrubbing, looping, actor playback and frame export share the same source. */
public final class HotbarReplaySource
{
    private HotbarReplaySource()
    {}

    public static MapType resolve(HotbarClip.Frame frame, Film film)
    {
        return resolve(frame, film, null);
    }

    static MapType resolve(HotbarClip.Frame frame, Film film, Map<String, MapType> snapshots)
    {
        HotbarClip clip = frame.clip();
        MapType source = clip.source.get() == 1 && film != null ? snapshot(film, clip.replayId.get(), frame.filmTick(), snapshots) : null;
        if (source != null)
        {
            source = (MapType) source.copy();
            for (String key : List.copyOf(source.keys()))
            {
                boolean item = key.startsWith("slot_") || key.startsWith("offhand") || key.equals("selected_slot") || key.equals("right_offhand");
                String itemKey = key.startsWith("slot_bob_") ? "slot_" + key.substring("slot_bob_".length())
                    : key.equals("offhand_bob") ? "offhand" : "";
                boolean animatedItem = !itemKey.isEmpty() && clip.animateContent.get() && clip.content.properties().stream()
                    .anyMatch(property -> property.getId().equals(itemKey) && !property.track.isEmpty());
                if (animatedItem || (item ? clip.overrideItems.get() : clip.overrideStats.get()))
                {
                    source.remove(key);
                }
            }
        }
        return sampleContent(clip.content, frame.localTick(), clip.animateContent.get(), source, clip, clip.getOverlayContext());
    }

    public static MapType sampleContent(HotbarContent content, float tick, boolean animated, MapType source)
    {
        return sampleContent(content, tick, animated, source, null, null);
    }

    private static MapType sampleContent(HotbarContent content, float tick, boolean animated, MapType source, HotbarClip clip, ClipContext<?, ?> context)
    {
        MapType sampled = content.sample(tick, animated, source, clip, context);
        if (source != null)
        {
            for (String key : source.keys())
            {
                if (!sampled.has(key))
                {
                    sampled.put(key, source.get(key).copy());
                }
            }
        }
        return sampled;
    }

    public static MapType snapshot(Film film, String id, float tick, Map<String, MapType> snapshots)
    {
        Replay replay = film.replays.getList().stream().filter(entry -> entry.getId().equals(id)).findFirst().orElse(null);
        if (replay == null || !replay.enabled.get())
        {
            return null;
        }
        float local = replay.getTick((int) Math.floor(tick)) + tick - (float) Math.floor(tick);
        if (replay.keyframes.get(HotbarReplayCapture.TRACK) instanceof KeyframeChannel<?> channel && !channel.isEmpty())
        {
            Object value = channel.interpolate(local);
            try
            {
                String encoded = (String) value;
                MapType state = snapshots == null ? DataToString.mapFromString(encoded)
                    : snapshots.computeIfAbsent(encoded, DataToString::mapFromString);
                state = (MapType) state.copy();
                double elapsed = Math.max(0D, Math.floor(local) - channel.findSegment(local).a.getTick());
                for (String key : List.copyOf(state.keys()))
                {
                    if (key.startsWith("slot_bob_") || key.equals("offhand_bob"))
                    {
                        state.putDouble(key, Math.max(0D, state.getDouble(key) - elapsed));
                    }
                }
                return state;
            }
            catch (RuntimeException exception)
            {}
        }
        /* Older recordings can reconstruct their selected hands and initial inventory only. */
        MapType state = new MapType();
        state.putDouble("health", film.hp.get());
        state.putDouble("hunger", film.hunger.get());
        state.putDouble("level", film.xpLevel.get());
        state.putDouble("experience", film.xpProgress.get());
        List<ItemStack> inventory = film.inventory.getStacks();
        for (int i = 0; i < 9 && i < inventory.size(); i++)
        {
            state.putString("slot_" + i, HotbarClientItems.encode(inventory.get(i)));
        }
        int selected = replay.keyframes.selectedSlot.isEmpty() ? 0 : replay.keyframes.selectedSlot.findSegment(local).a.getValue();
        selected = Math.max(0, Math.min(8, selected));
        state.putDouble("selected_slot", selected);
        if (!replay.keyframes.mainHand.isEmpty())
        {
            state.putString("slot_" + selected, HotbarClientItems.encode(replay.keyframes.mainHand.interpolate(local)));
        }
        if (!replay.keyframes.offHand.isEmpty())
        {
            state.putString("offhand", HotbarClientItems.encode(replay.keyframes.offHand.interpolate(local)));
        }
        return state;
    }
}
