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
        ModelScene.Surface surface = material.surface();
        BufferedImage packed = decode(surface.specularImage());
        BufferedImage combined = decode(metallicRoughness);
        BufferedImage roughness = decode(surface.roughnessImage());
        BufferedImage metalness = decode(surface.metalnessImage());
        BufferedImage emission = decode(surface.emissiveImage());
        BufferedImage image = new BufferedImage(Math.max(width(packed, combined, roughness, metalness, emission), 1),
            Math.max(height(packed, combined, roughness, metalness, emission), 1), BufferedImage.TYPE_INT_ARGB);

        for (int y = 0; y < image.getHeight(); y++)
        {
            for (int x = 0; x < image.getWidth(); x++)
            {
                float u = (x + 0.5F) / image.getWidth();
                float v = (y + 0.5F) / image.getHeight();
                int pixel = sample(combined, u, v);
                float rough = roughness == null ? ((pixel >> 8) & 255) / 255F : (sample(roughness, u, v) & 255) / 255F;
                float metal = metalness == null ? (pixel & 255) / 255F : (sample(metalness, u, v) & 255) / 255F;
                int smoothness = byteValue(1F - rough * material.roughnessFactor());
                int reflectance = metal * material.metallicFactor() >= 0.5F ? 230 : 10;
                int blue = 0;
                int alpha = 255;

                if (packed != null)
                {
                    int spec = sample(packed, u, v);
                    if (surface.packedSpecular())
                    {
                        smoothness = (spec >> 16) & 255;
                        reflectance = (spec >> 8) & 255;
                        blue = spec & 255;
                        alpha = spec >>> 24;
                    }
                    else reflectance = Math.min(229, (spec >> 16) & 255);
                }

                float[] factor = surface.emission();
                int emissive = sample(emission, u, v);
                float intensity = Math.max(((emissive >> 16) & 255) / 255F * factor[0],
                    Math.max(((emissive >> 8) & 255) / 255F * factor[1], (emissive & 255) / 255F * factor[2]));
                if (intensity > 0F) alpha = Math.min(254, byteValue(intensity));
                image.setRGB(x, y, alpha << 24 | smoothness << 16 | reflectance << 8 | blue);
            }
        }

        return png(image);
    }

    public static byte[] normal(ModelScene.Material material, float intensity) throws IOException
    {
        BufferedImage image = decode(material.normalImage());
        if (image == null) return null;
        float scale = Math.max(0F, intensity * material.surface().normalScale());

        for (int y = 0; y < image.getHeight(); y++)
        {
            for (int x = 0; x < image.getWidth(); x++)
            {
                int pixel = image.getRGB(x, y);
                int red = Math.max(0, Math.min(255, Math.round(128F + (((pixel >> 16) & 255) - 128F) * scale)));
                int green = Math.max(0, Math.min(255, Math.round(128F + (((pixel >> 8) & 255) - 128F) * scale)));
                /* LabPBR companion maps carry AO and height in B/A; normal strength must not destroy those channels. */
                image.setRGB(x, y, (pixel & 0xFF0000FF) | red << 16 | green << 8);
            }
        }
        return png(image);
    }

    public static byte[] emission(ModelScene.Material material) throws IOException
    {
        float[] factor = material.surface().emission();
        if (factor[0] <= 0F && factor[1] <= 0F && factor[2] <= 0F) return null;
        BufferedImage source = decode(material.surface().emissiveImage());
        BufferedImage alpha = decode(baseColor(material));
        BufferedImage image = new BufferedImage(width(source, alpha), height(source, alpha), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < image.getHeight(); y++)
        {
            for (int x = 0; x < image.getWidth(); x++)
            {
                float u = (x + 0.5F) / image.getWidth();
                float v = (y + 0.5F) / image.getHeight();
                int pixel = sample(source, u, v);
                image.setRGB(x, y, (sample(alpha, u, v) & 0xFF000000) | channel((pixel >> 16) & 255, factor[0]) << 16
                    | channel((pixel >> 8) & 255, factor[1]) << 8 | channel(pixel & 255, factor[2]));
            }
        }
        return png(image);
    }

    private static BufferedImage decode(byte[] bytes) throws IOException
    {
        if (bytes == null) return null;
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
        if (image == null) throw new IOException("Unsupported material image encoding");
        return image;
    }

    private static int width(BufferedImage... images)
    {
        int size = 1;
        for (BufferedImage image : images) if (image != null) size = Math.max(size, image.getWidth());
        return size;
    }

    private static int height(BufferedImage... images)
    {
        int size = 1;
        for (BufferedImage image : images) if (image != null) size = Math.max(size, image.getHeight());
        return size;
    }

    private static int sample(BufferedImage image, float u, float v)
    {
        return image == null ? -1 : image.getRGB(Math.min(image.getWidth() - 1, (int) (u * image.getWidth())), Math.min(image.getHeight() - 1, (int) (v * image.getHeight())));
    }

    private static int byteValue(float value)
    {
        return Math.round(Math.max(0F, Math.min(1F, value)) * 255F);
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
