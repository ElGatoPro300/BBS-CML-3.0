package mchorse.bbs_mod.utils.keyframes.factories;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

public interface IKeyframeFactory <T>
{
    public T fromData(BaseType data);

    public BaseType toData(T value);

    public T createEmpty();

    public default boolean compare(Object a, Object b)
    {
        return Objects.equals(a, b);
    }

    public T copy(T value);

    public default T interpolate(Keyframe<T> preA, Keyframe<T> a, Keyframe<T> b, Keyframe<T> postB, IInterp interpolation, float x)
    {
        return this.interpolate(preA.getValue(), a.getValue(), b.getValue(), postB.getValue(), interpolation, x);
    }

    public T interpolate(T preA, T a, T b, T postB, IInterp interpolation, float x);

    public default double getY(T value)
    {
        return 0D;
    }

    public default Object yToValue(double y)
    {
        return y;
    }

    /* ---- Replay / Properties overlay contract (opt-in) ---- */

    /**
     * When {@code true}, Replay scope may bind sheets/values of this factory and
     * list channels via {@link #listOverlayChannels(Object)}.
     */
    public default boolean supportsKeyframeOverlay()
    {
        return false;
    }

    /**
     * Ordered overlay channel ids for {@code value} (may be {@code null}/empty).
     * Empty list with {@link #supportsKeyframeOverlay()} still true is valid
     * (e.g. empty shape-keys map — UI falls back to {@code *} / stored channels).
     */
    public default List<String> listOverlayChannels(Object value)
    {
        return Collections.emptyList();
    }

    /**
     * Channel ids turned ON when creating a new Replay binding.
     */
    public default List<String> defaultOverlayChannels(Object value)
    {
        return this.listOverlayChannels(value);
    }

    /**
     * Read a channel as float for additive overlays. Unknown ids → {@code 0}.
     */
    public default float readOverlayChannel(Object value, String channelId)
    {
        return 0F;
    }

    /**
     * Write a channel absolute float; returns the value to store (often a copy).
     * Unknown ids → return {@code value} unchanged.
     */
    public default Object writeOverlayChannel(Object value, String channelId, float channelValue)
    {
        return value;
    }
}
