package mchorse.bbs_mod.cubic.model;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.MolangHelper;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.model.loaders.BOBJModelLoader;
import mchorse.bbs_mod.cubic.model.loaders.BlockbenchModelLoader;
import mchorse.bbs_mod.cubic.model.loaders.CubicModelLoader;
import mchorse.bbs_mod.cubic.model.loaders.GeoCubicModelLoader;
import mchorse.bbs_mod.cubic.model.loaders.IModelLoader;
import mchorse.bbs_mod.cubic.model.loaders.MineimatorModelLoader;
import mchorse.bbs_mod.cubic.model.loaders.SceneModelLoader;
import mchorse.bbs_mod.cubic.model.loaders.VoxModelLoader;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.FormAssetCollector;
import mchorse.bbs_mod.forms.FormCategories;
import mchorse.bbs_mod.forms.FormFavorites;
import mchorse.bbs_mod.forms.categories.UserFormCategory;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.ShapeForm;
import mchorse.bbs_mod.forms.shape.ShapeKind;
import mchorse.bbs_mod.forms.shape.ShapeSpec;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.models.ModelConfigInheritance;
import mchorse.bbs_mod.models.ModelFormats;
import mchorse.bbs_mod.modifiers.bevel.BevelPlan;
import mchorse.bbs_mod.modifiers.bevel.FormBevels;
import mchorse.bbs_mod.resources.AssetProvider;
import mchorse.bbs_mod.resources.ISourcePack;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.IOUtils;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.pose.PoseManager;
import mchorse.bbs_mod.utils.pose.ShapeKeysManager;
import mchorse.bbs_mod.utils.watchdog.IWatchDogListener;
import mchorse.bbs_mod.utils.watchdog.WatchDogEvent;

import java.io.FileNotFoundException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

public class ModelManager implements IWatchDogListener
{
    private static final List<Supplier<IModelLoader>> EXTRA_LOADERS = new ArrayList<>();
    private static final int MOST_READS = 5;
    private static final String BLOCKBENCH_SUFFIX = ".bbmodel";

    public static final String MODELS_PREFIX = "models/";

    public final Map<String, ModelInstance> models = new ConcurrentHashMap<>();
    public final List<IModelLoader> loaders = new ArrayList<>();
    public final AssetProvider provider;
    public final MolangParser parser;

    private final ShapeModels shapes = new ShapeModels(this::createParser);
    private final RoundedModels rounded = new RoundedModels(this::readModel, ModelLoader::isRecordingVideo);
    private final Set<String> failedModels = ConcurrentHashMap.newKeySet();
    private final AtomicInteger reloadEpoch = new AtomicInteger();
    /** How many times the files of each model changed, to tell when one changed while it was read. */
    private final Map<String, Integer> revisions = new ConcurrentHashMap<>();

    private ModelLoader loader = new ModelLoader(this);
    private final Map<Link, Set<String>> dependencies = new ConcurrentHashMap<>();
    private final MixamoAnimationLibrary mixamo = new MixamoAnimationLibrary();

    public static void registerLoader(Supplier<IModelLoader> factory)
    {
        if (factory != null)
        {
            EXTRA_LOADERS.add(factory);
        }
    }

    public ModelManager(AssetProvider provider)
    {
        this.provider = provider;
        this.parser = new MolangParser();

        MolangHelper.registerVars(this.parser);

        this.setupLoaders();
    }

    private void setupLoaders()
    {
        this.loaders.clear();
        this.loaders.add(new BOBJModelLoader());
        this.loaders.add(new SceneModelLoader(SceneModelLoader.Format.FBX));
        this.loaders.add(new SceneModelLoader(SceneModelLoader.Format.SNB));
        this.loaders.add(new CubicModelLoader());
        this.loaders.add(new GeoCubicModelLoader());
        this.loaders.add(new VoxModelLoader());
        this.loaders.add(new SceneModelLoader(SceneModelLoader.Format.GLTF));
        this.loaders.add(new MineimatorModelLoader());
        /* The last one: the project is often kept beside the model that was exported from it, which wins */
        this.loaders.add(new BlockbenchModelLoader());

        for (Supplier<IModelLoader> factory : EXTRA_LOADERS)
        {
            IModelLoader extraLoader = factory.get();

            if (extraLoader != null)
            {
                this.loaders.add(extraLoader);
            }
        }
    }

    /**
     * Get all models that can be loaded by
     */
    public List<String> getAvailableKeys()
    {
        List<Link> models = new ArrayList<>();

        for (String source : this.provider.getSourceKeys())
        {
            models.addAll(this.provider.getLinksFromPath(new Link(source, "models"), true));
        }
        Set<String> keys = new HashSet<>();

        models.sort((a, b) -> a.toString().compareToIgnoreCase(b.toString()));

        for (Link link : models)
        {
            if (this.isModel(link))
            {
                String path = link.path;

                int slash = path.indexOf('/');
                int lastSlash = path.lastIndexOf('/');

                if (slash != lastSlash)
                {
                    path = path.substring(slash + 1, lastSlash);

                    keys.add(link.source.equals(Link.ASSETS) ? path : link.source + ":" + MODELS_PREFIX + path);
                }
            }
        }

        return new ArrayList<>(keys);
    }

    /** Lets go of the models that are made here and nothing draws any more. */
    public void tick()
    {
        this.shapes.tick();
        this.rounded.tick();
    }

    /**
     * Creates an isolated {@link MolangParser} with standard model variables registered so
     * parallel worker threads and the render thread never mutate a shared parser concurrently.
     */
    public MolangParser createParser()
    {
        MolangParser local = new MolangParser();

        MolangHelper.registerVars(local);

        return local;
    }

    public boolean isLoadedOrFailed(String id)
    {
        return id != null && (this.models.containsKey(id) || this.failedModels.contains(id));
    }

    /** The model a form is drawn with: the one it says, with its edges as the modifiers leave them now. */
    public ModelInstance getModel(ModelForm form)
    {
        if (form instanceof ShapeForm shape && shape.getKind() == ShapeKind.CUBE)
        {
            BevelPlan plan = FormBevels.of(form, List::of, (bone) -> null);

            return this.getModel(plan == null ? form.model.get() : shape.getSpec().rounded(plan.whole(), plan.segments()).id());
        }

        ModelInstance model = this.getModel(form.model.get());

        if (model == null || !form.hasModelFiles() || !(model.model instanceof Model cubes))
        {
            return model;
        }

        BevelPlan plan = FormBevels.of(form, cubes::getAllGroupKeys, cubes::getParentGroupKey);

        return plan == null ? model : this.rounded.get(model, plan);
    }

    /** Whether two models are the same one but for their edges. */
    public boolean areAlike(ModelInstance a, ModelInstance b)
    {
        return this.rounded.areAlike(a, b);
    }

    public ModelInstance getModel(String id)
    {
        if (id == null || id.isEmpty())
        {
            return null;
        }

        if (ShapeSpec.isShape(id))
        {
            return this.shapes.get(id);
        }

        ModelInstance existing = this.models.get(id);

        if (existing != null)
        {
            return existing;
        }

        if (this.failedModels.contains(id))
        {
            return null;
        }

        this.loader.requestHighPriority(id);

        return null;
    }

    /**
     * Discovers all available models off the render thread and queues unloaded ones for
     * low-priority background preloading (saved user forms first, then favorites, then the rest).
     * Also prewarms textures and MultiLinks referenced by saved user forms.
     */
    public void preloadAllAsync()
    {
        if (BBSSettings.preloadModels != null && !BBSSettings.preloadModels.get())
        {
            return;
        }

        List<Form> savedForms = this.snapshotUserForms();
        FormAssetCollector.FormAssets savedAssets = FormAssetCollector.collectAll(savedForms);

        if (BBSModClient.getTextures() != null && !savedAssets.textureLinks().isEmpty())
        {
            BBSModClient.getTextures().prewarmAsync(savedAssets.textureLinks());
        }

        Set<String> savedModelsLower = new HashSet<>();

        for (String modelId : savedAssets.modelIds())
        {
            savedModelsLower.add(modelId.toLowerCase(Locale.ROOT));
        }

        int epoch = this.reloadEpoch.get();
        Thread discovery = new Thread(() ->
        {
            try
            {
                List<String> keys = this.getAvailableKeys();

                if (epoch != this.reloadEpoch.get())
                {
                    return;
                }

                Set<String> favorites = FormFavorites.get();

                keys.sort((a, b) ->
                {
                    int tierA = this.preloadTier(a, savedModelsLower, favorites);
                    int tierB = this.preloadTier(b, savedModelsLower, favorites);

                    if (tierA != tierB)
                    {
                        return Integer.compare(tierA, tierB);
                    }

                    return a.compareToIgnoreCase(b);
                });

                Set<String> queued = new HashSet<>();

                for (String savedModelId : savedAssets.modelIds())
                {
                    if (epoch != this.reloadEpoch.get())
                    {
                        return;
                    }

                    if (queued.add(savedModelId) && !this.isLoadedOrFailed(savedModelId))
                    {
                        this.loader.requestBackground(savedModelId);
                    }
                }

                for (String key : keys)
                {
                    if (epoch != this.reloadEpoch.get())
                    {
                        return;
                    }

                    if (queued.add(key) && !this.isLoadedOrFailed(key))
                    {
                        this.loader.requestBackground(key);
                    }
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }, "BBS model preloader");

        discovery.setDaemon(true);
        discovery.setPriority(Thread.MIN_PRIORITY);
        discovery.start();
    }

    private List<Form> snapshotUserForms()
    {
        List<Form> result = new ArrayList<>();
        FormCategories categories = BBSModClient.getFormCategories();

        if (categories == null || categories.getUserForms() == null)
        {
            return result;
        }

        for (UserFormCategory category : categories.getUserForms().categories)
        {
            if (category != null)
            {
                result.addAll(category.getDirectForms());
            }
        }

        return result;
    }

    private int preloadTier(String key, Set<String> savedModelsLower, Set<String> favorites)
    {
        String lower = key.toLowerCase(Locale.ROOT);

        if (savedModelsLower.contains(lower))
        {
            return 0;
        }

        if (favorites.contains(lower))
        {
            return 1;
        }

        return 2;
    }

    public ModelInstance loadModel(String id)
    {
        Link modelLink = id.contains(":") ? Link.create(id) : Link.assets(MODELS_PREFIX + id);

        return this.loadModel(id, modelLink);
    }

    /** The same effective config used by the loaders, including packaged model defaults. */
    public MapType readConfig(String id)
    {
        Link folder = id.contains(":") ? Link.create(id) : Link.assets(MODELS_PREFIX + id);
        MapType config = this.loadConfig(folder);
        return config == null ? new MapType() : config;
    }

    /** The config that wins as it is written, with nothing of the ones below it (what the editor of the settings writes its edits over). */
    public MapType readOwnConfig(String id)
    {
        List<MapType> layers = this.loadConfigLayers(this.configLink(id));

        return layers.isEmpty() ? new MapType() : layers.get(0);
    }

    /** What the config that wins inherits ({@code inherit_base}): the ones below it merged, or nothing when it inherits none. */
    public MapType readBaseConfig(String id)
    {
        List<MapType> layers = this.loadConfigLayers(this.configLink(id));

        return layers.size() < 2 ? new MapType() : this.mergeLayers(layers.subList(1, layers.size()));
    }

    private Link configLink(String id)
    {
        return id.contains(":") ? Link.create(id) : Link.assets(MODELS_PREFIX + id);
    }

    public ModelInstance loadModel(Link modelLink)
    {
        return this.loadModel(modelLink.toString(), modelLink);
    }

    /** Another copy of the model as its files are now, for a use that is not drawing it: nothing of it is on the graphics card. */
    public ModelInstance readModel(String id)
    {
        return this.readModel(id, this.configLink(id));
    }

    private ModelInstance readModel(String id, Link modelLink)
    {
        Collection<Link> links = this.provider.getLinksFromPath(modelLink, true);
        MapType config = this.loadConfig(modelLink);

        for (IModelLoader loader : this.loaders)
        {
            ModelInstance model = loader.load(id, this, modelLink, links, config);

            if (model != null)
            {
                model.createIKBones();

                return model;
            }
        }

        return null;
    }

    private ModelInstance loadModel(String id, Link modelLink)
    {
        int epoch = this.reloadEpoch.get();
        int revision = this.revisions.getOrDefault(id, 0);
        ModelInstance model = this.readModel(id, modelLink);

        /* A program can still be writing the file: what was read is old, or cut in the middle */
        for (int i = 1; i < MOST_READS && revision != this.revisions.getOrDefault(id, 0); i++)
        {
            revision = this.revisions.getOrDefault(id, 0);
            model = this.readModel(id, modelLink);
        }

        if (epoch != this.reloadEpoch.get())
        {
            if (model != null)
            {
                model.delete();
            }

            return null;
        }

        if (model == null)
        {
            System.err.println("Model \"" + id + "\" wasn't loaded properly, or was loaded with no top level groups!");
            this.failedModels.add(id);
        }
        else
        {
            this.mixamo.inject(this, id, model);
            System.out.println("Model \"" + id + "\" was loaded!");

            model.setup();
            this.failedModels.remove(id);
            this.models.put(id, model);
        }

        return model;
    }

    /**
     * The config of a model: the one that wins, or, when it says {@code inherit_base}, merged over the ones below it (see {@link ModelConfigInheritance}).
     *
     * @return the config, or {@code null} when the model has none
     */
    private MapType loadConfig(Link modelLink)
    {
        List<MapType> layers = this.loadConfigLayers(modelLink);

        return layers.isEmpty() ? null : this.mergeLayers(layers);
    }

    /** @return the configs the model reads, the one that wins first: it stops at the first one that does not inherit the next */
    private List<MapType> loadConfigLayers(Link modelLink)
    {
        Link link = modelLink.combine("config.json");
        List<ISourcePack> packs = this.provider.getPacksWithAsset(link);
        List<MapType> layers = new ArrayList<>();

        for (int i = 0; i < packs.size(); i++)
        {
            MapType layer = this.readConfig(packs.get(i), link, modelLink);

            if (layer == null)
            {
                break;
            }

            layers.add(layer);

            if (!ModelConfigInheritance.inherits(layer))
            {
                break;
            }
        }

        return layers;
    }

    /** @return the layers (the one that wins first) put over each other, the last one at the bottom */
    private MapType mergeLayers(List<MapType> layers)
    {
        MapType config = layers.get(layers.size() - 1);

        for (int i = layers.size() - 2; i >= 0; i--)
        {
            config = ModelConfigInheritance.merge(config, layers.get(i));
        }

        return config;
    }

    private MapType readConfig(ISourcePack pack, Link link, Link modelLink)
    {
        try (InputStream asset = pack.getAsset(link))
        {
            String string = IOUtils.readText(asset);

            BaseType data = DataToString.fromString(string);
            if (data == null || !data.isMap())
            {
                throw new IllegalArgumentException("Model config must be an object: " + modelLink);
            }
            return data.asMap();
        }
        catch (FileNotFoundException e)
        {
            return null;
        }
        catch (Exception e)
        {
            throw new IllegalStateException("Unable to read model config: " + modelLink, e);
        }
    }

    public void reload()
    {
        this.reloadEpoch.incrementAndGet();
        this.loader.clearPending();

        for (ModelInstance model : this.models.values())
        {
            if (model != null)
            {
                model.delete();
            }
        }

        this.models.clear();
        this.shapes.clear();
        this.rounded.clear();
        this.failedModels.clear();
        this.dependencies.clear();
        this.mixamo.clear();
        PoseManager.INSTANCE.clear();
        ShapeKeysManager.INSTANCE.clear();

        if (BBSModClient.getTextures() != null)
        {
            BBSModClient.getTextures().getModelPreviews().clear();
        }

        this.setupLoaders();
        this.preloadAllAsync();
    }

    /** Lets go of a model that was moved or removed on disk, so that it is read again where it is now: the watch dog only follows the files of a model, not the folder around them. */
    public void forget(String id)
    {
        ModelInstance model = this.models.remove(id);

        this.failedModels.remove(id);

        if (model != null)
        {
            model.delete();
        }

        for (Set<String> dependents : this.dependencies.values())
        {
            dependents.remove(id);
        }

        if (BBSModClient.getTextures() != null)
        {
            BBSModClient.getTextures().getModelPreviews().clear();
        }
    }

    /** The same for every model in a folder. */
    public void forgetFolder(String path)
    {
        Set<String> known = new HashSet<>(this.models.keySet());

        known.addAll(this.failedModels);

        for (String id : known)
        {
            if (id.equals(path) || id.startsWith(path + "/"))
            {
                this.forget(id);
            }
        }
    }

    public boolean isModel(Link link)
    {
        if (!link.path.startsWith(MODELS_PREFIX))
        {
            return false;
        }

        if (link.path.startsWith(MixamoAnimationLibrary.PREFIX) || link.path.contains("/animations/") || link.path.contains("/shapes/"))
        {
            return false;
        }

        return ModelFormats.matches(link.path);
    }

    public void registerDependency(String model, Link resource)
    {
        this.dependencies.computeIfAbsent(resource, key -> ConcurrentHashMap.newKeySet()).add(model);
    }

    public boolean isRelodable(Link link)
    {
        return link.path.startsWith(MixamoAnimationLibrary.PREFIX) || this.dependencies.containsKey(link) || this.isModel(link)
            || (link.path.startsWith(MODELS_PREFIX) && (link.path.endsWith(".animation.json") || link.path.endsWith("/config.json")));
    }

    /**
     * Watch dog listener implementation. This is a pretty bad hardcoded
     * solution that would only work for the cubic model loader.
     */
    @Override
    public void accept(Path path, WatchDogEvent event)
    {
        Link link = BBSMod.getProvider().getLink(path.toFile());

        if (link == null)
        {
            return;
        }

        if (this.isRelodable(link))
        {
            Set<String> affected = new HashSet<>(this.dependencies.getOrDefault(link, Set.of()));
            if (link.path.startsWith(MixamoAnimationLibrary.PREFIX))
            {
                this.mixamo.clear();
                for (String id : this.models.keySet()) if (id.startsWith("emoticons/")) affected.add(id);
            }
            if (link.path.startsWith(MODELS_PREFIX))
            {
                String key = StringUtils.parentPath(link.path.substring(MODELS_PREFIX.length()));
                String id = link.source.equals(Link.ASSETS) ? key : link.parent().toString();

                /* A project beside the model that was exported from it is not the one in use */
                if (!link.path.endsWith(BLOCKBENCH_SUFFIX) || !this.models.containsKey(id))
                {
                    affected.add(id);
                }
            }

            for (String key : affected)
            {
                this.revisions.merge(key, 1, Integer::sum);

                ModelInstance model = this.models.remove(key);
                this.failedModels.remove(key);
                if (model != null) model.delete();
                for (Set<String> dependents : this.dependencies.values()) dependents.remove(key);
            }

            if (!affected.isEmpty() && BBSModClient.getTextures() != null)
            {
                BBSModClient.getTextures().getModelPreviews().clear();
            }
        }
    }
}
