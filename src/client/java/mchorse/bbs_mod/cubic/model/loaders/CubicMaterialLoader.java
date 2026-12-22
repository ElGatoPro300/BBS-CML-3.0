package mchorse.bbs_mod.cubic.model.loaders;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelMesh;
import mchorse.bbs_mod.cubic.model.ModelManager;
import mchorse.bbs_mod.cubic.model.scene.SceneTextureCache;
import mchorse.bbs_mod.models.scene.ModelScene;
import mchorse.bbs_mod.obj.OBJMaterial;
import mchorse.bbs_mod.resources.Link;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Adapts OBJ and legacy BBS materials to the existing group draw path, preserving logical bone owners. */
final class CubicMaterialLoader
{
    static Link texture(ModelManager manager, String id, Link folder, Collection<Link> links, OBJMaterial material)
    {
        Link extracted = folder.combine("textures/" + material.name + "/default.png");
        Link texture = links.contains(extracted) ? extracted : material.texture;
        if (texture == null && !material.texturePath.isEmpty()) texture = folder.combine(material.texturePath.replace('\\', '/'));
        if (texture == null && material.useTexture)
        {
            texture = links.stream().filter(link -> link.path.contains("/" + material.name + "/") && link.path.endsWith(".png")
                && !link.path.endsWith("_n.png") && !link.path.endsWith("_s.png")).findFirst().orElse(null);
        }
        if (texture != null)
        {
            manager.registerDependency(id, texture);
            return texture;
        }
        try
        {
            return solid(material.name, null, new float[] {material.r, material.g, material.b, 1F});
        }
        catch (Exception exception)
        {
            throw new IllegalStateException("Unable to prepare OBJ material " + material.name, exception);
        }
    }

    static void finish(ModelManager manager, String id, Link folder, Collection<Link> links, Link source, Model model, ModelInstance instance)
    {
        Map<String, Link> defaults = new LinkedHashMap<>(instance.materialDefaults);
        if (source != null)
        {
            try (InputStream stream = manager.provider.getAsset(source))
            {
                manager.registerDependency(id, source);
                JsonObject root = JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
                if (root.has("textures"))
                {
                    int index = 0;
                    for (JsonElement element : root.getAsJsonArray("textures"))
                    {
                        JsonObject texture = element.getAsJsonObject();
                        String name = texture.get("name").getAsString();
                        String data = texture.get("source").getAsString();
                        if (!data.startsWith("data:image/") || !data.contains(",")) continue;
                        Link link = solid(name, Base64.getDecoder().decode(data.substring(data.indexOf(',') + 1)), new float[] {1F, 1F, 1F, 1F});
                        defaults.putIfAbsent(name, link);
                        if (index++ == 0 && instance.texture == null) instance.texture = link;
                    }
                }
            }
            catch (Exception exception)
            {
                System.err.println("Legacy material images unavailable for " + source + ": " + exception.getMessage());
            }
        }

        try
        {
            defaults.putAll(LegacyMaterialTextures.read(manager, id, folder, links));
        }
        catch (IOException exception)
        {
            System.err.println("Legacy material overrides unavailable: " + folder + ": " + exception.getMessage());
        }

        Map<String, Link> groupTextures = new HashMap<>(instance.materialTextures);
        Map<String, String> owners = new HashMap<>(instance.materialOwners);
        Map<String, String> names = new HashMap<>();
        for (ModelGroup group : new ArrayList<>(model.getAllGroups()))
        {
            Map<String, List<ModelMesh>> partitions = new LinkedHashMap<>();
            for (ModelMesh mesh : new ArrayList<>(group.meshes))
            {
                if (mesh.material.isEmpty()) continue;
                partitions.computeIfAbsent(mesh.material, key -> new ArrayList<>()).add(mesh);
                group.meshes.remove(mesh);
            }
            int index = 0;
            for (Map.Entry<String, List<ModelMesh>> partition : partitions.entrySet())
            {
                String name = partition.getKey();
                String key = group.id + "/material_" + index++;
                while (model.getGroup(key) != null || owners.containsKey(key)) key += "_";
                ModelGroup child = new ModelGroup(key);
                child.limbPart = true;
                child.meshes.addAll(partition.getValue());
                group.children.add(child);
                owners.put(child.id, group.id);
                names.put(child.id, name);
                Link texture = defaults.get(name);
                try
                {
                    if (texture == null) texture = solid(name, null, new float[] {1F, 1F, 1F, 1F});
                    defaults.put(name, texture);
                    groupTextures.put(child.id, texture);
                    manager.registerDependency(id, texture);
                }
                catch (Exception exception)
                {
                    throw new IllegalStateException("Unable to prepare legacy material " + name, exception);
                }
            }
        }
        instance.materialDefaults = Map.copyOf(defaults);
        instance.materialNames = Map.copyOf(names);
        instance.materialTextures = Map.copyOf(groupTextures);
        instance.materialOwners = Map.copyOf(owners);
        if (instance.texture == null && !defaults.isEmpty()) instance.texture = defaults.values().iterator().next();
        model.initialize();
    }

    /** The texture for an image that is inside of a model file. */
    static Link embedded(String name, byte[] image) throws IOException
    {
        try
        {
            return solid(name, image, new float[] {1F, 1F, 1F, 1F});
        }
        catch (IOException exception)
        {
            throw exception;
        }
        catch (Exception exception)
        {
            throw new IOException("Unable to read the texture " + name, exception);
        }
    }

    private static Link solid(String name, byte[] bytes, float[] color) throws Exception
    {
        ModelScene.Material material = new ModelScene.Material(name, bytes, null, null, color, true, "BLEND", 0.5F, 0F, 1F);
        return SceneTextureCache.prepare(new ModelScene(List.of(), List.of(), List.of(), List.of(material), List.of())).getFirst();
    }

    private CubicMaterialLoader()
    {}
}
