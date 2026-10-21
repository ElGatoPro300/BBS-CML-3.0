package mchorse.bbs_mod.cubic.model.loaders;

import mchorse.bbs_mod.cubic.model.ModelManager;
import mchorse.bbs_mod.resources.Link;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

import javax.imageio.ImageIO;

/** Resolves each imported material once and registers it with model hot reload. */
final class MineimatorTextureAssets
{
    private final String id;
    private final ModelManager models;
    private final Link parent;
    private final Collection<Link> links;
    private final Map<String, BufferedImage> images = new HashMap<>();
    private final Map<String, Link> textures = new HashMap<>();

    MineimatorTextureAssets(String id, ModelManager models, Link parent, Collection<Link> links)
    {
        this.id = id;
        this.models = models;
        this.parent = parent;
        this.links = links;
    }

    BufferedImage image(String name)
    {
        if (this.images.containsKey(name)) return this.images.get(name);
        Link link = MineimatorModelLoader.resolve(this.parent, name, this.links);
        BufferedImage image = null;
        if (link != null)
        {
            this.models.registerDependency(this.id, link);
            try (InputStream stream = this.models.provider.getAsset(link))
            {
                image = ImageIO.read(stream);
            }
            catch (IOException exception)
            {
                throw new UncheckedIOException(exception);
            }
        }
        this.images.put(name, image);
        this.textures.put(name, link == null ? Link.bbs("textures/error.png") : link);

        return image;
    }

    Map<String, Link> groups(Map<String, String> names, String rootName, Link root)
    {
        Map<String, Link> result = new HashMap<>();
        for (Map.Entry<String, String> entry : names.entrySet())
        {
            String name = entry.getValue();
            result.put(entry.getKey(), name.equals(rootName) && root != null ? root
                : this.textures.getOrDefault(name, Link.bbs("textures/error.png")));
        }

        return Map.copyOf(result);
    }
}
