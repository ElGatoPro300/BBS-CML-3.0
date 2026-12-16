package mchorse.bbs_mod.utils.keyframes.factories;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.utils.interps.IInterp;

import org.joml.Vector2f;

/** Two numbers keyed together, such as the radii of a shadow along X and Z. */
public class Vector2fKeyframeFactory implements IKeyframeFactory<Vector2f>
{
    private final Vector2f i = new Vector2f();

    @Override
    public Vector2f fromData(BaseType data)
    {
        if (data.isList() && data.asList().size() >= 2)
        {
            ListType list = data.asList();

            return new Vector2f(list.getFloat(0), list.getFloat(1));
        }

        return new Vector2f();
    }

    @Override
    public BaseType toData(Vector2f value)
    {
        ListType list = new ListType();

        list.addFloat(value.x);
        list.addFloat(value.y);

        return list;
    }

    @Override
    public Vector2f createEmpty()
    {
        return new Vector2f();
    }

    @Override
    public Vector2f copy(Vector2f value)
    {
        return new Vector2f(value);
    }

    @Override
    public Vector2f interpolate(Vector2f preA, Vector2f a, Vector2f b, Vector2f postB, IInterp interpolation, float x)
    {
        this.i.x = (float) interpolation.interpolate(IInterp.context.set(preA.x, a.x, b.x, postB.x, x));
        this.i.y = (float) interpolation.interpolate(IInterp.context.set(preA.y, a.y, b.y, postB.y, x));

        return this.i;
    }
}
