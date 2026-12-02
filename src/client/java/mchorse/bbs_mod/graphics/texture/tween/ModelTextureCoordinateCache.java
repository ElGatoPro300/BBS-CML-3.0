package mchorse.bbs_mod.graphics.texture.tween;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.cubic.ModelInstance;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public final class ModelTextureCoordinateCache
{
    private record Key(String modelId, String material, int width, int height)
    {}

    private final Map<Key, ModelTextureCoordinateMap> cache = new HashMap<>();
    private final MobGeometries mobs;

    ModelTextureCoordinateCache(MobGeometries mobs)
    {
        this.mobs = mobs;
    }

    /**
     * @param material which faces, as {@link ModelBindingGeometry#facesOf} takes it
     * @return where on the model each texel of an image of a size is, or {@code null} while the model is not there
     */
    public synchronized ModelTextureCoordinateMap get(String modelId, String material, int width, int height)
    {
        if (width <= 0 || height <= 0)
        {
            return null;
        }

        if (modelId == null || modelId.isEmpty())
        {
            return null;
        }

        Key key = new Key(modelId, material, width, height);

        if (this.cache.containsKey(key))
        {
            return this.cache.get(key);
        }

        if (MobGeometries.isMob(modelId))
        {
            ModelBindingGeometry.ExtractedGeometry mob = this.mobs.known(modelId);
            ModelTextureCoordinateMap map = mob == null ? null : ModelTextureCoordinateMap.build(mob.triangles(), width, height);

            if (map != null)
            {
                this.cache.put(key, map);
            }

            return map;
        }

        /* Not through the renderer of a form: that makes its material values, which may be being read right now */
        ModelInstance modelInstance = BBSModClient.getModels().getModel(modelId);

        if (modelInstance == null)
        {
            return null;
        }

        ModelBindingGeometry.ExtractedGeometry geometry = ModelBindingGeometry.extract(modelInstance);
        ModelTextureCoordinateMap built = geometry == null ? null : ModelTextureCoordinateMap.build(ModelBindingGeometry.facesOf(geometry, material), width, height);

        this.cache.put(key, built);

        return built;
    }

    public synchronized void clear()
    {
        this.cache.clear();
        ModelBindingGeometry.clearCache();
        this.mobs.clear();
    }

    public synchronized void invalidateModel(String modelId)
    {
        if (modelId == null)
        {
            return;
        }

        this.cache.keySet().removeIf((key) -> Objects.equals(key.modelId(), modelId));
    }
}
