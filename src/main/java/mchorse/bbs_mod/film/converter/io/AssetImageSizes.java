package mchorse.bbs_mod.film.converter.io;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.film.converter.domain.tracks.ImageSizes;
import mchorse.bbs_mod.resources.AssetProvider;
import mchorse.bbs_mod.resources.Link;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/** Sizes of the images of the installation, from the header of the file: the picture itself is not decoded. */
public final class AssetImageSizes implements ImageSizes
{
    private static final long PNG_SIGNATURE = 0x89504E470D0A1A0AL;

    private final Map<String, int[]> sizes = new HashMap<>();

    @Override
    public int[] get(String link)
    {
        return this.sizes.computeIfAbsent(link, AssetImageSizes::read);
    }

    private static int[] read(String link)
    {
        AssetProvider provider = BBSMod.getProvider();

        if (provider == null)
        {
            return null;
        }

        try (InputStream stream = provider.getAsset(Link.create(link)); DataInputStream data = new DataInputStream(stream))
        {
            if (data.readLong() != PNG_SIGNATURE)
            {
                return null;
            }

            /* Length and name of the first chunk, which always is the one with the size */
            data.readLong();

            int width = data.readInt();
            int height = data.readInt();

            return width > 0 && height > 0 ? new int[] {width, height} : null;
        }
        catch (IOException | RuntimeException exception)
        {
            return null;
        }
    }
}
