package mchorse.bbs_mod.film.converter.io.mineimator;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/** Reads how wide a video is for its height from the header of an MP4 or a QuickTime file, without decoding it. */
final class MineimatorVideoSize
{
    private static final int HEADER = 8;
    private static final int SIZE = 8;

    private MineimatorVideoSize()
    {}

    /** @param fallback the one of a file of another kind */
    static double getRatio(Path file, double fallback)
    {
        try (RandomAccessFile stream = new RandomAccessFile(file.toFile(), "r"))
        {
            double ratio = find(stream, 0L, stream.length());

            return ratio > 0D ? ratio : fallback;
        }
        catch (IOException exception)
        {
            return fallback;
        }
    }

    /** Goes through the boxes of a part of the file, into the ones that hold the track, or 0 when no track has a size. */
    private static double find(RandomAccessFile stream, long from, long to) throws IOException
    {
        for (long at = from; at + HEADER <= to; )
        {
            stream.seek(at);

            long size = Integer.toUnsignedLong(stream.readInt());
            byte[] name = new byte[4];

            stream.readFully(name);

            long start = at + HEADER;

            if (size == 1L)
            {
                size = stream.readLong();
                start += Long.BYTES;
            }

            long end = size == 0L ? to : at + size;

            if (end <= start || end > to)
            {
                return 0D;
            }

            String type = new String(name, StandardCharsets.US_ASCII);
            double ratio = 0D;

            if (type.equals("moov") || type.equals("trak"))
            {
                ratio = find(stream, start, end);
            }
            else if (type.equals("tkhd"))
            {
                /* Its last two numbers are the width and the height, both with 16 bits after the point */
                stream.seek(end - SIZE);

                double width = stream.readInt();
                double height = stream.readInt();

                ratio = width > 0D && height > 0D ? width / height : 0D;
            }

            if (ratio > 0D)
            {
                return ratio;
            }

            at = end;
        }

        return 0D;
    }
}
