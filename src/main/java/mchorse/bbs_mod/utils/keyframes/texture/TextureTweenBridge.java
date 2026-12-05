package mchorse.bbs_mod.utils.keyframes.texture;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueLink;

import org.joml.Vector3f;

import java.util.List;
import java.util.Map;

public final class TextureTweenBridge
{
    public static final String SOURCE = "bbs";
    public static final String PATH_PREFIX = "texture_tween/runtime/";

    private static Evaluator evaluator;

    public interface Evaluator
    {
        Link recoverPersistentSource(Link link, Link preferred, Link fallback);

        /** A position of the frame of the replay of {@code root}, in the box the origin of a shared wave is given in, or {@code null}. */
        Vector3f originInBox(Form root, List<SurfaceTarget> targets, Vector3f inReplay);

        /** The texture of a value with layers over it. */
        TextureResult compose(ValueLink target, Link below, List<TextureLayer> layers);

        /** What a wave shared by several textures of a tree of forms crosses, by the id of each target. */
        Map<String, TextureSurface> surfaces(Form root, List<SurfaceTarget> targets, TextureTweenStyle style, PoseSnapshot snapshot);

        /** The outline of an image for a wave to grow as, or {@code null} while it cannot be read. */
        WaveSilhouette silhouette(Link image);
    }

    private TextureTweenBridge()
    {}

    public static void setEvaluator(Evaluator newEvaluator)
    {
        evaluator = newEvaluator;
    }

    /**
     * @param inReplay a position in blocks in the frame of the replay that plays {@code root}
     * @return it in the box the origin of a shared wave is given in, or {@code null} when that cannot be told
     */
    public static Vector3f originInBox(Form root, List<SurfaceTarget> targets, Vector3f inReplay)
    {
        return evaluator == null ? null : evaluator.originInBox(root, targets, inReplay);
    }

    public static boolean isRuntimeLink(Link link)
    {
        return link != null && SOURCE.equals(link.source) && link.path != null && link.path.startsWith(PATH_PREFIX);
    }

    public static Link recoverPersistentSource(Link link, Link preferred, Link fallback)
    {
        if (!isRuntimeLink(link))
        {
            return link;
        }

        if (evaluator != null)
        {
            return evaluator.recoverPersistentSource(link, preferred, fallback);
        }

        if (preferred != null && !isRuntimeLink(preferred))
        {
            return preferred;
        }

        if (fallback != null && !isRuntimeLink(fallback))
        {
            return fallback;
        }

        return null;
    }

    /**
     * The texture of a value with layers over it. Without an evaluator nothing can be mixed: a layer that covers everything, or
     * else the topmost one from half opacity up, is shown whole.
     *
     * @param below  what the value holds under the layers
     * @param layers bottom first
     */
    public static TextureResult compose(ValueLink target, Link below, List<TextureLayer> layers)
    {
        if (evaluator != null)
        {
            return evaluator.compose(target, below, layers);
        }

        TextureRecipe recipe = TextureRecipe.of(below, layers.stream().map(TextureLayer::nearest).toList(), (link) -> false);
        Link shown = recipe.isPlain() ? recipe.base() : recipe.fallback();

        return new TextureResult(shown, shown);
    }

    /**
     * What a wave shared by the textures of a tree of forms crosses. A target with no entry crosses the plane of its image,
     * which is every one without an evaluator.
     */
    public static WaveSilhouette silhouette(Link image)
    {
        return evaluator == null || image == null ? null : evaluator.silhouette(image);
    }

    public static Map<String, TextureSurface> surfaces(Form root, List<SurfaceTarget> targets, TextureTweenStyle style, PoseSnapshot snapshot)
    {
        return evaluator == null ? Map.of() : evaluator.surfaces(root, targets, style, snapshot);
    }
}
