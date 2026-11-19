package mchorse.bbs_mod.collab.network;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Payload codec used by collaboration crushers.
 *
 * <p>Large payloads are gzip-compressed before chunking while small payloads stay raw to avoid
 * unnecessary CPU overhead. A 1-byte header identifies the format.</p>
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class PacketCompression
{
    private static final Logger LOGGER = LoggerFactory.getLogger(PacketCompression.class);

    private static final int FLAG_RAW = 0;
    private static final int FLAG_GZIP = 1;
    private static final int COMPRESS_THRESHOLD = 1024 * 1024;
    private static final int MAX_DECOMPRESSED = 256 * 1024 * 1024;

    private PacketCompression()
    {}

    public static byte[] encode(byte[] bytes)
    {
        if (bytes == null || bytes.length == 0)
        {
            /* Keep empty payloads empty so PacketCrusher's null sentinel remains intact. */
            return bytes;
        }

        if (bytes.length >= COMPRESS_THRESHOLD)
        {
            try
            {
                ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(64, bytes.length / 8));

                out.write(FLAG_GZIP);

                try (GZIPOutputStream gzip = new GZIPOutputStream(out))
                {
                    gzip.write(bytes);
                }

                byte[] compressed = out.toByteArray();

                if (compressed.length < bytes.length + 1)
                {
                    return compressed;
                }
            }
            catch (IOException e)
            {
                LOGGER.warn("Failed to compress collab payload of {} bytes", bytes.length, e);
            }
        }

        byte[] raw = new byte[bytes.length + 1];

        raw[0] = FLAG_RAW;
        System.arraycopy(bytes, 0, raw, 1, bytes.length);

        return raw;
    }

    public static byte[] decode(byte[] bytes)
    {
        if (bytes == null || bytes.length == 0)
        {
            return bytes;
        }

        int flag = bytes[0] & 0xFF;

        if (flag == FLAG_GZIP)
        {
            try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(bytes, 1, bytes.length - 1)))
            {
                return readAll(gzip);
            }
            catch (IOException e)
            {
                LOGGER.warn("Failed to decompress collab payload", e);

                return new byte[0];
            }
        }

        if (flag == FLAG_RAW)
        {
            byte[] raw = new byte[bytes.length - 1];

            System.arraycopy(bytes, 1, raw, 0, raw.length);

            return raw;
        }

        /* Unknown flag: raw payload from a sender without the format header. */
        return bytes;
    }

    private static byte[] readAll(InputStream stream) throws IOException
    {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;

        while ((read = stream.read(buffer)) >= 0)
        {
            if (out.size() > MAX_DECOMPRESSED - read)
            {
                throw new IOException("Decompressed payload exceeds " + MAX_DECOMPRESSED + " bytes");
            }

            out.write(buffer, 0, read);
        }

        return out.toByteArray();
    }
}
