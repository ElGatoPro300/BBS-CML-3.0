package mchorse.bbs_mod.utils.keyframes.factories;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.StringType;
import mchorse.bbs_mod.utils.interps.IInterp;

/**
 * The keys of the formula of a Math or Replace modifier. The data and the steps are the ones of {@link StringKeyframeFactory}: a text
 * cannot be interpolated, so the key before the tick rules. It is a sibling of it only so the key editor can be a formula editor
 * (with the red mark and the error); the change from one formula to the next is made by whoever evaluates, which reads the two keys
 * around the tick (see {@code ModifierKeyframeResolver#resolveStringBlend}).
 */
public class FormulaKeyframeFactory implements IKeyframeFactory<String>
{
    @Override
    public String fromData(BaseType data)
    {
        return data.isString() ? data.asString() : "";
    }

    @Override
    public BaseType toData(String value)
    {
        return new StringType(value);
    }

    @Override
    public String createEmpty()
    {
        return "";
    }

    @Override
    public String copy(String value)
    {
        return value;
    }

    @Override
    public String interpolate(String preA, String a, String b, String postB, IInterp interpolation, float x)
    {
        return a;
    }
}
