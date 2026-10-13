package mchorse.bbs_mod.utils.keyframes.factories;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.utils.interps.IInterp;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class ShapeKeysKeyframeFactory implements IKeyframeFactory<ShapeKeys>
{
    private static Set<String> keys = new HashSet<>();
    private ShapeKeys i = new ShapeKeys();

    @Override
    public ShapeKeys fromData(BaseType data)
    {
        ShapeKeys keys = new ShapeKeys();

        keys.fromData(data.asMap());

        return keys;
    }

    @Override
    public BaseType toData(ShapeKeys value)
    {
        return value.toData();
    }

    @Override
    public ShapeKeys createEmpty()
    {
        return new ShapeKeys();
    }

    @Override
    public ShapeKeys copy(ShapeKeys value)
    {
        return value.copy();
    }

    @Override
    public ShapeKeys interpolate(ShapeKeys preA, ShapeKeys a, ShapeKeys b, ShapeKeys postB, IInterp interpolation, float x)
    {
        this.i.shapeKeys.clear();

        keys.clear();

        if (preA != a && preA != null) keys.addAll(preA.shapeKeys.keySet());
        if (a != null) keys.addAll(a.shapeKeys.keySet());
        if (b != null) keys.addAll(b.shapeKeys.keySet());
        if (postB != b && postB != null) keys.addAll(postB.shapeKeys.keySet());

        for (String key : keys)
        {
            Float fpreA = preA.shapeKeys.get(key);
            Float fa = a.shapeKeys.get(key);
            Float fb = b.shapeKeys.get(key);
            Float fpostB = postB.shapeKeys.get(key);

            this.i.shapeKeys.put(key, (float) interpolation.interpolate(
                IInterp.context.set(
                    fpreA == null ? 0F : fpreA,
                    fa == null ? 0F : fa,
                    fb == null ? 0F : fb,
                    fpostB == null ? 0F : fpostB, x
                )
            ));
        }

        return this.i;
    }

    @Override
    public boolean supportsKeyframeOverlay()
    {
        return true;
    }

    @Override
    public List<String> listOverlayChannels(Object value)
    {
        if (!(value instanceof ShapeKeys shapeKeys) || shapeKeys.shapeKeys.isEmpty())
        {
            return Collections.emptyList();
        }

        List<String> ids = new ArrayList<>(shapeKeys.shapeKeys.keySet());

        Collections.sort(ids);

        return ids;
    }

    @Override
    public List<String> defaultOverlayChannels(Object value)
    {
        List<String> listed = this.listOverlayChannels(value);

        return listed.isEmpty() ? KeyframeOverlayChannels.SCALAR_IDS : listed;
    }

    @Override
    public float readOverlayChannel(Object value, String channelId)
    {
        if (!(value instanceof ShapeKeys shapeKeys) || channelId == null || channelId.isEmpty())
        {
            return 0F;
        }

        if (KeyframeOverlayChannels.SCALAR.equals(channelId))
        {
            return 0F;
        }

        return shapeKeys.shapeKeys.getOrDefault(channelId, 0F);
    }

    @Override
    public Object writeOverlayChannel(Object value, String channelId, float channelValue)
    {
        if (!(value instanceof ShapeKeys shapeKeys)
            || channelId == null
            || channelId.isEmpty()
            || KeyframeOverlayChannels.SCALAR.equals(channelId))
        {
            return value;
        }

        ShapeKeys copy = shapeKeys.copy();

        copy.shapeKeys.put(channelId, channelValue);

        return copy;
    }
}
