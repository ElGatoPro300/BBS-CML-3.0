package mchorse.bbs_mod.film.capture;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** The length of an Ogg Vorbis file, read from its own headers: the sample rate is in the first header and the samples are in the last page. Pure Java. */
public final class OggLength
{
    private static final byte[] VORBIS_ID = {1, 'v', 'o', 'r', 'b', 'i', 's'};
    private static final byte[] OGG_PAGE = {'O', 'g', 'g', 'S'};

    private OggLength()
    {}

    /** @return the seconds the file lasts, or 0 when it cannot be read */
    public static double seconds(byte[] bytes)
    {
        int id = indexOf(bytes, VORBIS_ID);
        int last = lastIndexOf(bytes, OGG_PAGE);

        if (id < 0 || last < 0 || id + 16 > bytes.length || last + 14 > bytes.length)
        {
            return 0D;
        }

        long rate = ByteBuffer.wrap(bytes, id + 12, 4).order(ByteOrder.LITTLE_ENDIAN).getInt() & 0xFFFFFFFFL;
        long samples = ByteBuffer.wrap(bytes, last + 6, 8).order(ByteOrder.LITTLE_ENDIAN).getLong();

        return rate <= 0L || samples <= 0L ? 0D : samples / (double) rate;
    }

    private static int indexOf(byte[] bytes, byte[] pattern)
    {
        for (int i = 0; i <= bytes.length - pattern.length; i++)
        {
            if (matches(bytes, pattern, i))
            {
                return i;
            }
        }

        return -1;
    }

    private static int lastIndexOf(byte[] bytes, byte[] pattern)
    {
        for (int i = bytes.length - pattern.length; i >= 0; i--)
        {
            if (matches(bytes, pattern, i))
            {
                return i;
            }
        }

        return -1;
    }

    private static boolean matches(byte[] bytes, byte[] pattern, int at)
    {
        for (int j = 0; j < pattern.length; j++)
        {
            if (bytes[at + j] != pattern[j])
            {
                return false;
            }
        }

        return true;
    }
}
