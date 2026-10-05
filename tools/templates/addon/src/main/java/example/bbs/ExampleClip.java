package example.bbs;

import mchorse.bbs_mod.camera.clips.CameraClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.utils.clips.ClipContext;

public class ExampleClip extends CameraClip
{
    public final ValueFloat amount = new ValueFloat("bbs_example:amount", 1F);

    public ExampleClip()
    {
        this.add(this.amount);
    }

    @Override
    protected ExampleClip create()
    {
        return new ExampleClip();
    }

    @Override
    protected void applyClip(ClipContext context, Position position)
    {
        position.point.y += this.amount.get();
    }
}
