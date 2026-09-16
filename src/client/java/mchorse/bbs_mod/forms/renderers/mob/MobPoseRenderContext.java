package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.model.ModelPart;

import java.util.HashMap;
import java.util.Map;

/**
 * Per-draw mob pose state for {@link net.minecraft.client.render.entity.LivingEntityRenderer}
 * mixin hooks. Thread-local so concurrent client draws do not bleed pose/cache.
 */
public final class MobPoseRenderContext
{
    private static final ThreadLocal<MobPoseRenderContext> CURRENT = new ThreadLocal<>();

    private Pose pose;
    private Pose poseOverlay;
    private final Map<ModelPart, Transform> cache = new HashMap<>();

    private MobPoseRenderContext()
    {}

    public static void enter(Pose pose, Pose poseOverlay)
    {
        MobPoseRenderContext context = CURRENT.get();

        if (context == null)
        {
            context = new MobPoseRenderContext();
            CURRENT.set(context);
        }

        context.pose = pose;
        context.poseOverlay = poseOverlay;
        context.cache.clear();
    }

    public static void exit()
    {
        MobPoseRenderContext context = CURRENT.get();

        if (context != null)
        {
            context.pose = null;
            context.poseOverlay = null;
            context.cache.clear();
        }
    }

    public static Pose getPose()
    {
        MobPoseRenderContext context = CURRENT.get();

        return context == null ? null : context.pose;
    }

    public static Pose getPoseOverlay()
    {
        MobPoseRenderContext context = CURRENT.get();

        return context == null ? null : context.poseOverlay;
    }

    public static Map<ModelPart, Transform> getCache()
    {
        MobPoseRenderContext context = CURRENT.get();

        if (context == null)
        {
            context = new MobPoseRenderContext();
            CURRENT.set(context);
        }

        return context.cache;
    }
}
