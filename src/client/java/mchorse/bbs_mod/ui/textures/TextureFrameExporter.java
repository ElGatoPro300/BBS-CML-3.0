package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.resources.Pixels;

import java.io.File;
import java.io.IOException;

/** Validates the entire frame range before writing any files. */
public final class TextureFrameExporter
{
    private TextureFrameExporter()
    {}

    public static void export(Link link, Pixels pixels, int frames, int width, int height, int stepX, int stepY) throws IOException
    {
        if (pixels == null || frames < 1 || frames > 4096 || width < 1 || height < 1 || stepX < 0 || stepY < 0
            || width + (long) stepX * (frames - 1) > pixels.width
            || height + (long) stepY * (frames - 1) > pixels.height)
        {
            throw new IOException("Invalid texture frame range");
        }

        File source = TextureFiles.file(link);

        if (source == null || !TextureFiles.canModify(link))
        {
            throw new IOException("Texture source is not writable");
        }

        String base = StringUtils.removeExtension(source.getName());

        for (int i = 0; i < frames; i++)
        {
            if (new File(source.getParentFile(), base + "_" + (i + 1) + ".png").exists())
            {
                throw new IOException("Frame destination already exists");
            }
        }

        for (int i = 0; i < frames; i++)
        {
            File file = new File(source.getParentFile(), base + "_" + (i + 1) + ".png");
            Pixels frame = Pixels.fromSize(width, height);

            try
            {
                int x = stepX * i;
                int y = stepY * i;

                frame.drawPixels(pixels, 0, 0, width, height, x, y, x + width, y + height);
                TextureFiles.writePixels(frame, file, false);
            }
            finally
            {
                frame.delete();
            }
        }
    }
}
