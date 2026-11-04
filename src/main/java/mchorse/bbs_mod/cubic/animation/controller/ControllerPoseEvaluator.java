package mchorse.bbs_mod.cubic.animation.controller;

import mchorse.bbs_mod.cubic.CubicModelAnimator;
import mchorse.bbs_mod.cubic.animation.controller.ControllerRuntime.Fade;
import mchorse.bbs_mod.cubic.animation.controller.ControllerRuntime.Sample;
import mchorse.bbs_mod.cubic.data.animation.AnimationPart;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;

/** Ordered channel evaluation. Fade branches read their own accumulated pose. */
public final class ControllerPoseEvaluator
{
    private record Entry(Sample sample, List<Fade> fades) {}

    public Map<String, float[]> evaluate(List<Sample> samples, float partial,
        BiFunction<Sample, Map<String, float[]>, Map<String, float[]>> sampler)
    {
        List<Entry> entries = new ArrayList<>();
        for (Sample sample : samples) entries.add(new Entry(sample, sample.fades()));
        return this.evaluate(entries, new LinkedHashMap<>(), partial, sampler);
    }

    private Map<String, float[]> evaluate(List<Entry> entries, Map<String, float[]> base, float partial,
        BiFunction<Sample, Map<String, float[]>, Map<String, float[]>> sampler)
    {
        Map<String, float[]> pose = this.copy(base);
        Set<Long> visited = new HashSet<>();
        for (Entry entry : entries)
        {
            if (entry.fades().isEmpty())
            {
                this.add(pose, sampler.apply(entry.sample(), pose));
                continue;
            }
            Fade fade = entry.fades().get(entry.fades().size() - 1);
            if (!visited.add(fade.id())) continue;
            List<Entry> outgoing = new ArrayList<>();
            List<Entry> incoming = new ArrayList<>();
            for (Entry candidate : entries)
            {
                if (candidate.fades().isEmpty()) continue;
                int last = candidate.fades().size() - 1;
                Fade branch = candidate.fades().get(last);
                if (branch.id() != fade.id()) continue;
                (branch.incoming() ? incoming : outgoing).add(new Entry(candidate.sample(), candidate.fades().subList(0, last)));
            }
            Map<String, float[]> a = this.evaluate(outgoing, pose, partial, sampler);
            Map<String, float[]> b = this.evaluate(incoming, pose, partial, sampler);
            pose = new ControllerLayerMixer().blend(a, b, fade.factor(partial), fade.shortest());
        }
        return pose;
    }

    private Map<String, float[]> copy(Map<String, float[]> source)
    {
        Map<String, float[]> result = new LinkedHashMap<>();
        source.forEach((name, value) -> result.put(name, value.clone()));
        return result;
    }

    private void add(Map<String, float[]> pose, Map<String, float[]> layer)
    {
        layer.forEach((name, channels) ->
        {
            float[] current = pose.computeIfAbsent(name, key -> ControllerLayerMixer.identity());
            for (int i = 0; i < channels.length; i++)
            {
                if (i < 6) current[i] += channels[i];
                else current[i] *= channels[i];
            }
        });
    }

    public static float[] sample(AnimationPart part, float frame, ControllerContext context, float[] accumulated)
    {
        int[] components = {0, 1, 2, 6, 7, 8, 3, 4, 5};
        float[] channels = ControllerLayerMixer.identity();
        double previous = context.channelValue;
        try
        {
            for (int i = 0; i < components.length; i++)
            {
                int component = components[i];
                context.channelValue = accumulated[component];
                channels[component] = (float) CubicModelAnimator.sampleChannel(part.channels.get(i), frame, component >= 6 ? 1D : 0D);
            }
        }
        finally
        {
            context.channelValue = previous;
        }
        return channels;
    }
}
