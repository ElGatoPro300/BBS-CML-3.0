package mchorse.bbs_mod.ui.framework.elements.input.drag;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class AxisSpaceCycle
{
    private AxisSpaceCycle()
    {}

    public static List<TransformSpace> spaces(TransformOp op, TransformSpace base)
    {
        if (op == TransformOp.SCALE)
        {
            return Collections.singletonList(base);
        }

        return base.isLocal()
            ? Arrays.asList(base, TransformSpace.GLOBAL)
            : Arrays.asList(base, TransformSpace.LOCAL);
    }
}
