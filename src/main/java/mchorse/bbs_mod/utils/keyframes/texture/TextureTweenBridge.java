package mchorse.bbs_mod.utils.keyframes.texture;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.List;
import java.util.Map;

public final class TextureTweenBridge
{
    public static final String SOURCE = "bbs";
    public static final String PATH_PREFIX = "texture_tween/runtime/";

    private static final ThreadLocal<ModelForm> ACTIVE_MODEL_FORM = new ThreadLocal<>();
    private static Evaluator evaluator;

    public interface Evaluator
    {
        Link getTween(Link a, Link b, float x, Keyframe<?> keyframe, ModelForm activeForm);

        Link recoverPersistentSource(Link link, Link preferred, Link fallback);

        /** The texture of a value with layers over it. */
        TextureResult compose(ValueLink target, Link below, List<TextureLayer> layers);

        /** What a wave shared by several textures of a tree of forms crosses, by the id of each target. */
        Map<String, TextureSurface> surfaces(Form root, List<SurfaceTarget> targets, float originX, float originY, float originZ, PoseSnapshot snapshot);
    }

    private TextureTweenBridge()
    {}

    public static void setEvaluator(Evaluator newEvaluator)
    {
        evaluator = newEvaluator;
    }

    public static TextureTweenContext context(ModelForm form)
    {
        ModelForm previous = ACTIVE_MODEL_FORM.get();

        ACTIVE_MODEL_FORM.set(form);

        return new TextureTweenContext(previous);
    }

    public static ModelForm getActiveModelForm()
    {
        return ACTIVE_MODEL_FORM.get();
    }

    static void restore(ModelForm previous)
    {
        if (previous == null)
        {
            ACTIVE_MODEL_FORM.remove();
        }
        else
        {
            ACTIVE_MODEL_FORM.set(previous);
        }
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
    public static Map<String, TextureSurface> surfaces(Form root, List<SurfaceTarget> targets, float originX, float originY, float originZ, PoseSnapshot snapshot)
    {
        return evaluator == null ? Map.of() : evaluator.surfaces(root, targets, originX, originY, originZ, snapshot);
    }

    public static Link getTween(Link a, Link b, float x, Keyframe<?> keyframe)
    {
        if (evaluator != null)
        {
            return evaluator.getTween(a, b, x, keyframe, ACTIVE_MODEL_FORM.get());
        }

        float progress = Math.max(0F, Math.min(1F, x));

        if (a == null && b == null)
        {
            return null;
        }

        if (a == null)
        {
            return progress >= 1F ? b : null;
        }

        if (b == null)
        {
            return progress <= 0F ? a : null;
        }

        return progress >= 1F ? b : a;
    }
}
