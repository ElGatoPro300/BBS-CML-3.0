package mchorse.bbs_mod.cubic.data.animation;

import mchorse.bbs_mod.math.molang.expressions.MolangExpression;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure domain planner for converting a cubic {@link Animation} into pose keyframes.
 * Centralizes keyframe tick extraction, uniform step sampling, animated bone counting,
 * and effective playback span so both the preview UI and baker agree on exact sample ticks.
 */
public final class AnimationBakePlan
{
    public final List<Float> sampleTicks;
    public final int keyframeCount;
    public final int boneCount;
    public final float durationTicks;

    public static List<Float> collectKeyframeTicks(Animation animation)
    {
        if (animation == null)
        {
            return List.of();
        }

        Set<Float> uniqueTicks = new HashSet<>();

        for (AnimationPart part : animation.parts.values())
        {
            for (KeyframeChannel<MolangExpression> channel : part.channels)
            {
                for (Keyframe<MolangExpression> keyframe : channel.getKeyframes())
                {
                    uniqueTicks.add(keyframe.getTick());
                }
            }
        }

        List<Float> ticks = new ArrayList<>(uniqueTicks);

        Collections.sort(ticks);

        return ticks;
    }

    public static int countAnimatedBones(Animation animation)
    {
        if (animation == null)
        {
            return 0;
        }

        int count = 0;

        for (AnimationPart part : animation.parts.values())
        {
            boolean hasKeys = false;

            for (KeyframeChannel<MolangExpression> channel : part.channels)
            {
                if (!channel.isEmpty())
                {
                    hasKeys = true;
                    break;
                }
            }

            if (hasKeys)
            {
                count += 1;
            }
        }

        return count;
    }

    public static AnimationBakePlan build(Animation animation, boolean onlyKeyframes, int length, int step)
    {
        if (animation == null)
        {
            return new AnimationBakePlan(List.of(), 0, 0F);
        }

        int boneCount = countAnimatedBones(animation);
        int safeStep = Math.max(1, step);
        int safeLength = Math.max(0, length);
        List<Float> ticks;

        if (onlyKeyframes)
        {
            ticks = collectKeyframeTicks(animation);
        }
        else
        {
            ticks = new ArrayList<>();

            for (int i = 0; i < safeLength; i += safeStep)
            {
                ticks.add((float) i);
            }
        }

        float duration = onlyKeyframes ? (float) animation.getLengthInTicks() : (float) safeLength;

        if (!ticks.isEmpty())
        {
            float lastTick = ticks.get(ticks.size() - 1);

            if (lastTick > duration)
            {
                duration = lastTick;
            }
        }

        return new AnimationBakePlan(Collections.unmodifiableList(ticks), boneCount, Math.max(0F, duration));
    }

    private AnimationBakePlan(List<Float> sampleTicks, int boneCount, float durationTicks)
    {
        this.sampleTicks = sampleTicks;
        this.keyframeCount = sampleTicks.size();
        this.boneCount = boneCount;
        this.durationTicks = durationTicks;
    }
}
