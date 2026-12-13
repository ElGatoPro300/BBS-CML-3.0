package mchorse.bbs_mod.cubic.model.loaders;

import mchorse.bbs_mod.cubic.CubicLoader;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.animation.controller.ControllerProfile;
import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.cubic.data.animation.Animations;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelData;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelMesh;
import mchorse.bbs_mod.cubic.model.ModelManager;
import mchorse.bbs_mod.cubic.model.cache.ModelDiskCache;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.obj.MeshOBJ;
import mchorse.bbs_mod.obj.MeshesOBJ;
import mchorse.bbs_mod.obj.OBJParser;
import mchorse.bbs_mod.resources.AssetProvider;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.IOUtils;
import mchorse.bbs_mod.utils.StringUtils;

import java.io.FileNotFoundException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class CubicModelLoader implements IModelLoader
{
    @Override
    public ModelInstance load(String id, ModelManager models, Link model, Collection<Link> links, MapType config)
    {
        Link modelBBS = IModelLoader.getLink(model.combine("model.bbs.json"), links, ".bbs.json");
        Map<String, MeshesOBJ> compile = this.tryLoadingOBJMeshes(id, models, model, IModelLoader.getLinks(links, ".obj"));

        if (modelBBS == null && compile.isEmpty())
        {
            return null;
        }

        Link modelTexture = IModelLoader.getLink(model.combine("model.png"), links, ".png");
        ControllerProfile controller = this.loadController(models.provider, model, config);
        MolangParser animationParser = controller == null ? models.createParser() : controller.parser;
        ModelInstance newModel = new ModelInstance(id, null, new Animations(animationParser), modelTexture);
        newModel.animationController = controller;
        Model theModel = null;

        if (modelBBS != null)
        {
            try (InputStream stream = models.provider.getAsset(modelBBS))
            {
                CubicLoader loader = new CubicLoader();
                CubicLoader.LoadingInfo info = loader.load(animationParser, stream, modelBBS.path);

                if (info.model != null)
                {
                    theModel = info.model;
                }

                if (info.animations != null)
                {
                    newModel.animations.aliases.putAll(info.animations.aliases);
                    for (Animation animation : info.animations.getAll())
                    {
                        newModel.animations.add(animation);
                    }
                }
            }
            catch (Exception e)
            {
                System.err.println("Failed to load BBS file: " + modelBBS);
            }
        }

        /* Construct the model from compiled data */
        if (!compile.isEmpty())
        {
            HashSet<String> declined = new HashSet<>();

            if (theModel == null)
            {
                theModel = new Model(animationParser);
                theModel.textureWidth = 1;
                theModel.textureHeight = 1;
            }

            Map<String, Link> materialDefaults = new HashMap<>();

            for (Map.Entry<String, MeshesOBJ> entry : compile.entrySet())
            {
                MeshesOBJ value = entry.getValue();
                ModelGroup group = theModel.getGroup(entry.getKey());

                if (group == null)
                {
                    group = new ModelGroup(entry.getKey());

                    theModel.topGroups.add(group);
                }

                for (MeshOBJ mesh : value.meshes)
                {
                    ModelMesh modelMesh = new ModelMesh();

                    if (mesh.material != null)
                    {
                        modelMesh.material = mesh.material.name;
                        materialDefaults.computeIfAbsent(mesh.material.name, name -> CubicMaterialLoader.texture(models, id, model, links, mesh.material));
                    }

                    modelMesh.baseData.fill(mesh, theModel.textureWidth, theModel.textureHeight);
                    group.meshes.add(modelMesh);
                }

                this.fillShapes(declined, value.shapes, group, theModel.textureWidth, theModel.textureHeight);
            }

            theModel.initialize();
            newModel.materialDefaults = Map.copyOf(materialDefaults);

            for (String s : declined)
            {
                System.out.println("Model \"" + model + "\" has shape keys \"" + s + "\" that have invalid shape keys (triangle count doesn't match)!");
            }
        }

        if (theModel == null || theModel.topGroups.isEmpty())
        {
            return null;
        }

        newModel.model = theModel;
        CubicMaterialLoader.finish(models, id, model, links, modelBBS, theModel, newModel);

        for (Animation animation : this.tryLoadingExternalAnimations(models, config).getAll())
        {
            newModel.animations.add(animation);
        }

        newModel.applyConfig(config);

        return newModel;
    }

    /**
     * The optional animation controller named by the model config. A controller that cannot be used
     * is reported and skipped: the model still loads, with its regular animations, instead of
     * disappearing because of an extra file.
     */
    private ControllerProfile loadController(AssetProvider provider, Link folder, MapType config)
    {
        /* Most models ship without a config.json, which the manager passes as null */
        if (config == null) return null;

        String path = config.getString("controller");
        if (path.isEmpty()) return null;
        if (path.contains("..") || path.contains(":") || path.startsWith("/") || path.startsWith("\\"))
        {
            System.err.println("Model \"" + folder + "\" ignores its animation controller \"" + path + "\": the path must be relative to the model");

            return null;
        }
        try (InputStream stream = provider.getAsset(folder.combine(path)))
        {
            return new ControllerProfile(DataToString.mapFromString(IOUtils.readText(stream)));
        }
        catch (Exception error)
        {
            System.err.println("Model \"" + folder + "\" ignores its animation controller \"" + path + "\": " + error);

            return null;
        }
    }

    private Map<String, MeshesOBJ> tryLoadingOBJMeshes(String id, ModelManager models, Link model, List<Link> modelsOBJ)
    {
        if (modelsOBJ.isEmpty())
        {
            return new HashMap<>();
        }

        List<Link> cacheDeps = new ArrayList<>(modelsOBJ);

        for (Link link : modelsOBJ)
        {
            String path = link.path.substring(model.path.length() + 1);

            if (!path.contains("/"))
            {
                cacheDeps.add(new Link(link.source, StringUtils.removeExtension(link.path) + ".mtl"));

                break;
            }
        }

        Map<String, MeshesOBJ> cached = ModelDiskCache.readObjMeshes(models.provider, id, cacheDeps);

        if (cached != null)
        {
            return cached;
        }

        Map<String, MeshesOBJ> compile = new HashMap<>();

        /* Load the base OBJ file */
        for (Link link : modelsOBJ)
        {
            String path = link.path.substring(model.path.length() + 1);

            if (path.contains("/"))
            {
                continue;
            }

            Link mtl = new Link(link.source, StringUtils.removeExtension(link.path) + ".mtl");

            try (InputStream stream = models.provider.getAsset(link))
            {
                InputStream mtlStream = null;

                try
                {
                    mtlStream = models.provider.getAsset(mtl);
                }
                catch (Exception e)
                {}

                OBJParser parser = new OBJParser(stream, mtlStream);

                parser.read();
                compile.putAll(parser.compile());

                if (mtlStream != null)
                {
                    mtlStream.close();
                }

                break;
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }

        /* Load shapes from shapes folder */
        for (Link link : modelsOBJ)
        {
            if (!link.path.contains("/shapes/"))
            {
                continue;
            }

            try (InputStream stream = models.provider.getAsset(link))
            {
                OBJParser parser = new OBJParser(stream, null);
                String name = StringUtils.fileName(StringUtils.removeExtension(link.path));

                parser.read();

                Map<String, MeshesOBJ> compiled = parser.compile();

                for (Map.Entry<String, MeshesOBJ> entry : compiled.entrySet())
                {
                    MeshesOBJ meshesOBJ = compile.get(entry.getKey());

                    if (meshesOBJ == null)
                    {
                        compile.put(entry.getKey(), entry.getValue());
                    }
                    else
                    {
                        meshesOBJ.mergeShape(name, entry.getValue());
                    }
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }

        if (!compile.isEmpty())
        {
            ModelDiskCache.writeObjMeshes(models.provider, id, cacheDeps, compile);
        }

        return compile;
    }

    private void fillShapes(Set<String> declined, Map<String, List<MeshOBJ>> shapes, ModelGroup group, int tw, int th)
    {
        if (shapes == null)
        {
            return;
        }

        for (Map.Entry<String, List<MeshOBJ>> shapeEntry : shapes.entrySet())
        {
            int i = 0;

            for (MeshOBJ mesh : shapeEntry.getValue())
            {
                ModelMesh modelMesh = CollectionUtils.getSafe(group.meshes, i);
                ModelData data = new ModelData();

                data.fill(mesh, tw, th);

                if (
                    data.vertices.size() == modelMesh.baseData.vertices.size() &&
                    data.normals.size() == modelMesh.baseData.normals.size() &&
                    data.uvs.size() == modelMesh.baseData.uvs.size()
                ) {
                    modelMesh.data.put(shapeEntry.getKey(), data);
                }
                else
                {
                    declined.add(shapeEntry.getKey());
                }

                i += 1;
            }
        }
    }

    /**
     * Loading external animations mentioned in the config
     */
    private Animations tryLoadingExternalAnimations(ModelManager models, MapType config)
    {
        MolangParser parser = models.createParser();
        Animations animations = new Animations(parser);

        if (config == null)
        {
            return animations;
        }

        for (BaseType type : config.getList("animations"))
        {
            if (type.isString())
            {
                Link animationFile = Link.create(type.asString());

                try (InputStream asset = models.provider.getAsset(animationFile))
                {
                    CubicLoader loader = new CubicLoader();
                    CubicLoader.LoadingInfo info = loader.load(parser, asset, type.asString());

                    if (info.animations != null)
                    {
                        for (Animation animation : info.animations.getAll())
                        {
                            animations.add(animation);
                        }
                    }
                }
                catch (FileNotFoundException e)
                {
                    return new Animations(models.parser);
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        }

        return animations;
    }
}
