package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifierProfiler;
import mchorse.bbs_mod.modifiers.color.ColorLimits;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.ModifierStack;

import java.util.HashSet;

/**
 * Collects in one walk ({@link ModifierStackWalk#walk}) what the modifiers with a table give a form, each capability
 * ({@link ModifierCapabilities}) into its own in stack order, and keeps the result on the form's playback frame so every
 * draw of the same arming in the same frame reads it instead of walking again. Nothing is written onto the form.
 */
public final class ModifierCapabilityCollect
{
    private ModifierCapabilityCollect()
    {}

    /**
     * The tables of the form for the frame being drawn: the armed playback frame, or the form defaults at {@code defaultTick}
     * when nothing was armed. Reused while the frame of the client and the arming stay the same.
     *
     * @param limits      the sizes the colour shader was compiled with
     * @param defaultTick the tick of a form whose playback frame was not armed (the live clock of its entity)
     */
    public static ModifierCapabilityTables of(Form form, ColorLimits limits, float defaultTick)
    {
        ModifierPlaybackFrame frame = form.modifierPlayback;
        boolean explicit = frame.isExplicit();
        float tick = explicit ? frame.getTick() : defaultTick;
        boolean reuse = ModifierFrameCache.enabled();
        long clock = ModifierFrameClock.frame();

        if (reuse)
        {
            ModifierCapabilityTables cached = frame.getCache().tables(clock, frame.getGeneration(), tick, limits);

            if (cached != null)
            {
                ModifierProfiler.count(ModifierProfiler.Section.CAPABILITIES_REUSED);

                return cached;
            }
        }

        ModifierCapabilityTables tables = explicit
            ? collect(form, frame.getContext(), frame.getMaps(), tick, frame.getContextModifiers(), limits, frame.getRealTick())
            : collect(form, ModifierKeyframeContext.FORM_DEFAULTS, null, tick, null, limits, Float.NaN);

        if (reuse)
        {
            frame.getCache().storeTables(clock, frame.getGeneration(), tick, limits, tables);
        }

        return tables;
    }

    /**
     * Walks the stacks once and fills the table of every capability.
     *
     * @param realTick the tick of the original when this is a Trail copy ({@code NaN} otherwise), for what runs on the wall clock (a glint)
     */
    public static ModifierCapabilityTables collect(
        Form form,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack contextModifiers,
        ColorLimits limits,
        float realTick
    )
    {
        long start = ModifierProfiler.start();
        ModifierCapability.Pass pass = new ModifierCapability.Pass(form, limits, Float.isNaN(realTick) ? tick : realTick, new HashSet<>());
        /* A table is opened by the first modifier that writes on it */
        ModifierCapability.Collector<?>[] open = new ModifierCapability.Collector<?>[ModifierCapabilities.size()];

        ModifierStackWalk.walk(form, context, maps, tick, contextModifiers, (modifier) -> !ModifierCapabilities.of(modifier).isEmpty(), (modifier, place, env) ->
        {
            for (ModifierCapability<?> capability : ModifierCapabilities.of(modifier))
            {
                int index = capability.index();

                /* Registered while this walk was running: it takes part from the next one on */
                if (index >= open.length)
                {
                    continue;
                }

                if (open[index] == null)
                {
                    open[index] = capability.open();
                }

                open[index].add(modifier, place, env, pass);
            }

            pass.visited().add(modifier.instanceId.get());
        });

        ModifierCapabilityTables tables = finish(open, pass);

        ModifierProfiler.end(ModifierProfiler.Section.CAPABILITY_WALK, start);

        return tables;
    }

    private static ModifierCapabilityTables finish(ModifierCapability.Collector<?>[] open, ModifierCapability.Pass pass)
    {
        Object[] tables = null;

        for (int i = 0; i < open.length; i++)
        {
            Object table = open[i] == null ? null : open[i].finish(pass);

            if (table != null)
            {
                tables = tables == null ? new Object[open.length] : tables;
                tables[i] = table;
            }
        }

        return tables == null ? ModifierCapabilityTables.NONE : new ModifierCapabilityTables(tables);
    }
}
