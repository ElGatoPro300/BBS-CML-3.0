package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.modifiers.keyframes.ModifierLinks;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenMode;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenStyle;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * Where a texture track is at a tick, as a transition reads it: the two keys around it and how far from the first to the second.
 * The segment between the keys is the window of the transition, so moving a key changes how long it lasts; the interpolation of
 * the first key shapes the progress.
 *
 * @param from     the image of the key behind, or {@code null} for no image
 * @param to       the image of the key ahead, or {@code null} for no image
 * @param progress from 0 to 1
 * @param between  whether the tick is between two keys
 */
public record TransitionWindow(Link from, Link to, float progress, boolean between)
{
    /** @return the window of the tick, or {@code null} when there are no keys or the tick is before the first one */
    public static TransitionWindow at(KeyframeChannel<Link> channel, float tick)
    {
        if (channel == null || channel.isEmpty() || tick < channel.get(0).getTick())
        {
            return null;
        }

        KeyframeSegment<Link> segment = channel.findSegment(tick);
        boolean between = !segment.isSame();
        float progress = between ? (float) segment.a.getInterpolation().interpolate(0D, 1D, segment.x) : 0F;

        return new TransitionWindow(
            ModifierLinks.normalize(segment.a.getValue()),
            ModifierLinks.normalize(segment.b.getValue()),
            Math.max(0F, Math.min(1F, progress)),
            between
        );
    }

    /**
     * The first image a texture track has, which gives a flat form its shape, the same all along the track. A key with no image
     * (every key is inserted so) is passed over.
     *
     * @return {@code null} when no key has one
     */
    public static Link firstImage(KeyframeChannel<?> channel)
    {
        for (Keyframe<?> key : channel.getKeyframes())
        {
            Link image = key.getValue() instanceof Link link ? ModifierLinks.normalize(link) : null;

            if (image != null)
            {
                return image;
            }
        }

        return null;
    }

    public boolean changes()
    {
        return !Objects.equals(this.from, this.to);
    }

    /**
     * Whether a dissipation that replaces nothing keeps the image gone at a tick where no transition runs: after one that took
     * it away, while the keys that follow show the same image with no transition; and before the first key of one that brings
     * the image out of nothing.
     *
     * @param styleAt the style of the transition that starts at a tick
     */
    public static boolean isGone(KeyframeChannel<Link> channel, float tick, Function<Float, TextureTweenStyle> styleAt)
    {
        if (channel == null || channel.isEmpty())
        {
            return false;
        }

        List<Keyframe<Link>> keys = channel.getKeyframes();

        if (tick < keys.get(0).getTick())
        {
            return styleAt.apply(keys.get(0).getTick()).isReverseDissipation();
        }

        int index = 0;

        while (index < keys.size() - 1 && keys.get(index + 1).getTick() <= tick)
        {
            index++;
        }

        for (int i = index - 1; i >= 0; i--)
        {
            TextureTweenStyle style = styleAt.apply(keys.get(i).getTick());

            if (style.isForwardDissipation())
            {
                return true;
            }

            if (style.mode() != TextureTweenMode.DIRECT_REPLACEMENT || !Objects.equals(keys.get(i).getValue(), keys.get(i + 1).getValue()))
            {
                return false;
            }
        }

        return false;
    }
}
