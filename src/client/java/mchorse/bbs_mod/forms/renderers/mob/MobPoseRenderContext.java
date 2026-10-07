package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.forms.entities.IEntity;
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
    private IEntity animationTarget;
    private float transition;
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
        context.animationTarget = null;
        context.transition = 0F;
        context.cache.clear();
    }

    public static void exit()
    {
        MobPoseRenderContext context = CURRENT.get();

        if (context != null)
        {
            context.pose = null;
            context.poseOverlay = null;
            context.animationTarget = null;
            context.transition = 0F;
            context.cache.clear();
        }
    }

    public static void animation(IEntity target, float transition)
    {
        MobPoseRenderContext context = CURRENT.get();
        if (context != null)
        {
            context.animationTarget = target;
            context.transition = transition;
        }
    }

    public static IEntity getAnimationTarget()
    {
        MobPoseRenderContext context = CURRENT.get();
        return context == null ? null : context.animationTarget;
    }

    public static float getTransition()
    {
        MobPoseRenderContext context = CURRENT.get();
        return context == null ? 0F : context.transition;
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
