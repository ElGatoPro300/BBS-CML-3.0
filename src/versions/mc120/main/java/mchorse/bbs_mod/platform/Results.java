package mchorse.bbs_mod.platform;

import com.mojang.serialization.DataResult;

/** What a codec gives, or the exception of why it could not. */
public final class Results
{
    private Results()
    {}

    public static <T> T orThrow(DataResult<T> result)
    {
        return result.getOrThrow(false, (message) ->
        {
            throw new IllegalStateException(message);
        });
    }
}
