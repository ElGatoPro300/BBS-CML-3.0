package mchorse.bbs_mod.settings.values.core;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.forms.utils.FramebufferViewExtentSettings;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/**
 * The view extents X and Y of a framebuffer as one animatable property (a compound track). It holds nothing of its own: it reads and
 * writes the two values it stands for, and it is not saved, so the data of the form does not change.
 */
public class ValueFramebufferViewExtent extends BaseKeyframeFactoryValue<FramebufferViewExtentSettings>
{
    private final ValueFloat x;
    private final ValueFloat y;

    public ValueFramebufferViewExtent(String id, ValueFloat x, ValueFloat y)
    {
        super(id, KeyframeFactories.FRAMEBUFFER_VIEW_EXTENT, new FramebufferViewExtentSettings());

        this.x = x;
        this.y = y;
    }

    @Override
    public FramebufferViewExtentSettings get()
    {
        return FramebufferViewExtentSettings.of(this.x.get(), this.y.get());
    }

    @Override
    public FramebufferViewExtentSettings getOriginalValue()
    {
        return FramebufferViewExtentSettings.of(this.x.getOriginalValue(), this.y.getOriginalValue());
    }

    @Override
    public FramebufferViewExtentSettings getRuntimeValue()
    {
        if (this.x.getRuntimeValue() == null && this.y.getRuntimeValue() == null)
        {
            return null;
        }

        return this.get();
    }

    @Override
    public void set(FramebufferViewExtentSettings value, int flag)
    {
        this.x.set(value.x, flag);
        this.y.set(value.y, flag);
    }

    @Override
    public void setDirect(FramebufferViewExtentSettings value)
    {
        this.x.setDirect(value.x);
        this.y.setDirect(value.y);
    }

    @Override
    public void setRuntimeValue(FramebufferViewExtentSettings value)
    {
        this.x.setRuntimeValue(value == null ? null : value.x);
        this.y.setRuntimeValue(value == null ? null : value.y);
    }

    @Override
    public void reset()
    {
        this.x.reset();
        this.y.reset();
    }

    @Override
    public boolean isDefault()
    {
        return this.x.isDefault() && this.y.isDefault();
    }

    @Override
    public BaseType toData()
    {
        return new MapType();
    }

    @Override
    public void fromData(BaseType data)
    {}
}
