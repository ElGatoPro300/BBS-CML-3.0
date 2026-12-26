package mchorse.bbs_mod.film.converter.domain.mineimator;

import org.joml.Vector3d;

import com.google.gson.JsonObject;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * An object of the project: a body part, a camera, a sound...
 *
 * @param data the object as the file has it, for what only one kind of object says
 * @param template the id of what it shows, or {@code null}
 * @param partOf the id of the model a body part belongs to, or {@code null}
 * @param off what it does not take from its parent (the keys of {@code inherit} that are off)
 * @param pivot the custom pivot (X, depth, height), or {@code null} for the one of its template
 * @param defaults what the timeline says for a keyframe that does not write a value
 */
public record MineimatorTimeline(
    JsonObject data, String id, String type, String name, String template, String parent, int order, String partOf, String part,
    Set<String> off, boolean scaleResize, boolean lockBend, boolean hidden, Vector3d pivot,
    Map<MineimatorValue, Object> defaults, List<MineimatorKeyframe> keyframes
)
{
    public boolean is(String type)
    {
        return this.type.equals(type);
    }

    /** What a keyframe says about a value, or {@code null} when nothing says it. */
    public Object get(MineimatorKeyframe keyframe, MineimatorValue value)
    {
        Object own = keyframe.values().get(value);

        return own == null ? this.defaults.getOrDefault(value, value.fallback) : own;
    }

    public boolean inherits(String key)
    {
        return !this.off.contains(key);
    }
}
