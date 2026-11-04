package mchorse.bbs_mod.cubic.animation.controller;

import mchorse.bbs_mod.cubic.animation.controller.ControllerRuntime.Fade;
import mchorse.bbs_mod.utils.interps.Lerps;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Pure additive layer composition, preserving state boundaries for shortest-path rotation blends. */
public final class ControllerLayerMixer
{
    public record Layer(Map<String, float[]> pose, List<Fade> fades)
    {
    }
    private static final class Group
    {
        Fade fade;
        final List<Layer> outgoing = new ArrayList<>();
        final List<Layer> incoming = new ArrayList<>();
    }

    public static float[] identity()
    {
        return new float[] {0F, 0F, 0F, 0F, 0F, 0F, 1F, 1F, 1F};
    }

    public Map<String, float[]> mix(List<Layer> layers, float partialTick)
    {
        Map<String, float[]> result = new LinkedHashMap<>();
        Map<Long, Group> groups = new LinkedHashMap<>();
        for (Layer layer : layers)
        {
            if (layer.fades().isEmpty())
            {
                this.add(result, layer.pose());
                continue;
            }
            int index = layer.fades().size() - 1;
            Fade fade = layer.fades().get(index);
            Group group = groups.computeIfAbsent(fade.id(), key -> new Group());
            group.fade = fade;
            Layer child = new Layer(layer.pose(), layer.fades().subList(0, index));
            (fade.incoming() ? group.incoming : group.outgoing).add(child);
        }
        for (Group group : groups.values())
        {
            Map<String, float[]> outgoing = this.mix(group.outgoing, partialTick);
            Map<String, float[]> incoming = this.mix(group.incoming, partialTick);
            this.add(result, this.blend(outgoing, incoming, group.fade.factor(partialTick), group.fade.shortest()));
        }
        return result;
    }

    private Map<String, float[]> blend(Map<String, float[]> a, Map<String, float[]> b, float factor, boolean shortest)
    {
        Map<String, float[]> output = new LinkedHashMap<>();
        Set<String> bones = new LinkedHashSet<>(a.keySet());
        bones.addAll(b.keySet());
        for (String bone : bones)
        {
            float[] from = a.getOrDefault(bone, identity());
            float[] to = b.getOrDefault(bone, identity());
            float[] value = identity();
            for (int i = 0; i < value.length; i++)
            {
                value[i] = shortest && i >= 3 && i < 6 ? (float) Lerps.lerpYaw(from[i], to[i], factor) : from[i] + (to[i] - from[i]) * factor;
            }
            output.put(bone, value);
        }
        return output;
    }

    private void add(Map<String, float[]> output, Map<String, float[]> layer)
    {
        for (Map.Entry<String, float[]> entry : layer.entrySet())
        {
            float[] value = output.computeIfAbsent(entry.getKey(), key -> identity());
            for (int i = 0; i < value.length; i++)
            {
                if (i < 6) value[i] += entry.getValue()[i];
                else value[i] *= entry.getValue()[i];
            }
        }
    }
}
