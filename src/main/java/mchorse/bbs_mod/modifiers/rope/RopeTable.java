package mchorse.bbs_mod.modifiers.rope;

import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerReach;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

/**
 * The ropes the modifiers of a form ask for in one frame, in stack order. One entry per modifier;
 * the renderer draws a rope from each of its origins. Zero-UI.
 */
public final class RopeTable
{
    /**
     * @param settings   the modifier at the tick of the frame
     * @param bones      the places the ropes leave from ({@code limb/<bone>}, {@code self} for the base transform); empty to let the anchor choose
     * @param layers     the render layers the ropes belong to
     * @param instanceId the modifier that asked
     * @param tick       the tick of the modifier the settings are of
     * @param at         the settings at another tick, for what has to be made again from the ticks before; {@code null}
     *                   at one where the modifier is off
     */
    public record Entry(RopeSettings settings, List<String> bones, RenderLayerReach layers, String instanceId, float tick,
        Function<Float, RopeSettings> at)
    {
        public Entry
        {
            bones = List.copyOf(bones);
        }
    }

    private final List<Entry> entries = new ArrayList<>();

    public void contribute(RopeSettings settings, List<String> bones, RenderLayerReach layers, String instanceId, float tick,
        Function<Float, RopeSettings> at)
    {
        this.entries.add(new Entry(settings, bones, layers, instanceId, tick, at));
    }

    public List<Entry> entries()
    {
        return Collections.unmodifiableList(this.entries);
    }

    public boolean isEmpty()
    {
        return this.entries.isEmpty();
    }
}
