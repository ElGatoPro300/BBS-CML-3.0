package mchorse.bbs_mod.cubic;

import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.cubic.data.animation.AnimationPart;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.math.molang.expressions.MolangExpression;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.interps.Lerps;
import mchorse.bbs_mod.utils.keyframes.BezierUtils;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Vector3d;

public class CubicModelAnimator
{
    private static Vector3d p = new Vector3d();
    private static Vector3d s = new Vector3d();
    private static Vector3d r = new Vector3d();

    public static Vector3d interpolateList(Vector3d output, KeyframeChannel<MolangExpression> x, KeyframeChannel<MolangExpression> y, KeyframeChannel<MolangExpression> z, float frame, double defaultValue)
    {
        output.x = interpolateSegment(x.findSegment(frame), defaultValue);
        output.y = interpolateSegment(y.findSegment(frame), defaultValue);
        output.z = interpolateSegment(z.findSegment(frame), defaultValue);

        return output;
    }

    private static double interpolateSegment(KeyframeSegment<MolangExpression> segment, double defaultValue)
    {
        if (segment == null)
        {
            return defaultValue;
        }

        double start = finite(segment.a.getValue().get(), defaultValue);
        if (segment.a == segment.b) return start;
        double destination = finite(segment.b.getValue().get(), defaultValue);

        if (segment.b.getInterpolation().getInterp() == Interpolations.LINEAR)
        {
            return finite(Lerps.lerp(start, destination, segment.x), defaultValue);
        }

        if (segment.b.getInterpolation().getInterp() == Interpolations.BEZIER)
        {
            return finite(BezierUtils.get(start, destination,
                segment.a.getTick(), segment.b.getTick(),
                segment.a.rx, segment.a.ry,
                segment.b.lx, segment.b.ly,
                segment.x
            ), defaultValue);
        }

        double pre = finite(segment.preA.getValue().get(), defaultValue);
        double post = finite(segment.postB.getValue().get(), defaultValue);

        return finite(segment.b.getInterpolation().interpolate(IInterp.context.set(pre, start, destination, post, segment.x)), defaultValue);
    }

    public static double sampleChannel(KeyframeChannel<MolangExpression> channel, float frame, double defaultValue)
    {
        return interpolateSegment(channel.findSegment(frame), defaultValue);
    }

    private static double finite(double value, double defaultValue)
    {
        return Double.isFinite(value) && Math.abs(value) <= Float.MAX_VALUE ? value : defaultValue;
    }

    public static void animate(Model model, Animation animation, float frame, float blend, boolean skipInitial)
    {
        for (ModelGroup group : model.topGroups)
        {
            animateGroup(group, animation, frame, blend, skipInitial);
        }
    }

    private static void animateGroup(ModelGroup group, Animation animation, float frame, float blend, boolean skipInitial)
    {
        boolean applied = false;

        AnimationPart part = animation.parts.get(group.id);

        if (part != null)
        {
            applyGroupAnimation(group, part, frame, blend);

            applied = true;
        }

        if (!applied && !skipInitial)
        {
            Transform initial = group.initial;
            Transform current = group.current;

            current.translate.lerp(initial.translate, blend);
            current.scale.lerp(initial.scale, blend);

            current.rotate.x = (float) Lerps.lerpYaw(current.rotate.x, initial.rotate.x, blend);
            current.rotate.y = (float) Lerps.lerpYaw(current.rotate.y, initial.rotate.y, blend);
            current.rotate.z = (float) Lerps.lerpYaw(current.rotate.z, initial.rotate.z, blend);
        }

        for (ModelGroup childGroup : group.children)
        {
            animateGroup(childGroup, animation, frame, blend, skipInitial);
        }
    }

    private static void applyGroupAnimation(ModelGroup group, AnimationPart animation, float frame, float blend)
    {
        sampleVectors(animation, frame);
        Vector3d position = p;
        Vector3d scale = s;
        Vector3d rotation = r;

        scale.sub(1, 1, 1);

        rotation.x *= -1;
        rotation.y *= -1;

        Transform initial = group.initial;
        Transform current = group.current;

        current.translate.x = Lerps.lerp(current.translate.x, (float) position.x + initial.translate.x, blend);
        current.translate.y = Lerps.lerp(current.translate.y, (float) position.y + initial.translate.y, blend);
        current.translate.z = Lerps.lerp(current.translate.z, (float) position.z + initial.translate.z, blend);

        current.scale.x = Lerps.lerp(current.scale.x, (float) scale.x + initial.scale.x, blend);
        current.scale.y = Lerps.lerp(current.scale.y, (float) scale.y + initial.scale.y, blend);
        current.scale.z = Lerps.lerp(current.scale.z, (float) scale.z + initial.scale.z, blend);

        current.rotate.x = (float) Lerps.lerpYaw(current.rotate.x, (float) rotation.x + initial.rotate.x, blend);
        current.rotate.y = (float) Lerps.lerpYaw(current.rotate.y, (float) rotation.y + initial.rotate.y, blend);
        current.rotate.z = (float) Lerps.lerpYaw(current.rotate.z, (float) rotation.z + initial.rotate.z, blend);
    }

    public static void postAnimate(Model model, Animation animation, float tick)
    {
        for (ModelGroup group : model.topGroups)
        {
            animateGroupPost(group, animation, tick);
        }
    }

    /** Samples only this bone's channels; controller layers do not need a full model traversal. */
    public static void sample(AnimationPart animation, float frame, Transform output)
    {
        sampleVectors(animation, frame);
        output.translate.set((float) p.x, (float) p.y, (float) p.z);
        output.scale.set((float) s.x, (float) s.y, (float) s.z);
        output.rotate.set((float) -r.x, (float) -r.y, (float) r.z);
    }

    private static void sampleVectors(AnimationPart animation, float frame)
    {
        interpolateList(p, animation.x, animation.y, animation.z, frame, 0D);
        interpolateList(s, animation.sx, animation.sy, animation.sz, frame, 1D);
        interpolateList(r, animation.rx, animation.ry, animation.rz, frame, 0D);
    }

    private static void animateGroupPost(ModelGroup group, Animation animation, float frame)
    {
        AnimationPart part = animation.parts.get(group.id);

        if (part != null)
        {
            applyGroupAnimationPost(group, part, frame);
        }

        for (ModelGroup childGroup : group.children)
        {
            animateGroupPost(childGroup, animation, frame);
        }
    }

    private static void applyGroupAnimationPost(ModelGroup group, AnimationPart animation, float frame)
    {
        sampleVectors(animation, frame);
        Vector3d position = p;
        Vector3d scale = s;
        Vector3d rotation = r;

        scale.sub(1, 1, 1);

        rotation.x *= -1;
        rotation.y *= -1;

        Transform current = group.current;

        current.translate.x += (float) position.x;
        current.translate.y += (float) position.y;
        current.translate.z += (float) position.z;

        current.scale.x += (float) scale.x;
        current.scale.y += (float) scale.y;
        current.scale.z += (float) scale.z;

        current.rotate.x += (float) rotation.x;
        current.rotate.y += (float) rotation.y;
        current.rotate.z += (float) rotation.z;
    }
}
