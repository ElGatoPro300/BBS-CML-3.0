package mchorse.bbs_mod.settings.values.core;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.forms.utils.FramebufferResolutionSettings;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/**
 * The width and the height of a framebuffer as one animatable property (a compound track). It holds nothing of its own: it reads and
 * writes the two values it stands for, and it is not saved, so the data of the form does not change.
 */
public class ValueFramebufferResolution extends BaseKeyframeFactoryValue<FramebufferResolutionSettings>
{
    private final ValueInt width;
    private final ValueInt height;

    public ValueFramebufferResolution(String id, ValueInt width, ValueInt height)
    {
        super(id, KeyframeFactories.FRAMEBUFFER_RESOLUTION, new FramebufferResolutionSettings());

        this.width = width;
        this.height = height;
    }

    @Override
    public FramebufferResolutionSettings get()
    {
        return FramebufferResolutionSettings.of(this.width.get(), this.height.get());
    }

    @Override
    public FramebufferResolutionSettings getOriginalValue()
    {
        return FramebufferResolutionSettings.of(this.width.getOriginalValue(), this.height.getOriginalValue());
    }

    @Override
    public FramebufferResolutionSettings getRuntimeValue()
    {
        if (this.width.getRuntimeValue() == null && this.height.getRuntimeValue() == null)
        {
            return null;
        }

        return this.get();
    }

    @Override
    public void set(FramebufferResolutionSettings value, int flag)
    {
        this.width.set(value.width, flag);
        this.height.set(value.height, flag);
    }

    @Override
    public void setDirect(FramebufferResolutionSettings value)
    {
        this.width.setDirect(value.width);
        this.height.setDirect(value.height);
    }

    @Override
    public void setRuntimeValue(FramebufferResolutionSettings value)
    {
        this.width.setRuntimeValue(value == null ? null : value.width);
        this.height.setRuntimeValue(value == null ? null : value.height);
    }

    @Override
    public void reset()
    {
        this.width.reset();
        this.height.reset();
    }

    @Override
    public boolean isDefault()
    {
        return this.width.isDefault() && this.height.isDefault();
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
