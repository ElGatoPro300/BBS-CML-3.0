package mchorse.bbs_mod.graphics.texture.tween;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.utils.keyframes.texture.TextureCoordinates;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public final class ModelTextureCoordinateCache
{
    private record Key(String modelId, int width, int height)
    {}

    private final Map<Key, ModelTextureCoordinateMap> cache = new HashMap<>();

    public synchronized TextureCoordinates getForModel(ModelForm modelForm, int width, int height)
    {
        if (modelForm == null || width <= 0 || height <= 0)
        {
            return null;
        }

        String modelId = modelForm.model.get();

        if (modelId == null || modelId.isEmpty())
        {
            return null;
        }

        Key key = new Key(modelId, width, height);

        if (this.cache.containsKey(key))
        {
            return this.cache.get(key);
        }

        ModelInstance modelInstance = ModelFormRenderer.getModel(modelForm);
        ModelTextureCoordinateMap built = ModelTextureCoordinateMap.build(modelInstance, width, height);

        this.cache.put(key, built);

        return built;
    }

    public synchronized void clear()
    {
        this.cache.clear();
        ModelBindingGeometry.clearCache();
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
