package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.cubic.chains.ChainControl;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.forms.utils.ActorLink;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.AutoBezier;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import org.joml.Vector3f;

import java.util.function.Function;

/** What a chain reaches for in another actor. The offset is in blocks and goes with the bone that is reached. */
public class IKReach extends ChainControl<IKReach>
{
    /** @param amount how much of the way the target of the chain goes there, from 0 to 1 */
    public record Goal(Vector3f place, float amount)
    {}

    /** Between two keyframes it keeps both, as each one can be of another actor. */
    public ActorLink link = new ActorLink();

    /**
     * Where to reach now. One that cannot be found only takes away from how much.
     *
     * @param places where what a link says is, or null
     * @return null when there is nothing to reach
     */
    public Goal getGoal(Function<ActorLink, Vector3f> places)
    {
        float blend = this.link.previous == null ? 1F : MathUtils.clamp(this.link.blend, 0F, 1F);
        Vector3f to = blend == 0F ? null : getPlace(this.link, places);
        Vector3f from = blend == 1F ? null : getPlace(this.link.previous, places);
        float after = to == null ? 0F : MathUtils.clamp(this.link.amount, 0F, 1F) * blend;
        float before = from == null ? 0F : MathUtils.clamp(this.link.previous.amount, 0F, 1F) * (1F - blend);

        if (before + after <= 0F)
        {
            return null;
        }

        Vector3f place = from == null ? to : to == null ? from : new Vector3f(from).lerp(to, after / (before + after));

        return new Goal(place, before + after);
    }

    private static Vector3f getPlace(ActorLink link, Function<ActorLink, Vector3f> places)
    {
        return link.actor == ActorLink.NO_ACTOR || link.amount <= 0F ? null : places.apply(link);
    }

    @Override
    public void identity()
    {
        this.link = new ActorLink();
    }

    @Override
    public IKReach copy()
    {
        IKReach reach = new IKReach();

        reach.copy(this);

        return reach;
    }

    @Override
    public void copy(IKReach other)
    {
        this.link = KeyframeFactories.ACTOR_LINK.copy(other.link);
    }

    @Override
    public boolean isDefault()
    {
        return this.link.previous == null && this.link.equals(new ActorLink());
    }

    @Override
    public void lerp(IKReach preA, IKReach a, IKReach b, IKReach postB, IInterp interp, float x)
    {
        this.blend(a, b, interp.interpolate(0F, 1F, x));
    }

    @Override
    public void autoLerp(IKReach preA, IKReach a, IKReach b, IKReach postB, float pt, float at, float bt, float qt, boolean clamped, float x)
    {
        this.blend(a, b, (float) AutoBezier.get(0D, 0D, 1D, 1D, pt, at, bt, qt, clamped, x));
    }

    private void blend(IKReach a, IKReach b, float blend)
    {
        this.link = b.link.copy();

        if (!a.link.equals(b.link))
        {
            this.link.previous = a.link.copy();
            this.link.blend = blend;
        }
    }

    @Override
    public boolean equals(Object object)
    {
        return object instanceof IKReach reach && this.link.equals(reach.link);
    }

    @Override
    public int hashCode()
    {
        return this.link.hashCode();
    }

    @Override
    public void fromData(MapType data)
    {
        this.link.fromData(data);
    }

    @Override
    public void toData(MapType data)
    {
        this.link.toData(data);
    }
}
