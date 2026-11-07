package mchorse.bbs_mod.cubic.animation;

import mchorse.bbs_mod.bobj.BOBJArmature;
import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.cubic.data.animation.AnimationPart;
import mchorse.bbs_mod.math.molang.expressions.MolangExpression;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import org.joml.Vector3f;

import java.util.Map;

/** Maps stock Emoticons channels to imported bind axes without changing either rig.
 * Axis matching follows SNB Addon (Glaxium, MIT); see licenses/BBS-SNB-Addon.md. */
public final class EmoticonRetargeter
{
    public static Animation convert(Animation original, BOBJArmature source, BOBJArmature target)
    {
        Animation result = new Animation(original.id, original.parser);
        result.setLength(original.getLength());
        for (Map.Entry<String, AnimationPart> entry : original.parts.entrySet())
        {
            BOBJBone from = source == null ? null : source.bones.get(entry.getKey());
            BOBJBone to = target.bones.get(entry.getKey());
            if (to == null) continue;
            AnimationPart part = new AnimationPart(original.parser);
            part.entityRotation = entry.getValue().entityRotation;
            for (int axis = 0; axis < 3; axis++)
            {
                int mapped = axis;
                float sign = 1F;
                if (from != null)
                {
                    Vector3f direction = axis(axis).mulDirection(from.boneMat).normalize();
                    float best = -1F;
                    for (int candidate = 0; candidate < 3; candidate++)
                    {
                        float dot = direction.dot(axis(candidate).mulDirection(to.boneMat).normalize());
                        if (Math.abs(dot) > best)
                        {
                            best = Math.abs(dot);
                            mapped = candidate;
                            sign = dot < 0F ? -1F : 1F;
                        }
                    }
                }
                for (int kind = 0; kind < 3; kind++)
                {
                    KeyframeChannel<MolangExpression> input = entry.getValue().channels.get(kind * 3 + axis);
                    KeyframeChannel<MolangExpression> output = part.channels.get(kind * 3 + mapped);
                    float multiplier = kind == 1 ? 1F : sign;
                    for (Keyframe<MolangExpression> key : input.getKeyframes())
                    {
                        MolangExpression value = key.getValue();
                        if (multiplier < 0F)
                        {
                            try { value = original.parser.parseExpression("-(" + value + ")"); }
                            catch (Exception error) { throw new IllegalArgumentException("Invalid stock animation expression", error); }
                        }
                        Keyframe<MolangExpression> copy = output.get(output.insert(key.getTick(), value));
                        copy.getInterpolation().copy(key.getInterpolation());
                        copy.setDuration(key.getDuration());
                        copy.curves.copy(key.curves);
                        copy.lx = key.lx;
                        copy.ly = key.ly * multiplier;
                        copy.rx = key.rx;
                        copy.ry = key.ry * multiplier;
                    }
                }
            }
            result.parts.put(entry.getKey(), part);
        }
        return result;
    }

    private static Vector3f axis(int index)
    {
        return new Vector3f(index == 0 ? 1F : 0F, index == 1 ? 1F : 0F, index == 2 ? 1F : 0F);
    }

    private EmoticonRetargeter()
    {}
}
