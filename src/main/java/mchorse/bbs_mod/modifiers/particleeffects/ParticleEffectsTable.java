package mchorse.bbs_mod.modifiers.particleeffects;

import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerReach;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

/**
 * The particle emitters the modifiers of a form ask for in one frame, in stack order. One entry per modifier. Zero-UI.
 */
public final class ParticleEffectsTable
{
    /**
     * @param settings   the modifier at the tick of the frame
     * @param bones      the places the particles come from ({@code limb/<bone>}, {@code self} for the base transform); empty for the form itself
     * @param disableOnActors whether the emitter does nothing on a replay that is an actor
     * @param freeze     whether a particle keeps the colour effects it was born with
     * @param gradient   the colour by age of the particles, {@code null} when the modifier has none
     * @param layers     the render layers the particles belong to
     * @param instanceId the modifier that asked
     * @param tick       the tick of the modifier the settings are of
     * @param at         the settings at another tick, for what has to be made again from the ticks before; {@code null}
     *                   at one where the modifier is off
     */
    public record Entry(ParticleEffectsSettings settings, List<String> bones, boolean disableOnActors, boolean freeze, AgeGradient gradient, RenderLayerReach layers, String instanceId, float tick,
        Function<Float, ParticleEffectsSettings> at)
    {
        public Entry
        {
            bones = List.copyOf(bones);
        }
    }

    private final List<Entry> entries = new ArrayList<>();

    public void contribute(ParticleEffectsSettings settings, List<String> bones, boolean disableOnActors, boolean freeze, AgeGradient gradient, RenderLayerReach layers, String instanceId, float tick,
        Function<Float, ParticleEffectsSettings> at)
    {
        this.entries.add(new Entry(settings, bones, disableOnActors, freeze, gradient, layers, instanceId, tick, at));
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
