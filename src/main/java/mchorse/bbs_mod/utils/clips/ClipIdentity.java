package mchorse.bbs_mod.utils.clips;

import java.util.UUID;

/**
 * Stable {@link Clip#uid} helpers for Clip-modifier bindings. Index ids from
 * {@link Clips#sync()} are not used as binding targets.
 */
public final class ClipIdentity
{
    private ClipIdentity()
    {
    }

    /**
     * Ensures {@code clip.uid} is a non-empty UUID string. Idempotent.
     *
     * @return the stable id, or {@code ""} when {@code clip} is null
     */
    public static String ensure(Clip clip)
    {
        if (clip == null)
        {
            return "";
        }

        String uid = clip.uid.get();

        if (uid != null && !uid.isEmpty())
        {
            return uid;
        }

        String generated = UUID.randomUUID().toString();

        clip.uid.set(generated);

        return generated;
    }

    public static Clip find(Clips clips, String uid)
    {
        if (clips == null || uid == null || uid.isEmpty())
        {
            return null;
        }

        for (Clip clip : clips.get())
        {
            if (uid.equals(clip.uid.get()))
            {
                return clip;
            }
        }

        return null;
    }
}
