package mchorse.bbs_mod.modifiers.keyframes;

import mchorse.bbs_mod.modifiers.ModifierProfiler;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/**
 * Pure-domain helper for reading modifier parameter values from a
 * {@link ModifierKeyframeMaps} according to the active {@link ModifierKeyframeContext}.
 *
 * <p><b>Resolution rules (both overloads):</b>
 * <ol>
 *   <li>If {@code context} is {@code FORM_DEFAULTS}, return {@code formDefault}
 *       immediately — no map lookup.</li>
 *   <li>If {@code maps} is {@code null}, return {@code formDefault}.</li>
 *   <li>If {@code path} is null or blank, return {@code formDefault}.</li>
 *   <li>Look up the channel; if absent or empty, return {@code formDefault}.</li>
 *   <li>Interpolate the channel at {@code tick} with {@code formDefault} as the
 *       out-of-range fallback ({@code FILM_REPLAY} / {@code ANIMATION_STATE};
 *       caller supplies the maps for that context).</li>
 * </ol>
 *
 * <p>This class has no state and is never instantiated — all methods are static.
 */
public final class ModifierKeyframeResolver
{
    private ModifierKeyframeResolver()
    {
        /* Utility class — do not instantiate */
    }

    /* -------------------------------------------------------------------
     * Float resolution
     * ------------------------------------------------------------------- */

    /**
     * Resolves a {@code float} modifier parameter.
     *
     * @param context     current evaluation context
     * @param maps        keyframe map from the active source (may be {@code null})
     * @param path        canonical channel path (from {@link ModifierKeyframePaths#path})
     * @param tick        playback position in ticks
     * @param formDefault default value from the form's modifier field
     * @return interpolated channel value, or {@code formDefault} when the context
     *         or channel dictates
     */
    public static float resolveFloat(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String path,
        float tick,
        float formDefault)
    {
        ModifierProfiler.count(ModifierProfiler.Section.KEYED_READ);

        if (context == ModifierKeyframeContext.FORM_DEFAULTS)
        {
            return formDefault;
        }

        if (maps == null)
        {
            return formDefault;
        }

        if (path == null || path.isEmpty())
        {
            return formDefault;
        }

        /* A field expression drives the parameter and its keys are ignored while it is set (D-V21) */
        if (maps.hasExpression(path))
        {
            return (float) maps.evaluateExpression(maps.getExpression(path), tick);
        }

        KeyframeChannel<?> raw = maps.get(path);

        if (raw == null || raw.isEmpty())
        {
            return formDefault;
        }

        /* Safe unchecked cast: float channels are always KeyframeChannel<Float> */
        @SuppressWarnings("unchecked")
        KeyframeChannel<Float> channel = (KeyframeChannel<Float>) raw;

        Float result = channel.interpolate(tick, formDefault);

        return result != null ? result : formDefault;
    }

    /* -------------------------------------------------------------------
     * Link resolution
     * ------------------------------------------------------------------- */

    /**
     * Resolves a {@link Link} parameter (an image): the channel gives the link at the tick, and the numeric suffix of
     * two keyed links of one source advances the frame between them, as the texture tracks of the forms do.
     *
     * @return the channel value at {@code tick}, or {@code stored} when there is no channel or no keys
     */
    public static Link resolveLink(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String path,
        float tick,
        Link stored)
    {
        ModifierProfiler.count(ModifierProfiler.Section.KEYED_READ);

        if (context == ModifierKeyframeContext.FORM_DEFAULTS || maps == null || path == null || path.isEmpty())
        {
            return stored;
        }

        KeyframeChannel<?> raw = maps.get(path);

        if (raw == null || raw.isEmpty() || raw.getFactory() != KeyframeFactories.LINK)
        {
            return stored;
        }

        @SuppressWarnings("unchecked")
        Link result = ((KeyframeChannel<Link>) raw).interpolate(tick, stored);

        return result != null ? ModifierLinks.normalize(result) : stored;
    }

    /**
     * A choice among options in the middle of a change: the option of the key before the tick, the one of the key after it, and how
     * far the change has gone (see {@link StringBlend}). Options are keyed as their numbers, but the numbers in between two of them
     * are never taken for options: it is up to the reader to mix the two.
     */
    public record ChoiceBlend(int from, int to, float mix)
    {}

    public static ChoiceBlend resolveChoiceBlend(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String path,
        float tick,
        int stored)
    {
        ModifierProfiler.count(ModifierProfiler.Section.KEYED_READ);

        boolean keyed = context != ModifierKeyframeContext.FORM_DEFAULTS && maps != null && path != null && !path.isEmpty() && !maps.hasExpression(path);
        KeyframeChannel<?> raw = keyed ? maps.get(path) : null;
        KeyframeSegment<?> segment = raw == null || raw.isEmpty() ? null : raw.find(tick);

        if (segment == null || segment.isSame())
        {
            int value = Math.round(resolveFloat(context, maps, path, tick, stored));

            return new ChoiceBlend(value, value, 0F);
        }

        int from = Math.round(((Number) segment.a.getValue()).floatValue());
        int to = Math.round(((Number) segment.b.getValue()).floatValue());
        float mix = from == to ? 0F : segment.a.getInterpolation().interpolate(0F, 1F, segment.x);

        return new ChoiceBlend(from, to, Math.max(0F, Math.min(1F, mix)));
    }

    /**
     * A text parameter in the middle of a change: the value of the key before the tick, the value of the key after it, and how far
     * the change has gone (0 to 1, shaped by the interpolation of the key before). Both values are the same one when the tick is not
     * between two keys, and then {@code mix} is 0.
     */
    public record StringBlend(String from, String to, float mix)
    {}

    /**
     * Resolves a text parameter as a change between the keys around the tick, for the parameters that name something two values of which
     * can be mixed (the replay a mask follows).
     */
    public static StringBlend resolveStringBlend(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String path,
        float tick,
        String stored)
    {
        ModifierProfiler.count(ModifierProfiler.Section.KEYED_READ);

        StringBlend fixed = new StringBlend(stored, stored, 0F);

        if (context == ModifierKeyframeContext.FORM_DEFAULTS || maps == null || path == null || path.isEmpty())
        {
            return fixed;
        }

        KeyframeChannel<?> raw = maps.get(path);

        if (raw == null || raw.isEmpty() || (raw.getFactory() != KeyframeFactories.STRING && raw.getFactory() != KeyframeFactories.FORMULA))
        {
            return fixed;
        }

        @SuppressWarnings("unchecked")
        KeyframeSegment<String> segment = ((KeyframeChannel<String>) raw).find(tick);

        if (segment == null)
        {
            return fixed;
        }

        if (segment.isSame())
        {
            return new StringBlend(segment.a.getValue(), segment.a.getValue(), 0F);
        }

        return new StringBlend(segment.a.getValue(), segment.b.getValue(), Math.max(0F, Math.min(1F, segment.a.getInterpolation().interpolate(0F, 1F, segment.x))));
    }

    /** The text of a parameter at the tick: the key before it, or the stored one. */
    public static String resolveString(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String path,
        float tick,
        String stored)
    {
        ModifierProfiler.count(ModifierProfiler.Section.KEYED_READ);

        StringBlend blend = resolveStringBlend(context, maps, path, tick, stored);

        return blend.mix() >= 0.5F ? blend.to() : blend.from();
    }

    /* -------------------------------------------------------------------
     * Boolean resolution (hold semantics — no interpolation between true/false)
     * ------------------------------------------------------------------- */

    /**
     * Resolves a {@code boolean} modifier parameter.
     *
     * <p>Boolean channels use hold (CONST) interpolation; the channel's own
     * interpolation setting controls the actual behavior — this method simply
     * delegates to {@link KeyframeChannel#interpolate(float, Object)} with the
     * correct types.
     *
     * @param context     current evaluation context
     * @param maps        keyframe map from the active source (may be {@code null})
     * @param path        canonical channel path
     * @param tick        playback position in ticks
     * @param formDefault default value from the form's modifier field
     * @return channel value at {@code tick}, or {@code formDefault}
     */
    public static boolean resolveBoolean(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String path,
        float tick,
        boolean formDefault)
    {
        ModifierProfiler.count(ModifierProfiler.Section.KEYED_READ);

        if (context == ModifierKeyframeContext.FORM_DEFAULTS)
        {
            return formDefault;
        }

        if (maps == null)
        {
            return formDefault;
        }

        if (path == null || path.isEmpty())
        {
            return formDefault;
        }

        KeyframeChannel<?> raw = maps.get(path);

        if (raw == null || raw.isEmpty())
        {
            return formDefault;
        }

        /* Safe unchecked cast: boolean channels are always KeyframeChannel<Boolean> */
        @SuppressWarnings("unchecked")
        KeyframeChannel<Boolean> channel = (KeyframeChannel<Boolean>) raw;

        Boolean result = channel.interpolate(tick, formDefault);

        return result != null ? result : formDefault;
    }
}
