package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureUploadState;
import mchorse.bbs_mod.modifiers.pbr.LabPbrMath;
import mchorse.bbs_mod.modifiers.pbr.PbrFormat;
import mchorse.bbs_mod.modifiers.pbr.PbrValues;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.resources.PbrLinks;
import mchorse.bbs_mod.utils.resources.Pixels;

import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.server.packs.resources.ResourceManager;

import net.irisshaders.iris.pbr.loader.PBRTextureLoader;
import net.irisshaders.iris.pbr.texture.PBRType;
import net.irisshaders.iris.targets.backed.NativeImageBackedSingleColorTexture;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import java.util.Iterator;
import java.util.LinkedHashMap;

/**
 * Serves procedural LabPBR specular (1x1) and luminance-derived relief normal maps for
 * {@link IrisPbrConstWrapper} without requiring external {@code _s}/{@code _n} files.
 * When {@code relief == 0}, falls back to the regular {@code _n.png} file via {@link PbrLinks}.
 *
 * <p>Adapted from BBS FS (https://github.com/Wemppy4/bbs-fs), Copyright (c) 2025 McHorse, Copyright (c) 2026 Wemppy, MIT; see licenses/bbs-fs.md.</p>
 */
public class IrisPbrConstLoader implements PBRTextureLoader<AbstractTexture>
{
    private static final int MAX_NORMAL_CACHE = 16;

    private NativeImageBackedSingleColorTexture defaultNormalTexture;
    private final LinkedHashMap<String, Texture> normalCache = new LinkedHashMap<>(16, 0.75F, true);

    @Override
    public void load(AbstractTexture abstractTexture, ResourceManager resourceManager, PBRTextureLoader.PBRTextureConsumer pbrTextureConsumer)
    {
        if (!(abstractTexture instanceof IrisPbrConstWrapper wrapper))
        {
            return;
        }

        PbrValues values = wrapper.values;

        pbrTextureConsumer.acceptSpecularTexture(new StaticTexture(this.makeSpecular(values)));

        if (values.relief() > 0F)
        {
            String cacheKey = wrapper.albedo + "#" + values.format().id + "#" + Math.round(values.relief() * 255F);
            Texture normal = this.normalCache.get(cacheKey);

            if (normal == null)
            {
                normal = this.makeNormal(wrapper.albedo, values.format(), values.relief());

                if (normal != null)
                {
                    this.normalCache.put(cacheKey, normal);
                    this.evictOverflowNormals();
                }
            }

            if (normal != null)
            {
                pbrTextureConsumer.acceptNormalTexture(new SharedTexture(normal));

                return;
            }
        }

        if (this.defaultNormalTexture == null)
        {
            this.defaultNormalTexture = new NativeImageBackedSingleColorTexture(PBRType.NORMAL.getDefaultValue());
        }

        Link normalKey = PbrLinks.suffixed(wrapper.albedo, PbrLinks.NORMAL);

        pbrTextureConsumer.acceptNormalTexture(new IrisTextureWrapper(normalKey, this.defaultNormalTexture, -1));
    }

    public void clearCache()
    {
        for (Texture texture : this.normalCache.values())
        {
            texture.delete();
        }

        this.normalCache.clear();
    }

    private void evictOverflowNormals()
    {
        Iterator<Texture> iterator = this.normalCache.values().iterator();

        while (this.normalCache.size() > MAX_NORMAL_CACHE && iterator.hasNext())
        {
            iterator.next().delete();
            iterator.remove();
        }
    }

    private Texture makeSpecular(PbrValues values)
    {
        int[] rgba = LabPbrMath.packSpecularRgba(values.format(), values.smoothness(), values.metallic(), values.sss(), values.emission());
        Pixels pixels = Pixels.fromSize(1, 1);

        pixels.setColor(0, 0, new Color(rgba[0] / 255F, rgba[1] / 255F, rgba[2] / 255F, rgba[3] / 255F));
        pixels.rewindBuffer();

        return Texture.textureFromPixels(pixels, GL11.GL_NEAREST);
    }

    private Texture makeNormal(Link albedoLink, PbrFormat format, float relief)
    {
        Pixels albedo = null;

        try
        {
            albedo = BBSModClient.getTextures().getPixels(albedoLink);

            if (albedo == null || albedo.width <= 0 || albedo.height <= 0)
            {
                return null;
            }

            int width = albedo.width;
            int height = albedo.height;
            float[] luminance = new float[width * height];

            for (int y = 0; y < height; y++)
            {
                for (int x = 0; x < width; x++)
                {
                    Color color = albedo.getColor(x, y);

                    luminance[x + y * width] = (color.r + color.g + color.b) / 3F;
                }
            }

            int[] argb = LabPbrMath.deriveNormalMapArgb(format, luminance, width, height, relief);
            Pixels normal = Pixels.fromSize(width, height);
            Color pixel = new Color();

            for (int y = 0; y < height; y++)
            {
                int row = y * width;

                for (int x = 0; x < width; x++)
                {
                    int packed = argb[x + row];

                    pixel.set(
                        ((packed >> 16) & 0xFF) / 255F,
                        ((packed >> 8) & 0xFF) / 255F,
                        (packed & 0xFF) / 255F,
                        ((packed >>> 24) & 0xFF) / 255F
                    );
                    normal.setColor(x, y, pixel);
                }
            }

            normal.rewindBuffer();

            try (TextureUploadState state = new TextureUploadState())
            {
                Texture texture = Texture.textureFromPixels(normal, GL11.GL_NEAREST);

                /* Iris supplies a mipmapped sampler, but procedural relief only defines the base image. */
                texture.bind();
                texture.setParameter(GL12.GL_TEXTURE_MAX_LEVEL, 0);

                return texture;
            }
        }
        catch (Exception e)
        {
            return null;
        }
        finally
        {
            if (albedo != null)
            {
                albedo.delete();
            }
        }
    }

    /** Non-owning wrapper so cached normal maps outlive Iris holder rebuilds. */
    public static class SharedTexture extends IrisRawTexture
    {
        private final Texture texture;

        public SharedTexture(Texture texture)
        {
            this.texture = texture;
        }

        @Override
        public int getGlId()
        {
            return this.texture.id;
        }

        @Override
        public void close()
        {}
    }

    /** Owning wrapper whose GL texture is deleted when Iris closes the PBR holder. */
    public static class StaticTexture extends IrisRawTexture
    {
        private final Texture texture;

        public StaticTexture(Texture texture)
        {
            this.texture = texture;
        }

        @Override
        public int getGlId()
        {
            return this.texture.id;
        }

        @Override
        public void close()
        {
            this.texture.delete();
        }
    }
}
