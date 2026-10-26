package mchorse.bbs_mod.modifiers.keyframes;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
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
