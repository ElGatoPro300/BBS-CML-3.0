package mchorse.bbs_mod.utils.skin;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Downloads a skin as it is, as long as it is a small PNG file from the web. */
public class SkinDownloader
{
    public static final int MAX_BYTES = 256 * 1024;

    private static final int CONNECT_TIMEOUT_MS = 5000;
    private static final int READ_TIMEOUT_MS = 15000;
    private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};

    public byte[] downloadSkin(String skinUrl) throws IOException
    {
        URL url = new URL(skinUrl);
        String protocol = url.getProtocol();

        if (!protocol.equals("https") && !protocol.equals("http"))
        {
            throw new IOException("Only web addresses can be used: " + skinUrl);
        }

        HttpURLConnection connection = (HttpURLConnection) url.openConnection();

        connection.setRequestMethod("GET");
        connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
        connection.setReadTimeout(READ_TIMEOUT_MS);

        try (InputStream stream = connection.getInputStream())
        {
            byte[] bytes = stream.readNBytes(MAX_BYTES + 1);

            if (bytes.length > MAX_BYTES)
            {
                throw new IOException("The skin is bigger than " + MAX_BYTES / 1024 + " KiB");
            }

            if (!isPng(bytes))
            {
                throw new IOException("The skin is not a PNG file");
            }

            return bytes;
        }
    }

    private static boolean isPng(byte[] bytes)
    {
        if (bytes.length < PNG_SIGNATURE.length)
        {
            return false;
        }

        for (int i = 0; i < PNG_SIGNATURE.length; i++)
        {
            if (bytes[i] != PNG_SIGNATURE[i])
            {
                return false;
            }
        }

        return true;
    }
}
