package mchorse.bbs_mod.utils.keyframes;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenBridge;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenMode;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenSettings;

import java.util.Objects;

/**
 * Keyframe segment.
 *
 * This structure contains all the necessary data to create an interpolated
 * value.
 */
public class KeyframeSegment <T>
{
    public Keyframe<T> a;
    public Keyframe<T> b;

    public Keyframe<T> preA;
    public Keyframe<T> postB;
    public float duration;
    public float offset;
    public float x;

    public KeyframeSegment()
    {}

    public KeyframeSegment(Keyframe<T> a, Keyframe<T> b)
    {
        this.fill(a, b);
    }

    public void setup(Keyframe<T> a, Keyframe<T> b, float ticks)
    {
        this.fill(a, b);
        this.setup(ticks);
    }

    public void fill(Keyframe<T> a, Keyframe<T> b)
    {
        this.a = a;
        this.b = b;

        KeyframeChannel<T> channel = (KeyframeChannel<T>) a.getParent();
        int index = channel.getKeyframes().indexOf(a);

        if (index >= 0)
        {
            Keyframe<T> preA = channel.get(index - 1);
            Keyframe<T> postB = channel.get(index + 2);

            this.preA = preA == null ? a : preA;
            this.postB = postB == null ? b : postB;
        }
        else
        {
            this.preA = a;
            this.postB = b;
        }
    }

    public void setup(float ticks)
    {
        float forcedDuration = this.a.getDuration();

        this.duration = forcedDuration > 0 ? forcedDuration : this.b.getTick() - this.a.getTick();
        this.offset = ticks - this.a.getTick();
        this.x = MathUtils.clamp(this.duration == 0 ? 0F : this.offset / this.duration, 0F, 1F);
    }

    @SuppressWarnings("unchecked")
    public T createInterpolated()
    {
        IKeyframeFactory<T> factory = this.a.getFactory();

        if (factory == KeyframeFactories.LINK)
        {
            BaseValue parent = this.a.getParent();
            boolean isTextureChannel = parent != null && TextureTweenMode.isTextureChannel(parent.getId());

            if (isTextureChannel)
            {
                TextureTweenSettings settings = TextureTweenSettings.of(this.a);

                if (!this.isSame() && settings != null && settings.getMode() != TextureTweenMode.DIRECT_REPLACEMENT)
                {
                    float progress = (float) this.a.getInterpolation().interpolate(0D, 1D, this.x);
                    Link linkA = (Link) this.a.getValue();
                    Link linkB = (Link) this.b.getValue();

                    return (T) factory.copy((T) TextureTweenBridge.getTween(linkA, linkB, progress, this.a));
                }

                Link held = this.resolveHeldDissipation(settings);

                if (held != null)
                {
                    return (T) factory.copy((T) held);
                }
            }
        }

        if (this.isSame())
        {
            return factory.copy(this.a.getValue());
        }

        return factory.copy(factory.interpolate(this.preA, this.a, this.b, this.postB, this.a.getInterpolation(), this.x));
    }

    private Link resolveHeldDissipation(TextureTweenSettings currentSettings)
    {
        KeyframeChannel<T> channel = (KeyframeChannel<T>) this.a.getParent();

        if (channel == null)
        {
            return null;
        }

        int index = channel.getKeyframes().indexOf(this.a);

        if (index < 0)
        {
            return null;
        }

        /* Hold transparent before the first keyframe when it begins a reverse dissipation. */
        if (this.isSame() && index == 0 && isReverseDissipation(currentSettings))
        {
            Link link = (Link) this.a.getValue();

            return TextureTweenBridge.getTween(link, link, 0F, this.a);
        }

        /* Walk backward across unchanged Off keyframes to preserve a finished non-replace dissipation. */
        for (int i = index - 1; i >= 0; i--)
        {
            Keyframe<T> prev = channel.get(i);
            Keyframe<T> next = channel.get(i + 1);
            TextureTweenSettings prevSettings = TextureTweenSettings.of(prev);

            if (isForwardDissipation(prevSettings))
            {
                return TextureTweenBridge.getTween((Link) prev.getValue(), (Link) next.getValue(), 1F, prev);
            }

            if (prevSettings != null && prevSettings.getMode() != TextureTweenMode.DIRECT_REPLACEMENT)
            {
                return null;
            }

            if (!Objects.equals(prev.getValue(), next.getValue()))
            {
                return null;
            }
        }

        return null;
    }

    private static boolean isForwardDissipation(TextureTweenSettings settings)
    {
        return settings != null
            && settings.getMode() == TextureTweenMode.DISSIPATION
            && !settings.isReplace()
            && !settings.isReverse();
    }

    private static boolean isReverseDissipation(TextureTweenSettings settings)
    {
        return settings != null
            && settings.getMode() == TextureTweenMode.DISSIPATION
            && !settings.isReplace()
            && settings.isReverse();
    }

    public boolean isSame()
    {
        return this.a == this.b;
    }

    public Keyframe<T> getClosest()
    {
        return this.x > 0.5F ? this.b : this.a;
    }
}
