package mchorse.bbs_mod.cubic.model.loaders;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.animation.Animations;
import mchorse.bbs_mod.cubic.model.ModelManager;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.models.mineimator.MineimatorModelReader;
import mchorse.bbs_mod.models.mineimator.MineimatorObjectState;
import mchorse.bbs_mod.resources.Link;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;

import javax.imageio.ImageIO;

public final class MineimatorModelLoader implements IModelLoader
{
    @Override
    public ModelInstance load(String id, ModelManager models, Link model, Collection<Link> links, MapType config)
    {
        Link source = IModelLoader.getLink(model.combine("model.mimodel"), links, link -> link.path.toLowerCase(Locale.ROOT).endsWith(".mimodel"));
        Link object = IModelLoader.getLink(model.combine("model.miobject"), links, link -> link.path.toLowerCase(Locale.ROOT).endsWith(".miobject"));
        if (source == null && object == null) return null;

        try
        {
            Map<String, JsonObject> states = Map.of();
            if (object != null)
            {
                byte[] objectBytes;
                try (InputStream stream = models.provider.getAsset(object)) { objectBytes = stream.readAllBytes(); }
                String filename = MineimatorObjectState.modelFile(objectBytes).replace('\\', '/');
                Link referenced = filename.isEmpty() ? null : resolve(object.parent(), filename, links);
                if (!filename.isEmpty() && referenced == null) throw new IllegalArgumentException("Missing referenced Mine-imator model: " + filename);
                if (referenced != null) source = referenced;
                if (source == null) throw new IllegalArgumentException("Missing referenced Mine-imator model: " + filename);
                if (referenced != null && source.equals(referenced)) states = MineimatorObjectState.read(objectBytes);
                models.registerDependency(id, object);
            }
            byte[] bytes;
            try (InputStream stream = models.provider.getAsset(source)) { bytes = stream.readAllBytes(); }
            JsonObject document = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            String textureName = document.has("texture") ? document.get("texture").getAsString().replace('\\', '/') : "model.png";
            Link texture = resolve(source.parent(),textureName,links);
            if (texture == null) texture = IModelLoader.getLink(model.combine("model.png"), links, ".png");
            BufferedImage image = null;
            models.registerDependency(id, source);

            if (texture != null)
            {
                models.registerDependency(id, texture);
                try (InputStream pixels = models.provider.getAsset(texture)) { image = ImageIO.read(pixels); }
            }

            MineimatorTextureAssets materials = new MineimatorTextureAssets(id, models, source.parent(), links);
            MolangParser parser = models.createParser();
            MineimatorModelReader.Result result = MineimatorModelReader.read(bytes, parser, image, states, materials::image);
            ModelInstance instance = new ModelInstance(id, result.model(), new Animations(parser), texture);
            Map<String, Link> textures = materials.groups(result.textures(), result.texture(), texture);
            Link rootTexture = texture;
            instance.materialTextures = textures.values().stream().allMatch(link -> link.equals(rootTexture)) ? Map.of() : textures;
            instance.materialOwners = result.textureOwners();
            instance.applyConfig(config);

            return instance;
        }
        catch (Exception exception)
        {
            System.err.println("Failed to load Mine-imator model " + source + ": " + exception.getMessage());
            return null;
        }
    }

    static Link resolve(Link parent, String name, Collection<Link> links)
    {
        String path = Path.of(parent.path).resolve(name).normalize().toString().replace('\\','/');
        Link exact = new Link(parent.source,path);
        if (links.contains(exact)) return exact;
        String basename = name.substring(name.lastIndexOf('/')+1);
        Link found = null;

        for (Link link : links)
        {
            if (link.path.toLowerCase(Locale.ROOT).endsWith("/"+basename.toLowerCase(Locale.ROOT)))
            {
                if (found != null) return null;
                found = link;
            }
        }

        return found;
    }
}
