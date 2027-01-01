package mchorse.bbs_mod.graphics.line;

import mchorse.bbs_mod.platform.GuiFill;

public interface ILineRenderer <T>
{
    public void render(GuiFill fill, LinePoint<T> point);
}
