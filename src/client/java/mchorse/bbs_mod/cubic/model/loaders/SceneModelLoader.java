package mchorse.bbs_mod.cubic.model.loaders;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.cubic.data.animation.Animations;
import mchorse.bbs_mod.cubic.model.ModelManager;
import mchorse.bbs_mod.cubic.model.scene.SceneModel;
import mchorse.bbs_mod.cubic.model.scene.SceneTextureCache;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.models.fbx.FbxSceneReader;
import mchorse.bbs_mod.models.gltf.GltfSceneReader;
import mchorse.bbs_mod.models.scene.ModelScene;
import mchorse.bbs_mod.models.scene.SceneResources;
import mchorse.bbs_mod.resources.Link;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Thin asset adapter for pure scene readers. Loader instances preserve native format precedence. */
public final class SceneModelLoader implements IModelLoader
{
    public enum Format
    {
        FBX(List.of(".fbx")), SNB(List.of(".bbs.json")), GLTF(List.of(".gltf", ".glb"));

        private final List<String> suffixes;

        Format(List<String> suffixes)
        {
            this.suffixes = suffixes;
        }
    }

    private final Format format;
    private final EmoticonSceneAnimations emoticons = new EmoticonSceneAnimations();

    public SceneModelLoader(Format format)
    {
        this.format = format;
    }

    @Override
    public ModelInstance load(String id, ModelManager models, Link model, Collection<Link> links, MapType config)
    {
        List<Link> candidates = links.stream().filter(link -> this.format.suffixes.stream().anyMatch(link.path.toLowerCase(Locale.ROOT)::endsWith))
            .sorted(Comparator.comparingInt((Link link) -> link.parent().equals(model) && link.path.substring(link.path.lastIndexOf('/') + 1).startsWith("model.") ? 0 : 1)
                .thenComparing(Link::toString)).toList();
        if (candidates.isEmpty()) return null;
        Link source = candidates.getFirst();

        try (InputStream stream = models.provider.getAsset(source))
        {
            byte[] bytes = stream.readAllBytes();

            if (this.format == Format.SNB)
            {
                JsonObject json = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
                if (!json.has("format") || !json.get("format").getAsString().equals("bbs_snb")) return null;
            }

            models.registerDependency(id, source);
            SceneResources resources = relative ->
            {
                String normalized = relative.replace('\\', '/');
                if (this.format == Format.FBX && (normalized.contains(":") || normalized.startsWith("/"))) normalized = normalized.substring(normalized.lastIndexOf('/') + 1);
                Link dependency = new Link(source.source, Path.of(source.parent().path, normalized).normalize().toString().replace('\\', '/'));
                models.registerDependency(id, dependency);

                try (InputStream data = models.provider.getAsset(dependency))
                {
                    if (data == null) throw new IOException("Missing model dependency: " + dependency);
                    return data.readAllBytes();
                }
                catch (IOException missing)
                {
                    if (this.format != Format.FBX) throw missing;
                    String filename = relative.replace('\\', '/');
                    filename = filename.substring(filename.lastIndexOf('/') + 1);

                    for (Link candidate : links)
                    {
                        if (candidate.path.substring(candidate.path.lastIndexOf('/') + 1).equalsIgnoreCase(filename))
                        {
                            models.registerDependency(id, candidate);
                            try (InputStream data = models.provider.getAsset(candidate)) { return data.readAllBytes(); }
                        }
                    }

                    throw missing;
                }
            };
            ModelScene scene = this.format == Format.FBX ? FbxSceneReader.read(bytes, resources) : GltfSceneReader.read(bytes, resources);
            if (scene.primitives().isEmpty()) throw new IOException("Scene has no renderable primitives");
            scene = withDefaultMaterial(scene);
            List<Link> textures = SceneTextureCache.prepare(scene);
            this.legacyMaterials(scene, textures, model, links, models, id);
            MolangParser parser = models.createParser();
            Animations animations = new Animations(parser);

            for (ModelScene.Clip clip : scene.clips())
            {
                Animation animation = new Animation(clip.name(), parser);
                animation.setLength(clip.duration());
                animations.add(animation);
            }

            ModelInstance instance = new ModelInstance(id, new SceneModel(scene, textures), animations, textures.getFirst());
            if (this.format == Format.SNB) this.emoticons.inject(models, id, animations, ((SceneModel) instance.model).getArmature());
            instance.applyConfig(config);

            return instance;
        }
        catch (Exception exception)
        {
            System.err.println("Failed to load scene " + source + ": " + exception.getMessage());
            return null;
        }
    }

    private void legacyMaterials(ModelScene scene, List<Link> textures, Link folder, Collection<Link> links, ModelManager manager, String id) throws IOException
    {
        Map<String, Link> overrides = LegacyMaterialTextures.read(manager, id, folder, links);
        for (int index = 0; index < scene.materials().size(); index++)
        {
            String name = scene.materials().get(index).name();
            Link chosen = overrides.get(name);
            if (chosen != null)
            {
                textures.set(index, chosen);
                manager.registerDependency(id, chosen);
            }
        }
    }

    private static ModelScene withDefaultMaterial(ModelScene scene)
    {
        List<ModelScene.Material> materials = new ArrayList<>(scene.materials());
        int fallback = materials.size();
        materials.add(new ModelScene.Material("default", null, null, null, new float[] {1F, 1F, 1F, 1F}, true, "OPAQUE", 0.5F, 0F, 1F));
        List<ModelScene.Primitive> primitives = new ArrayList<>();

        for (ModelScene.Primitive primitive : scene.primitives())
        {
            primitives.add(new ModelScene.Primitive(primitive.node(), primitive.skin(), primitive.material() < 0 ? fallback : primitive.material(), primitive.positions(),
                primitive.normals(), primitive.uv(), primitive.indices(), primitive.joints(), primitive.weights(), primitive.morphs()));
        }

        return new ModelScene(scene.nodes(), primitives, scene.skins(), materials, scene.clips());
    }
}
