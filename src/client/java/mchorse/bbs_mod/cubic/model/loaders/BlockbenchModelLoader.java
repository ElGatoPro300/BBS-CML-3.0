package mchorse.bbs_mod.cubic.model.loaders;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.cubic.data.animation.Animations;
import mchorse.bbs_mod.cubic.model.ModelManager;
import mchorse.bbs_mod.cubic.model.scene.SceneTextureCache;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.models.blockbench.BlockbenchAnimationReader;
import mchorse.bbs_mod.models.blockbench.BlockbenchDocument;
import mchorse.bbs_mod.models.blockbench.BlockbenchModelReader;
import mchorse.bbs_mod.resources.Link;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Loads the project file of Blockbench, with the textures it has inside. */
public final class BlockbenchModelLoader implements IModelLoader
{
    private static final String SUFFIX = ".bbmodel";
    private static final String MISSING = "textures/error.png";

    /** The name of a texture as one of a folder. */
    public static String materialFolder(String name)
    {
        String folder = name.replaceAll("[^\\p{L}\\p{N} _()-]", "_").trim();

        return folder.isEmpty() ? "texture" : folder;
    }

    @Override
    public ModelInstance load(String id, ModelManager models, Link model, Collection<Link> links, MapType config)
    {
        Link source = IModelLoader.getLink(model.combine("model" + SUFFIX), links, SUFFIX);

        if (source == null)
        {
            return null;
        }

        models.registerDependency(id, source);

        try (InputStream stream = models.provider.getAsset(source))
        {
            MolangParser parser = models.createParser();
            BlockbenchDocument document = BlockbenchDocument.read(stream.readAllBytes());
            BlockbenchModelReader.Result result = BlockbenchModelReader.read(document, parser);

            if (result.model().topGroups.isEmpty())
            {
                return null;
            }

            if (!result.skipped().isEmpty())
            {
                System.out.println("Blockbench model " + source + " has elements that are not supported: " + result.skipped());
            }

            Link texture = this.findMainTexture(id, models, model, source, links, document, result.main());
            ModelInstance instance = new ModelInstance(id, result.model(), new Animations(parser), texture);

            instance.blockbenchProject = source;
            this.fillAnimations(models, source, document, result, instance.animations, config);
            this.fillMaterials(id, models, source, links, document, result, instance);
            instance.applyConfig(config);

            return instance;
        }
        catch (Exception exception)
        {
            System.err.println("Failed to load Blockbench model " + source + ": " + exception.getMessage());

            return null;
        }
    }

    /** The animations of the project, and the ones of other files that the config of the model asks for. */
    private void fillAnimations(ModelManager models, Link source, BlockbenchDocument document, BlockbenchModelReader.Result result, Animations animations, MapType config)
    {
        int failed = BlockbenchAnimationReader.read(document, result.bones(), animations);

        if (failed > 0)
        {
            System.out.println("Blockbench model " + source + " has " + failed + " animation values that could not be read");
        }

        for (Animation animation : CubicModelLoader.loadExternalAnimations(models, config).getAll())
        {
            animations.add(animation);
        }
    }

    /** A {@code model.png} in the folder replaces the texture of the project, as in the other formats. */
    private Link findMainTexture(String id, ModelManager models, Link model, Link source, Collection<Link> links, BlockbenchDocument document, int main) throws IOException
    {
        Link own = model.combine("model.png");

        if (links.contains(own))
        {
            models.registerDependency(id, own);

            return main < 0 ? own : this.animate(id, models, links, own, document.textures.get(main));
        }

        Link texture = main < 0 ? null : this.findTexture(id, models, source, links, document.textures.get(main));

        return texture == null ? IModelLoader.getLink(own, links, ".png") : texture;
    }

    /** The PNG beside the project with the name of the texture, or else the one inside of the project. */
    private Link findTexture(String id, ModelManager models, Link source, Collection<Link> links, BlockbenchDocument.Texture texture) throws IOException
    {
        String name = texture.name().endsWith(".png") ? texture.name() : texture.name() + ".png";
        Link beside = source.parent().combine(name);

        if (links.contains(beside))
        {
            models.registerDependency(id, beside);

            return this.animate(id, models, links, beside, texture);
        }

        byte[] image = texture.image();

        return image == null ? null : this.embed(texture, image);
    }

    /** A PNG with no {@code .mcmeta} of its own is animated as the project says, if it has the frames. */
    private Link animate(String id, ModelManager models, Collection<Link> links, Link image, BlockbenchDocument.Texture texture) throws IOException
    {
        Link meta = new Link(image.source, image.path + ".mcmeta");

        if (links.contains(meta))
        {
            models.registerDependency(id, meta);

            return image;
        }

        try (InputStream stream = models.provider.getAsset(image))
        {
            byte[] bytes = stream.readAllBytes();

            return texture.frames() == null || texture.frames().createMeta(bytes) == null ? image : this.embed(texture, bytes);
        }
    }

    private Link embed(BlockbenchDocument.Texture texture, byte[] image) throws IOException
    {
        Link link = CubicMaterialLoader.embedded(texture.name(), image);
        MapType meta = texture.frames() == null ? null : texture.frames().createMeta(image);

        return meta == null ? link : SceneTextureCache.animate(link, DataToString.toString(meta, true));
    }

    private void fillMaterials(String id, ModelManager models, Link source, Collection<Link> links, BlockbenchDocument document, BlockbenchModelReader.Result result, ModelInstance instance) throws IOException
    {
        Map<Integer, String> materials = new HashMap<>();
        Map<String, Link> defaults = new HashMap<>();
        Map<String, Link> textures = new HashMap<>();
        Map<String, String> names = new HashMap<>();

        List<Map.Entry<String, Integer>> parts = new ArrayList<>(result.textures().entrySet());

        /* Two textures can be called the same, and the names have to be the same ones every time, since they are saved */
        parts.sort(Map.Entry.comparingByValue());

        for (Map.Entry<String, Integer> entry : parts)
        {
            String name = materials.get(entry.getValue());

            if (name == null)
            {
                BlockbenchDocument.Texture texture = document.textures.get(entry.getValue());
                Link link = this.findTexture(id, models, source, links, texture);

                name = defaults.containsKey(texture.name()) ? texture.name() + "_" + entry.getValue() : texture.name();
                materials.put(entry.getValue(), name);
                defaults.put(name, link == null ? Link.bbs(MISSING) : link);
            }

            textures.put(entry.getKey(), defaults.get(name));
            names.put(entry.getKey(), name);
        }

        instance.materialDefaults = Map.copyOf(defaults);
        instance.materialNames = Map.copyOf(names);
        instance.materialTextures = Map.copyOf(textures);
        instance.materialOwners = result.textureOwners();
    }
}
