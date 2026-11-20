package mchorse.bbs_mod.forms.renderers.fluid;

import mchorse.bbs_mod.forms.forms.utils.fluid.FluidHeightField;
import mchorse.bbs_mod.forms.forms.utils.fluid.FluidParameters;
import mchorse.bbs_mod.forms.forms.utils.fluid.FluidRipple;
import mchorse.bbs_mod.forms.forms.utils.fluid.FluidSurface;

import java.util.List;

/** CPU-only per-owner cache. No GL resources or camera-dependent physical state. */
public final class FluidRuntime
{
    private final FluidSurface surface = new FluidSurface();
    private FluidHeightField live = new FluidHeightField(32);
    private FluidHeightField cachedLive;
    private long liveRevision = -1L;
    private FluidParameters parameters;
    private List<FluidRipple> contacts = List.of();
    private float tick = Float.NaN;
    private long evaluations;

    public FluidSurface evaluate(FluidParameters parameters, float tick, List<FluidRipple> contacts)
    {
        return this.evaluate(parameters, tick, contacts, false);
    }

    public FluidSurface evaluate(FluidParameters parameters, float tick, List<FluidRipple> contacts, boolean useLive)
    {
        FluidHeightField field = useLive ? this.live : null;
        long revision = field == null ? 0L : field.revision();

        if (!parameters.equals(this.parameters) || Float.compare(tick, this.tick) != 0 || !contacts.equals(this.contacts)
            || this.cachedLive != field || this.liveRevision != revision)
        {
            this.surface.evaluate(parameters, tick, contacts, field);
            this.parameters = parameters;
            this.tick = tick;
            this.contacts = List.copyOf(contacts);
            this.cachedLive = field;
            this.liveRevision = revision;
            this.evaluations++;
        }

        return this.surface;
    }

    public FluidHeightField live(FluidParameters parameters)
    {
        if (this.live.size() != parameters.segments() + 1)
        {
            this.live = new FluidHeightField(parameters.segments());
        }

        return this.live;
    }

    public float height(FluidParameters parameters, float x, float z)
    {
        return FluidSurface.height(parameters, x, z, this.tick, this.contacts, this.live(parameters));
    }

    public long evaluations()
    {
        return this.evaluations;
    }
}
