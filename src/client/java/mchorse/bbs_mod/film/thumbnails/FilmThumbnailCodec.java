package mchorse.bbs_mod.film.thumbnails;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.Iterator;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/** Bounded PNG encoding and decoding; no rendering or document access. */
public final class FilmThumbnailCodec
{
    public static final int MAX_EDGE = 320;
    /** Base64 is ASCII and must fit StringType's modified-UTF storage limit. */
    public static final int MAX_ENCODED_LENGTH = 60000;

    public static String encode(byte[] rgba, int width, int height) throws IOException
    {
        BufferedImage image = createImage(rgba, width, height);
        while (true)
        {
            String encoded = Base64.getEncoder().encodeToString(writePng(image));
            if (encoded.length() <= MAX_ENCODED_LENGTH)
            {
                return encoded;
            }
            BufferedImage reduced = new BufferedImage(Math.max(1, image.getWidth() * 3 / 4),
                Math.max(1, image.getHeight() * 3 / 4), BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics = reduced.createGraphics();
            try
            {
                graphics.drawImage(image, 0, 0, reduced.getWidth(), reduced.getHeight(), null);
            }
            finally
            {
                graphics.dispose();
            }
            image = reduced;
        }
    }

    /** Encodes pixels read from OpenGL (the first row is the bottom one) as an opaque PNG, with no limit of size. */
    public static byte[] toPng(ImageData pixels) throws IOException
    {
        return writePng(createImage(pixels.rgba(), pixels.width(), pixels.height()));
    }

    private static BufferedImage createImage(byte[] rgba, int width, int height)
    {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < height; y++)
        {
            for (int x = 0; x < width; x++)
            {
                int i = ((height - y - 1) * width + x) * 4;
                image.setRGB(x, y, (rgba[i] & 255) << 16 | (rgba[i + 1] & 255) << 8 | rgba[i + 2] & 255);
            }
        }

        return image;
    }

    private static byte[] writePng(BufferedImage image) throws IOException
    {
        ByteArrayOutputStream output = new ByteArrayOutputStream();

        ImageIO.write(image, "png", output);

        return output.toByteArray();
    }

    public static ImageData decode(String encoded) throws IOException
    {
        if (encoded == null || encoded.isEmpty() || encoded.length() > MAX_ENCODED_LENGTH)
        {
            return null;
        }
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(encoded))))
        {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext())
            {
                return null;
            }
            ImageReader reader = readers.next();
            try
            {
                reader.setInput(input);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < 1 || height < 1 || width > MAX_EDGE || height > MAX_EDGE)
                {
                    return null;
                }
                BufferedImage image = reader.read(0);
                byte[] rgba = new byte[width * height * 4];
                for (int y = 0; y < height; y++)
                {
                    for (int x = 0; x < width; x++)
                    {
                        int color = image.getRGB(x, y);
                        int i = (y * width + x) * 4;
                        rgba[i] = (byte) (color >> 16);
                        rgba[i + 1] = (byte) (color >> 8);
                        rgba[i + 2] = (byte) color;
                        rgba[i + 3] = (byte) 255;
                    }
                }
                return new ImageData(width, height, rgba);
            }
            finally
            {
                reader.dispose();
            }
        }
        catch (IllegalArgumentException exception)
        {
            return null;
        }
    }

    private FilmThumbnailCodec()
    {}

    public record ImageData(int width, int height, byte[] rgba)
    {}
}
