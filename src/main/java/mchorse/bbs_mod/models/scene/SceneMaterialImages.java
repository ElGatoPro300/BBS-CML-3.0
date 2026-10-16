package mchorse.bbs_mod.models.scene;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import javax.imageio.ImageIO;

/** Converts material factors and glTF PBR channels into ordinary cached texture assets. */
public final class SceneMaterialImages
{
    private SceneMaterialImages()
    {}

    public static byte[] baseColor(ModelScene.Material material) throws IOException
    {
        BufferedImage image = material.baseColorImage() == null ? new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB)
            : ImageIO.read(new ByteArrayInputStream(material.baseColorImage()));
        if (image == null) throw new IOException("Unsupported scene texture encoding");
        if (material.baseColorImage() == null) image.setRGB(0, 0, -1);
        float[] factor = material.color();

        for (int y = 0; y < image.getHeight(); y++)
        {
            for (int x = 0; x < image.getWidth(); x++)
            {
                int color = image.getRGB(x, y);
                int alpha = Math.round(((color >>> 24) & 255) * factor[3]);
                if (material.alphaMode().equals("OPAQUE")) alpha = 255;
                if (material.alphaMode().equals("MASK")) alpha = alpha / 255F >= material.alphaCutoff() ? 255 : 0;
                int red = channel((color >> 16) & 255, factor[0]);
                int green = channel((color >> 8) & 255, factor[1]);
                int blue = channel(color & 255, factor[2]);
                image.setRGB(x, y, alpha << 24 | red << 16 | green << 8 | blue);
            }
        }

        return png(image);
    }

    public static byte[] specular(ModelScene.Material material) throws IOException
    {
        byte[] metallicRoughness = material.metallicRoughnessImage();
        BufferedImage image = metallicRoughness == null ? new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB) : ImageIO.read(new ByteArrayInputStream(metallicRoughness));
        if (image == null) throw new IOException("Unsupported metallic/roughness image");
        if (metallicRoughness == null) image.setRGB(0, 0, -1);

        for (int y = 0; y < image.getHeight(); y++)
        {
            for (int x = 0; x < image.getWidth(); x++)
            {
                int pixel = image.getRGB(x, y);
                int smoothness = Math.round(255F - ((pixel >> 8) & 255) * material.roughnessFactor());
                int reflectance = (pixel & 255) * material.metallicFactor() >= 128F ? 230 : 10;
                image.setRGB(x, y, 0xFF000000 | smoothness << 16 | reflectance << 8);
            }
        }

        return png(image);
    }

    private static int channel(int encoded, float multiplier)
    {
        double value = encoded / 255D;
        double linear = value <= 0.04045D ? value / 12.92D : Math.pow((value + 0.055D) / 1.055D, 2.4D);
        linear = Math.max(0D, Math.min(1D, linear * multiplier));
        double result = linear <= 0.0031308D ? linear * 12.92D : 1.055D * Math.pow(linear, 1D / 2.4D) - 0.055D;

        return (int) Math.round(result * 255D);
    }

    private static byte[] png(BufferedImage image) throws IOException
    {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(image, "png", bytes);

        return bytes.toByteArray();
    }
}
