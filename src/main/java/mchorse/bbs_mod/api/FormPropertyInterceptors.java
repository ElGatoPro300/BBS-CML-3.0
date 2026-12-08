package mchorse.bbs_mod.api;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Lets an addon apply a replay's property channel itself, in place of BBS: for a property whose value before its first
 * keyframe is not the first keyframe's (an addon's selection that starts empty, for example). Runs on the side that plays
 * the replay, common and client alike, for every channel and every frame: keep the check cheap.
 */
public class FormPropertyInterceptors
{
    private static final List<Interceptor> INTERCEPTORS = new CopyOnWriteArrayList<>();

    public static void register(Interceptor interceptor)
    {
        INTERCEPTORS.add(Objects.requireNonNull(interceptor, "Interceptor"));
    }

    public static void unregister(Interceptor interceptor)
    {
        INTERCEPTORS.remove(interceptor);
    }

    /** @return whether an interceptor applied the channel, so BBS must not */
    public static boolean intercept(Form root, KeyframeChannel<?> channel, float tick, float blend)
    {
        for (Interceptor interceptor : INTERCEPTORS)
        {
            if (interceptor.apply(root, channel, tick, blend))
            {
                return true;
            }
        }

        return false;
    }

    @FunctionalInterface
    public static interface Interceptor
    {
        /**
         * @param root    the form the replay plays (the channel's id is the path of the property from it)
         * @param channel the keyframes of the property
         * @param tick    the tick the channel is read at
         * @param blend   how much of the channel's value replaces the property's (1 for all of it)
         * @return {@code true} when this interceptor applied the channel (or chose to leave the property as it is)
         */
        public boolean apply(Form root, KeyframeChannel<?> channel, float tick, float blend);
    }
}
