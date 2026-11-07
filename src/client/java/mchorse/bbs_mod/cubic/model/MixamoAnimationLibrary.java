package mchorse.bbs_mod.cubic.model;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.models.fbx.FbxSceneReader;
import mchorse.bbs_mod.models.scene.MixamoRetargeter;
import mchorse.bbs_mod.resources.Link;

import java.io.InputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Library-owned animation cache; source dependencies invalidate every affected Emoticons model. */
public final class MixamoAnimationLibrary
{
    public static final String PREFIX = "models/emoticons/mixamo/";
    private record Cached(byte[] bytes, Animation animation) {}
    private final Map<Link, Cached> cache = new HashMap<>();

    public synchronized void inject(ModelManager manager, String id, ModelInstance instance)
    {
        if (!id.startsWith("emoticons/") || id.startsWith("emoticons/mixamo")) return;
        for (Link source : manager.provider.getLinksFromPath(Link.assets("models/emoticons/mixamo"), true))
        {
            if (!source.path.toLowerCase(Locale.ROOT).endsWith(".fbx")) continue;
            manager.registerDependency(id, source);
            try (InputStream stream = manager.provider.getAsset(source))
            {
                byte[] bytes = stream.readAllBytes();
                Cached cached = this.cache.get(source);
                if (cached == null || !Arrays.equals(cached.bytes(), bytes))
                {
                    String filename = source.path.substring(source.path.lastIndexOf('/') + 1);
                    String name = filename.substring(0, filename.length() - 4);
                    Animation animation = MixamoRetargeter.convert(name, FbxSceneReader.read(bytes, relative ->
                    {
                        try (InputStream resource = manager.provider.getAsset(source.parent().combine(relative.replace('\\', '/'))))
                        {
                            return resource.readAllBytes();
                        }
                    }), manager.parser);
                    cached = new Cached(bytes, animation);
                    this.cache.put(source, cached);
                }
                if (cached.animation() != null) instance.animations.add(cached.animation());
            }
            catch (Exception exception)
            {
                System.err.println("Mixamo animation unavailable: " + source + ": " + exception.getMessage());
            }
        }
    }

    public synchronized void clear()
    {
        this.cache.clear();
    }
}
