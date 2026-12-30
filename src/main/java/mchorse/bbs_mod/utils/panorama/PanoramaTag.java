package mchorse.bbs_mod.utils.panorama;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Locale;

/**
 * Writes in an MP4 or MOV file that it is a 360° video, as the players and YouTube expect it: a box in its video track. The encoder has no option for it. Zero-UI.
 */
public final class PanoramaTag
{
    private static final int HEADER = 8;
    private static final int LARGE_HEADER = 16;
    /** The index of a video of many hours has some megabytes. */
    private static final long MOST_INDEX = 1L << 30;

    private static final byte[] ID = {
        (byte) 0xFF, (byte) 0xCC, (byte) 0x82, 0x63, (byte) 0xF8, 0x55, 0x4A, (byte) 0x93, (byte) 0x88, 0x14, 0x58, 0x7A, 0x02, 0x52, 0x1F, (byte) 0xDD
    };
    private static final String TEXT = "<?xml version=\"1.0\"?><rdf:SphericalVideo xmlns:rdf=\"http://www.w3.org/1999/02/22-rdf-syntax-ns#\""
        + " xmlns:GSpherical=\"http://ns.google.com/videos/1.0/spherical/\"><GSpherical:Spherical>true</GSpherical:Spherical><GSpherical:Stitched>true</GSpherical:Stitched>"
        + "<GSpherical:StitchingSoftware>BBS CML</GSpherical:StitchingSoftware><GSpherical:ProjectionType>equirectangular</GSpherical:ProjectionType></rdf:SphericalVideo>";

    /** @param at where it starts */
    private record Box(String type, long at, long size, int header)
    {
        private long end()
        {
            return this.at + this.size;
        }

        private long content()
        {
            return this.at + this.header;
        }
    }

    private PanoramaTag()
    {}

    public static boolean isSupported(Path file)
    {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);

        return name.endsWith(".mp4") || name.endsWith(".mov");
    }

    /** The file only grows by what is written, and nothing of the video changes. */
    public static void write(Path file) throws IOException
    {
        try (FileChannel channel = FileChannel.open(file, StandardOpenOption.READ, StandardOpenOption.WRITE))
        {
            Box index = null;
            boolean before = false;

            for (long at = 0L; at < channel.size();)
            {
                Box box = readBox(channel, at);

                index = box.type.equals("moov") ? box : index;
                before |= index != null && box.type.equals("mdat");
                at = box.end();
            }

            if (index == null || index.size > MOST_INDEX)
            {
                throw new IOException("The video has no index");
            }

            byte[] old = read(channel, index.at, (int) index.size).array();
            byte[] tagged = tag(old, index.header);

            if (!before)
            {
                byte[] rest = read(channel, index.end(), (int) (channel.size() - index.end())).array();

                write(channel, ByteBuffer.wrap(tagged), index.at);
                write(channel, ByteBuffer.wrap(rest), index.at + tagged.length);

                return;
            }

            /* The pictures come after the index, so all of them move */
            move(ByteBuffer.wrap(tagged), index.header, tagged.length, tagged.length - old.length);

            Path copy = Files.createTempFile(file.toAbsolutePath().getParent(), "panorama-", ".tmp");

            try
            {
                try (FileChannel target = FileChannel.open(copy, StandardOpenOption.WRITE))
                {
                    transfer(channel, 0L, index.at, target);
                    target.position(target.size());
                    write(target, ByteBuffer.wrap(tagged), target.size());
                    transfer(channel, index.end(), channel.size(), target);
                }

                channel.close();
                Files.move(copy, file, StandardCopyOption.REPLACE_EXISTING);
            }
            finally
            {
                Files.deleteIfExists(copy);
            }
        }
    }

    private static Box readBox(FileChannel channel, long at) throws IOException
    {
        return box(read(channel, at, (int) Math.min(LARGE_HEADER, channel.size() - at)), 0, at, channel.size());
    }

    /** @param end where what it is in ends, in the same count as {@code at} */
    private static Box box(ByteBuffer buffer, int position, long at, long end) throws IOException
    {
        if (buffer.limit() - position < HEADER)
        {
            throw new EOFException("The video is cut");
        }

        long size = Integer.toUnsignedLong(buffer.getInt(position));
        String type = new String(buffer.array(), position + 4, 4, StandardCharsets.ISO_8859_1);
        int header = size == 1L ? LARGE_HEADER : HEADER;

        if (size == 1L)
        {
            size = buffer.limit() - position < LARGE_HEADER ? 0L : buffer.getLong(position + HEADER);
        }
        else if (size == 0L)
        {
            size = end - at;
        }

        if (size < header || size > end - at)
        {
            throw new IOException("The video has a broken part: " + type);
        }

        return new Box(type, at, size, header);
    }

    /** @return the index with the box at the end of its video track */
    private static byte[] tag(byte[] index, int header) throws IOException
    {
        ByteBuffer buffer = ByteBuffer.wrap(index);

        for (int at = header; at < index.length;)
        {
            Box track = box(buffer, at, at, index.length);

            if (track.type.equals("trak") && isVideo(buffer, track))
            {
                byte[] text = TEXT.getBytes(StandardCharsets.UTF_8);
                int length = HEADER + ID.length + text.length;
                ByteArrayOutputStream out = new ByteArrayOutputStream(index.length + length);

                out.write(index, 0, (int) track.end());
                out.write(ByteBuffer.allocate(HEADER).putInt(length).put("uuid".getBytes(StandardCharsets.ISO_8859_1)).array());
                out.write(ID);
                out.write(text);
                out.write(index, (int) track.end(), index.length - (int) track.end());

                byte[] tagged = out.toByteArray();
                ByteBuffer sizes = ByteBuffer.wrap(tagged);

                grow(sizes, 0, header, length);
                grow(sizes, at, track.header, length);

                return tagged;
            }

            at = (int) track.end();
        }

        throw new IOException("The file has no video");
    }

    private static void grow(ByteBuffer buffer, int at, int header, int length)
    {
        if (header == LARGE_HEADER)
        {
            buffer.putLong(at + HEADER, buffer.getLong(at + HEADER) + length);
        }
        else if (buffer.getInt(at) != 0)
        {
            buffer.putInt(at, buffer.getInt(at) + length);
        }
    }

    private static boolean isVideo(ByteBuffer buffer, Box track) throws IOException
    {
        for (int at = (int) track.content(); at < track.end();)
        {
            Box box = box(buffer, at, at, track.end());

            if (box.type.equals("mdia") && isVideo(buffer, box))
            {
                return true;
            }

            /* After the version and an empty field, what kind of track it is */
            if (box.type.equals("hdlr") && box.size >= box.header + 12 && new String(buffer.array(), (int) box.content() + 8, 4, StandardCharsets.ISO_8859_1).equals("vide"))
            {
                return true;
            }

            at = (int) box.end();
        }

        return false;
    }

    /** Moves where the index says that the pictures and the sounds are. */
    private static void move(ByteBuffer buffer, int from, int to, int by) throws IOException
    {
        for (int at = from; at < to;)
        {
            Box box = box(buffer, at, at, to);
            int content = (int) box.content();

            if (List.of("trak", "mdia", "minf", "stbl").contains(box.type))
            {
                move(buffer, content, (int) box.end(), by);
            }
            else if (box.type.equals("stco") || box.type.equals("co64"))
            {
                boolean large = box.type.equals("co64");
                int count = buffer.getInt(content + 4);

                for (int i = 0; i < count; i++)
                {
                    int place = content + 8 + i * (large ? 8 : 4);
                    long moved = (large ? buffer.getLong(place) : Integer.toUnsignedLong(buffer.getInt(place))) + by;

                    if (large)
                    {
                        buffer.putLong(place, moved);
                    }
                    else if (moved >>> 32 == 0L)
                    {
                        buffer.putInt(place, (int) moved);
                    }
                    else
                    {
                        throw new IOException("The video is too big to be tagged");
                    }
                }
            }

            at = (int) box.end();
        }
    }

    private static ByteBuffer read(FileChannel channel, long at, int length) throws IOException
    {
        ByteBuffer buffer = ByteBuffer.allocate(length);

        while (buffer.hasRemaining())
        {
            int count = channel.read(buffer, at + buffer.position());

            if (count < 0)
            {
                throw new EOFException("The video is cut");
            }
        }

        return buffer.flip();
    }

    private static void write(FileChannel channel, ByteBuffer buffer, long at) throws IOException
    {
        long start = at;

        while (buffer.hasRemaining())
        {
            start += channel.write(buffer, start);
        }
    }

    private static void transfer(FileChannel from, long start, long end, FileChannel to) throws IOException
    {
        to.position(to.size());

        for (long at = start; at < end;)
        {
            at += from.transferTo(at, end - at, to);
        }
    }
}
